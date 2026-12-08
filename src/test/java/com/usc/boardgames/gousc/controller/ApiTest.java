package com.usc.boardgames.gousc.controller;

import com.usc.boardgames.gousc.model.dto.Game;
import com.usc.boardgames.gousc.model.dto.Move;
import com.usc.boardgames.gousc.model.dto.User;
import com.usc.boardgames.gousc.model.entity.BoardSize;
import com.usc.boardgames.gousc.model.entity.GameMode;
import com.usc.boardgames.gousc.repository.UserRepository;
import com.usc.boardgames.gousc.service.AuthenticationService;
import com.usc.boardgames.gousc.service.GameService;
import com.usc.boardgames.gousc.service.GoogleIdentity;
import com.usc.boardgames.gousc.service.UserService;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import tools.jackson.databind.ObjectMapper;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests de los endpoints: códigos HTTP, errores problem+json y que la
 * contraseña nunca salga en las respuestas.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private UserService users;

    @Autowired
    private GameService games;

    @Autowired
    private AuthenticationService authentication;

    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private GoogleIdentity google;

    private static final String REFRESH_COOKIE = "__Secure-RefreshToken";
    private static final MediaType JSON_PATCH = MediaType.parseMediaType("application/json-patch+json");

    private User newUser() throws Exception {
        String name = "api_" + UUID.randomUUID().toString().substring(0, 8);
        return users.create(new User(null, name, "secret", null, null, null, null, null, null));
    }

    /** Autentica la petición con un JWT real del usuario, como haría el frontend. */
    private RequestPostProcessor as(User user) {
        String token = authentication.generateToken(userRepository.findById(user.id()).orElseThrow());
        return request -> {
            request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            return request;
        };
    }

    private String body(String raw) {
        return raw.replace('\'', '"');
    }

    // ------------------------------------------------------------ usuarios

    @Test
    void registerReturns201WithLocationAndNoPassword() throws Exception {
        String name = "api_" + UUID.randomUUID().toString().substring(0, 8);
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{'username':'" + name + "','password':'secret'}")))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.username").value(name))
                .andExpect(jsonPath("$.elo").value(1500))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void duplicatedUsernameReturns409() throws Exception {
        User existing = newUser();
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{'username':'" + existing.username() + "','password':'otra'}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Usuario ya existente"));
    }

    @Test
    void tooShortUsernameReturns400() throws Exception {
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{'username':'ab','password':'secret'}")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void loginReturns204WithBearerTokenAndRefreshCookie() throws Exception {
        User u = newUser();
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{'username':'" + u.username() + "','password':'secret'}")))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.AUTHORIZATION, startsWith("Bearer ")))
                .andExpect(cookie().httpOnly(REFRESH_COOKIE, true))
                .andExpect(cookie().secure(REFRESH_COOKIE, true));
    }

    @Test
    void passwordsAreStoredHashedWithBcrypt() throws Exception {
        User u = newUser();
        assertTrue(userRepository.findById(u.id()).orElseThrow().getPassword().startsWith("{bcrypt}"));
    }

    @Test
    void refreshTokenIsRotatedAndCannotBeReused() throws Exception {
        User u = newUser();
        Cookie first = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{'username':'" + u.username() + "','password':'secret'}")))
                .andReturn().getResponse().getCookie(REFRESH_COOKIE);

        mvc.perform(post("/auth/refresh").cookie(first))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.AUTHORIZATION, startsWith("Bearer ")))
                .andExpect(cookie().value(REFRESH_COOKIE, not(first.getValue())));
        mvc.perform(post("/auth/refresh").cookie(first))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Refresh token inválido"));
    }

    @Test
    void adminCanEditAnotherProfileAndCreateGames() throws Exception {
        User admin = newUser(), other = newUser();
        userRepository.findById(admin.id()).orElseThrow().setAdmin(true);

        mvc.perform(patch("/users/{id}", other.id()).with(as(admin))
                        .contentType(JSON_PATCH)
                        .content(body("[{'op':'replace','path':'/email','value':'admin-edit@usc.gal'}]")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin-edit@usc.gal"));

        mvc.perform(post("/games").with(as(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("{'boardSize':'NINE','mode':'CASUAL'}")))
                .andExpect(status().isCreated());
    }

    @Test
    void googleSignupAndLinkUseTheLocalAccount() throws Exception {
        when(google.clientId()).thenReturn("test-client");
        Cookie nonce = mvc.perform(get("/auth/google"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").value("test-client"))
                .andReturn().getResponse().getCookie("__Host-GoogleLoginNonce");
        Jwt identity = Jwt.withTokenValue("verified").header("alg", "RS256")
                .subject("google-test").claim("email_verified", true).claim("email", "google@example.com").build();
        var existing = newUser();
        Jwt linkedIdentity = Jwt.withTokenValue("verified-link").header("alg", "RS256")
                .subject("google-link-test").build();
        when(google.verify("verified", nonce.getValue())).thenReturn(identity);
        when(google.verify("verified-link", nonce.getValue())).thenReturn(linkedIdentity);

        var request = post("/auth/google").cookie(nonce).contentType(MediaType.APPLICATION_JSON);
        mvc.perform(request.content(body("{'credential':'verified'}")))
                .andExpect(status().isConflict());
        String alias = "go_" + UUID.randomUUID().toString().substring(0, 8);
        mvc.perform(request.content(body("{'credential':'verified','username':'" + alias + "'}")))
                .andExpect(status().isNoContent())
                .andExpect(cookie().httpOnly(REFRESH_COOKIE, true));
        mvc.perform(request.content(body("{'credential':'verified'}")))
                .andExpect(status().isNoContent());
        assertTrue(userRepository.findByGoogleSubject("google-test").orElseThrow().getUsername().equals(alias));

        mvc.perform(post("/auth/google/link").with(as(existing)).cookie(nonce)
                        .contentType(MediaType.APPLICATION_JSON).content(body("{'credential':'verified-link'}")))
                .andExpect(status().isNoContent());
        assertTrue(userRepository.findByGoogleSubject("google-link-test").orElseThrow().getId().equals(existing.id()));
        mvc.perform(get("/users/" + existing.id()).with(as(existing)))
                .andExpect(jsonPath("$.googleLinked").value(true));
    }

    @Test
    void matchmakingReusesTheWaitingGameAndPairsSimilarPlayers() throws Exception {
        User first = newUser(), second = newUser(), distant = newUser();
        userRepository.findById(distant.id()).orElseThrow().setElo(2200);

        var pending = mvc.perform(post("/games/matchmaking").with(as(first)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andReturn().getResponse();
        long gameId = json.readTree(pending.getContentAsString()).get("id").asLong();
        mvc.perform(post("/games/matchmaking").with(as(first)))
                .andExpect(jsonPath("$.id").value(gameId));
        mvc.perform(post("/games/{id}/players", gameId).with(as(distant)))
                .andExpect(status().isConflict());
        mvc.perform(post("/games/matchmaking").with(as(distant)))
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.id").value(not((int) gameId)));
        mvc.perform(post("/games/matchmaking").with(as(second)))
                .andExpect(jsonPath("$.id").value(gameId))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void requestWithoutTokenReturns401() throws Exception {
        mvc.perform(get("/users")).andExpect(status().isUnauthorized());
        mvc.perform(get("/users").header(HttpHeaders.AUTHORIZATION, "Bearer no.es.un.jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void editingSomeoneElsesProfileReturns403() throws Exception {
        User owner = newUser(), other = newUser();
        mvc.perform(patch("/users/{id}", owner.id()).with(as(other))
                        .contentType(JSON_PATCH).content(body("[{'op':'replace','path':'/email','value':'x@usc.gal'}]")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Acceso denegado"));
    }

    @Test
    void loginWithWrongPasswordOrUnknownUserReturnsTheSame401() throws Exception {
        User u = newUser();
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{'username':'" + u.username() + "','password':'mala'}")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Credenciales inválidas"));
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{'username':'no_existe_nunca','password':'x'}")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Credenciales inválidas"));
    }

    @Test
    void rankingEndpointIsSortedByEloAndHidesPasswords() throws Exception {
        String raw = mvc.perform(get("/users").param("sort", "-elo").param("size", "100").with(as(newUser())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].password").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        JsonNode list = json.readTree(raw).get("content");
        assertTrue(list.size() > 0);
        for (int i = 1; i < list.size(); i++) {
            assertTrue(list.get(i - 1).get("elo").asInt() >= list.get(i).get("elo").asInt(),
                    "Ranking desordenado en la posición " + i);
        }
    }

    // ------------------------------------------------------------ partidas

    @Test
    void createGameReturns201AndWaitingGame() throws Exception {
        User u = newUser();
        mvc.perform(post("/games").with(as(u)).contentType(MediaType.APPLICATION_JSON)
                        .content(body("{'boardSize':'NINE','mode':'RANKED'}")))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.blackPlayer.id").value(u.id()))
                .andExpect(jsonPath("$.blackPlayer.password").doesNotExist());
    }

    @Test
    void joiningAFullGameReturns409() throws Exception {
        User black = newUser(), white = newUser(), third = newUser();
        Game g = games.create(black.id(), BoardSize.NINE, GameMode.CASUAL);
        games.join(g.id(), white.id());

        mvc.perform(post("/games/{id}/players", g.id()).with(as(third)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Partida completa"));
    }

    @Test
    void unknownGameReturns404() throws Exception {
        mvc.perform(get("/games/{id}", 999_999_999L).with(as(newUser())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Partida no encontrada"));
    }

    @Test
    void playingOutOfTurnReturns400() throws Exception {
        User black = newUser(), white = newUser();
        Game g = games.create(black.id(), BoardSize.NINE, GameMode.CASUAL);
        games.join(g.id(), white.id());

        mvc.perform(post("/games/{id}/moves", g.id()).with(as(white))
                        .contentType(MediaType.APPLICATION_JSON).content(body("{'x':3,'y':3,'pass':false}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("NOT_YOUR_TURN")));
    }

    @Test
    void playingOnAnOccupiedPointReturns400() throws Exception {
        User black = newUser(), white = newUser();
        Game g = games.create(black.id(), BoardSize.NINE, GameMode.CASUAL);
        games.join(g.id(), white.id());
        games.playMove(g.id(), black.id(), new Move(3, 3, false));

        mvc.perform(post("/games/{id}/moves", g.id()).with(as(white))
                        .contentType(MediaType.APPLICATION_JSON).content(body("{'x':3,'y':3,'pass':false}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("OCCUPIED_CELL")));
    }

    @Test
    void moveWithoutCoordinatesOrPassReturns400() throws Exception {
        User black = newUser(), white = newUser();
        Game g = games.create(black.id(), BoardSize.NINE, GameMode.CASUAL);
        games.join(g.id(), white.id());

        mvc.perform(post("/games/{id}/moves", g.id()).with(as(black))
                        .contentType(MediaType.APPLICATION_JSON).content(body("{'pass':false}")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void validMoveUpdatesBoardAndTurn() throws Exception {
        User black = newUser(), white = newUser();
        Game g = games.create(black.id(), BoardSize.NINE, GameMode.CASUAL);
        games.join(g.id(), white.id());

        mvc.perform(post("/games/{id}/moves", g.id()).with(as(black))
                        .contentType(MediaType.APPLICATION_JSON).content(body("{'x':3,'y':3,'pass':false}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentTurn").value("WHITE"))
                .andExpect(jsonPath("$.moveHistory").value("D4"))
                .andExpect(jsonPath("$.boardState", containsString("3,3")));
    }

    @Test
    void gamesAreFilteredByExampleAndPaginated() throws Exception {
        User black = newUser(), white = newUser();
        Game active = games.create(black.id(), BoardSize.NINE, GameMode.RANKED);
        games.join(active.id(), white.id());

        mvc.perform(get("/games").param("status", "ACTIVE").param("mode", "RANKED").param("size", "1000").with(as(newUser())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].status", everyItem(is("ACTIVE"))))
                .andExpect(jsonPath("$.content[*].mode", everyItem(is("RANKED"))))
                .andExpect(jsonPath("$.content[*].id", hasItem(active.id().intValue())))
                // el tamaño de página tiene tope: pedir 1000 devuelve como mucho 100
                .andExpect(jsonPath("$.page.size").value(100))
                // el listado es un resumen: sin tablero, sin historial y sin emails
                .andExpect(jsonPath("$.content[0].boardState").doesNotExist())
                .andExpect(jsonPath("$.content[0].moveHistory").doesNotExist())
                .andExpect(jsonPath("$.content[0].blackPlayer.username").exists())
                .andExpect(jsonPath("$.content[0].blackPlayer.email").doesNotExist());
        // al abrir una partida sí llega todo
        mvc.perform(get("/games/{id}", active.id()).with(as(black)))
                .andExpect(jsonPath("$.boardState").exists())
                .andExpect(jsonPath("$.moveHistory").exists());
        mvc.perform(get("/games").param("size", "1").with(as(newUser())))
                .andExpect(jsonPath("$.content.length()").value(1));
    }

    @Test
    void playerGamesAreListedUnderTheUser() throws Exception {
        User black = newUser();
        Game g = games.create(black.id(), BoardSize.NINE, GameMode.CASUAL);
        mvc.perform(get("/users/{id}/games", black.id()).with(as(newUser())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(g.id()))
                // el historial es un resumen: el tablero se pide al abrir la partida
                .andExpect(jsonPath("$[0].boardSize").value("NINE"))
                .andExpect(jsonPath("$[0].boardState").doesNotExist())
                .andExpect(jsonPath("$[0].moveHistory").doesNotExist());
    }

    // ------------------------------------------------------- mensajes

    @Test
    void gameChatIsPaginatedWithACursor() throws Exception {
        User black = newUser(), white = newUser();
        Game g = games.create(black.id(), BoardSize.NINE, GameMode.CASUAL);
        games.join(g.id(), white.id());
        for (int i = 1; i <= 3; i++) {
            mvc.perform(post("/games/{id}/messages", g.id()).with(as(black))
                    .contentType(MediaType.APPLICATION_JSON).content(body("{'content':'m" + i + "'}")));
        }

        String link = mvc.perform(get("/games/{id}/messages", g.id()).param("limit", "2").with(as(newUser())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].content").value("m2"))
                .andExpect(jsonPath("$[1].content").value("m3"))
                .andExpect(header().string("Link", containsString("rel=\"next\"")))
                .andReturn().getResponse().getHeader("Link");
        String next = link.substring(link.indexOf('<') + 1, link.indexOf('>'));

        mvc.perform(get(next).with(as(newUser())))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].content").value("m1"))
                .andExpect(header().doesNotExist("Link"));
    }

    @Test
    void messageToYourselfReturns400() throws Exception {
        User u = newUser();
        mvc.perform(post("/messages").with(as(u))
                        .contentType(MediaType.APPLICATION_JSON).content(body("{'recipientId':" + u.id() + ",'content':'hola'}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("No puedes enviarte un mensaje a ti mismo"));
    }

    @Test
    void privateMessageReturns201AndOnlyItsParticipantsCanReadIt() throws Exception {
        User from = newUser(), to = newUser();
        String location = mvc.perform(post("/messages").with(as(from)).contentType(MediaType.APPLICATION_JSON)
                        .content(body("{'recipientId':" + to.id() + ",'content':'hola'}")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/messages/")))
                .andReturn().getResponse().getHeader("Location");

        mvc.perform(get(location).with(as(to)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("hola"));
        mvc.perform(get(location).with(as(newUser())))
                .andExpect(status().isForbidden());
    }

    @Test
    void emailIsOnlyShownToItsOwnerOrAnAdmin() throws Exception {
        User owner = newUser(), other = newUser(), admin = newUser();
        userRepository.findById(owner.id()).orElseThrow().setEmail("privado@usc.gal");
        userRepository.findById(admin.id()).orElseThrow().setAdmin(true);

        mvc.perform(get("/users/{id}", owner.id()).with(as(owner)))
                .andExpect(jsonPath("$.email").value("privado@usc.gal"));
        mvc.perform(get("/users/{id}", owner.id()).with(as(admin)))
                .andExpect(jsonPath("$.email").value("privado@usc.gal"));
        mvc.perform(get("/users/{id}", owner.id()).with(as(other)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(owner.username()))
                .andExpect(jsonPath("$.email").doesNotExist());

        String created = mvc.perform(post("/games").with(as(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("{'boardSize':'NINE','mode':'CASUAL'}")))
                .andReturn().getResponse().getHeader(HttpHeaders.LOCATION);
        mvc.perform(get(created).with(as(other)))
                .andExpect(jsonPath("$.blackPlayer.username").value(owner.username()))
                .andExpect(jsonPath("$.blackPlayer.email").doesNotExist());
        mvc.perform(get("/users").param("size", "100").param("sort", "-createdAt").with(as(other)))
                .andExpect(jsonPath("$.content[*].email").isEmpty());
    }

    // ------------------------------------------------------ diseño REST

    @Test
    void patchProfileWithJsonPatchChangesOnlyEditableFields() throws Exception {
        User u = newUser();
        mvc.perform(patch("/users/{id}", u.id()).with(as(u)).contentType(JSON_PATCH)
                        .content(body("[{'op':'replace','path':'/email','value':'yo@usc.gal'}]")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("yo@usc.gal"))
                .andExpect(jsonPath("$.username").value(u.username()));
        mvc.perform(patch("/users/{id}", u.id()).with(as(u)).contentType(JSON_PATCH)
                        .content(body("[{'op':'replace','path':'/elo','value':3000}]")))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/users/{id}", u.id()).with(as(u)).contentType(JSON_PATCH)
                        .content(body("[{'op':'replace','path':'/email','value':'no-es-un-email'}]")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", startsWith("email")));
    }

    @Test
    void onlyThePlayerCanLeaveAndOutsidersGet403() throws Exception {
        User black = newUser(), white = newUser(), outsider = newUser();
        Game g = games.create(black.id(), BoardSize.NINE, GameMode.CASUAL);
        games.join(g.id(), white.id());

        mvc.perform(delete("/games/{id}/players/{userId}", g.id(), black.id()).with(as(white)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/games/{id}/moves", g.id()).with(as(outsider))
                        .contentType(MediaType.APPLICATION_JSON).content(body("{'x':3,'y':3,'pass':false}")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("No eres jugador de esta partida"));
        mvc.perform(delete("/games/{id}/players/{userId}", g.id(), black.id()).with(as(black)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ABANDONED"))
                .andExpect(jsonPath("$.winner.id").value(white.id()));
    }

    // ------------------------------------------------------------ revancha

    /** Partida 9×9 terminada por abandono de las negras: la forma más corta de acabar una. */
    private Game finishedGame(User black, User white) throws Exception {
        Game g = games.create(black.id(), BoardSize.NINE, GameMode.CASUAL);
        games.join(g.id(), white.id());
        return games.leave(g.id(), black.id());
    }

    @Test
    void rematchIsReservedForTheRivalWhoAcceptsItByAskingToo() throws Exception {
        User black = newUser(), white = newUser(), outsider = newUser();
        Game g = finishedGame(black, white);

        JsonNode offer = json.readTree(mvc.perform(post("/games/{id}/rematch", g.id()).with(as(black)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.boardSize").value("NINE"))
                .andExpect(jsonPath("$.mode").value("CASUAL"))
                .andExpect(jsonPath("$.blackPlayer.id").value(black.id()))
                .andExpect(jsonPath("$.reservedFor.id").value(white.id()))
                .andExpect(jsonPath("$.rematchOf").value(g.id()))
                .andReturn().getResponse().getContentAsString());
        long offerId = offer.get("id").asLong();

        mvc.perform(get("/games/{id}", g.id()).with(as(black)))
                .andExpect(jsonPath("$.rematchId").value(offerId));
        // pedirla otra vez no crea otra sala
        mvc.perform(post("/games/{id}/rematch", g.id()).with(as(black)))
                .andExpect(jsonPath("$.id").value(offerId));
        // nadie más puede colarse
        mvc.perform(post("/games/{id}/players", offerId).with(as(outsider)))
                .andExpect(status().isConflict());
        mvc.perform(post("/games/{id}/rematch", g.id()).with(as(outsider)))
                .andExpect(status().isForbidden());

        mvc.perform(post("/games/{id}/rematch", g.id()).with(as(white)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(offerId))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.whitePlayer.id").value(white.id()));
    }

    @Test
    void rivalCanDeclineARematchAndItCanBeOfferedAgain() throws Exception {
        User black = newUser(), white = newUser();
        Game g = finishedGame(black, white);
        Game offer = games.rematch(g.id(), white.id());

        mvc.perform(delete("/games/{id}/players/{userId}", offer.id(), black.id()).with(as(black)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ABANDONED"))
                .andExpect(jsonPath("$.winner").doesNotExist());

        mvc.perform(post("/games/{id}/rematch", g.id()).with(as(black)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(not(is(offer.id().intValue()))))
                .andExpect(jsonPath("$.reservedFor.id").value(white.id()));
    }

    @Test
    void rematchNeedsAFinishedGame() throws Exception {
        User black = newUser(), white = newUser();
        Game g = games.create(black.id(), BoardSize.NINE, GameMode.CASUAL);
        games.join(g.id(), white.id());

        mvc.perform(post("/games/{id}/rematch", g.id()).with(as(black)))
                .andExpect(status().isConflict());
    }

    @Test
    void friendshipIsAcceptedWithJsonPatchByTheAddresseeOnly() throws Exception {
        User requester = newUser(), addressee = newUser();
        String location = mvc.perform(post("/friendships").with(as(requester)).contentType(MediaType.APPLICATION_JSON)
                        .content(body("{'addresseeId':" + addressee.id() + "}")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
        mvc.perform(get("/friendships").param("status", "PENDING").with(as(addressee)))
                .andExpect(jsonPath("$[0].requester.id").value(requester.id()));

        String accept = body("[{'op':'replace','path':'/status','value':'ACCEPTED'}]");
        mvc.perform(patch(location).with(as(requester)).contentType(JSON_PATCH).content(accept))
                .andExpect(status().isForbidden());
        mvc.perform(patch(location).with(as(addressee)).contentType(JSON_PATCH).content(accept))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
        mvc.perform(get("/users/{id}/friends", requester.id()).with(as(requester)))
                .andExpect(jsonPath("$[0].id").value(addressee.id()));
    }

    @Test
    void validationErrorsListEveryField() throws Exception {
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{'username':'','password':'x','email':'mal'}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("username")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("password")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("email")));
    }

    @Test
    void sortingByAnUnknownFieldReturns400() throws Exception {
        mvc.perform(get("/users").param("sort", "-noExiste").with(as(newUser())))
                .andExpect(status().isBadRequest());
    }
}

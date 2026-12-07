package com.usc.boardgames.gousc.service;

import com.usc.boardgames.gousc.exception.GameFullException;
import com.usc.boardgames.gousc.exception.GameNotFoundException;
import com.usc.boardgames.gousc.exception.GameStateException;
import com.usc.boardgames.gousc.exception.InvalidMoveException;
import com.usc.boardgames.gousc.exception.NotAPlayerException;
import com.usc.boardgames.gousc.exception.UserNotFoundException;
import com.usc.boardgames.gousc.model.entity.BoardSize;
import com.usc.boardgames.gousc.model.entity.Game;
import com.usc.boardgames.gousc.model.entity.GameMode;
import com.usc.boardgames.gousc.model.entity.GameStatus;
import com.usc.boardgames.gousc.model.entity.StoneColor;
import com.usc.boardgames.gousc.repository.GameRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Example;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class GameService {

    private final GameRepository gameRepository;
    private final ApplicationEventPublisher events;
    private final JdbcTemplate jdbc;
    private final UserService userService;
    private final GoRules goRules;
    private final EloService eloService;
    private final ObjectMapper objectMapper;

    @Transactional
    public com.usc.boardgames.gousc.model.dto.Game create(Long creatorId, BoardSize size, GameMode mode)
            throws UserNotFoundException {
        var creatorEntity = userService.entity(creatorId);
        var game = new Game(size, mode, creatorEntity);
        return com.usc.boardgames.gousc.model.dto.Game.from(gameRepository.save(game));
    }

    @Transactional
    public com.usc.boardgames.gousc.model.dto.Game findOpponent(Long userId) throws UserNotFoundException {
        // Una sola decisión de emparejamiento a la vez, también si hay varias instancias.
        jdbc.execute("select pg_advisory_xact_lock(17426, 1)");
        var user = userService.entity(userId);
        var current = gameRepository.findCurrentMatch(userId, Limit.of(1));
        if (!current.isEmpty()) return com.usc.boardgames.gousc.model.dto.Game.from(current.getFirst());

        var candidates = gameRepository.findWaitingMatch(userId, user.getElo() - 200, user.getElo() + 200, Limit.of(1));
        if (!candidates.isEmpty()) return activate(candidates.getFirst(), user);
        return com.usc.boardgames.gousc.model.dto.Game.from(
                gameRepository.save(new Game(BoardSize.NINE, GameMode.RANKED, user).setMatchmaking(true)));
    }

    @Transactional
    public com.usc.boardgames.gousc.model.dto.Game join(Long gameId, Long joinerId)
            throws GameNotFoundException, GameFullException, GameStateException, UserNotFoundException {
        var game = findForUpdate(gameId);
        if (game.getWhitePlayer() != null) {
            throw new GameFullException(gameId);
        }
        if (game.getStatus() != GameStatus.WAITING) {
            throw new GameStateException(gameId, "La partida ya no admite jugadores");
        }
        if (Boolean.TRUE.equals(game.getMatchmaking())) {
            throw new GameStateException(gameId, "Usa Buscar rival para jugar en esta sala");
        }
        if (game.getBlackPlayer().getId().equals(joinerId)) {
            throw new GameStateException(gameId, "Ya eres el jugador de las negras");
        }
        if (game.getReservedFor() != null && !game.getReservedFor().getId().equals(joinerId)) {
            throw new GameStateException(gameId, "Esta revancha está reservada para otro jugador");
        }
        return activate(game, userService.entity(joinerId));
    }

    /**
     * Ofrece la revancha de una partida terminada: crea una sala del mismo tamaño y modo
     * que solo el rival puede aceptar. Si el rival ya la había ofrecido, pedirla la acepta;
     * si quien la ofreció la vuelve a pedir, recibe la misma sala.
     */
    @Transactional
    public com.usc.boardgames.gousc.model.dto.Game rematch(Long gameId, Long userId)
            throws GameNotFoundException, GameStateException, NotAPlayerException, UserNotFoundException {
        var game = findForUpdate(gameId);
        if (game.getStatus() != GameStatus.FINISHED && game.getStatus() != GameStatus.ABANDONED) {
            throw new GameStateException(gameId, "La partida todavía no ha terminado");
        }
        if (game.getWhitePlayer() == null) {
            throw new GameStateException(gameId, "Esta partida no llegó a empezar");
        }
        colorOf(game, userId);   // solo los jugadores

        if (game.getRematchId() != null) {
            var offer = findForUpdate(game.getRematchId());
            if (offer.getStatus() == GameStatus.WAITING) {
                if (offer.getBlackPlayer().getId().equals(userId)) return com.usc.boardgames.gousc.model.dto.Game.from(offer);
                return activate(offer, userService.entity(userId));
            }
            if (offer.getStatus() != GameStatus.ABANDONED || offer.getWhitePlayer() != null) {
                return com.usc.boardgames.gousc.model.dto.Game.from(offer);   // ya se está jugando o se jugó
            }
            // la oferta anterior se rechazó o se canceló: se puede volver a ofrecer
        }

        var requester = userService.entity(userId);
        var rival = game.getBlackPlayer().getId().equals(userId) ? game.getWhitePlayer() : game.getBlackPlayer();
        var offer = gameRepository.save(new Game(game.getBoardSize(), game.getMode(), requester)
                .setReservedFor(rival)
                .setRematchOf(game.getId()));
        game.setRematchId(offer.getId());
        return changed(offer);
    }

    private com.usc.boardgames.gousc.model.dto.Game activate(
            Game game, com.usc.boardgames.gousc.model.entity.User whitePlayer) {
        game.setWhitePlayer(whitePlayer).setStatus(GameStatus.ACTIVE);
        return changed(game);
    }

    private com.usc.boardgames.gousc.model.dto.Game changed(Game game) {
        events.publishEvent(new GameEvents.Changed(game.getId()));
        // quien sigue en la partida anterior ve al momento si la revancha se acepta o se cancela
        // (solo antes de la primera jugada: luego ya no le interesa cada movimiento)
        if (game.getRematchOf() != null && game.getMoveHistory().isEmpty()) {
            events.publishEvent(new GameEvents.Changed(game.getRematchOf()));
        }
        return com.usc.boardgames.gousc.model.dto.Game.from(game);
    }

    @Transactional
    public com.usc.boardgames.gousc.model.dto.Game leave(Long gameId, Long userId)
            throws GameNotFoundException, GameStateException, NotAPlayerException {
        var game = findForUpdate(gameId);
        if (game.getStatus() == GameStatus.FINISHED || game.getStatus() == GameStatus.ABANDONED) {
            throw new GameStateException(gameId, "La partida ya ha terminado");
        }

        // El rival invitado a una revancha la rechaza: la sala se cancela sin ganador
        if (game.getStatus() == GameStatus.WAITING && game.getReservedFor() != null
                && game.getReservedFor().getId().equals(userId)) {
            game.setStatus(GameStatus.ABANDONED).setFinishedAt(LocalDateTime.now());
            return changed(game);
        }

        StoneColor color;
        if (game.getBlackPlayer().getId().equals(userId)) {
            color = StoneColor.BLACK;
        } else if (game.getWhitePlayer() != null && game.getWhitePlayer().getId().equals(userId)) {
            color = StoneColor.WHITE;
        } else {
            throw new NotAPlayerException(gameId);
        }

        game.setStatus(GameStatus.ABANDONED).setFinishedAt(LocalDateTime.now());
        // Si había rival (partida en juego), gana el otro jugador
        if (color == StoneColor.BLACK && game.getWhitePlayer() != null) {
            game.setWinner(game.getWhitePlayer());
        } else if (color == StoneColor.WHITE) {
            game.setWinner(game.getBlackPlayer());
        }
        if (game.getWinner() != null) {
            applyElo(game, game.getWinner(),
                    color == StoneColor.BLACK ? game.getBlackPlayer() : game.getWhitePlayer());
        }
        return changed(game);
    }

    /** Partidas filtradas por los campos no nulos de la sonda (Query By Example), paginadas. */
    public Page<com.usc.boardgames.gousc.model.dto.Game> list(GameStatus status, GameMode mode, PageRequest page) {
        var probe = new Game().setStatus(status).setMode(mode);
        return gameRepository.findAll(Example.of(probe), page)
                .map(com.usc.boardgames.gousc.model.dto.Game::from);
    }

    public List<com.usc.boardgames.gousc.model.dto.Game> listByUser(Long userId) throws UserNotFoundException {
        var entity = userService.entity(userId);
        return gameRepository.findByBlackPlayerOrWhitePlayerOrderByCreatedAtDesc(entity, entity).stream()
                .map(com.usc.boardgames.gousc.model.dto.Game::from)
                .toList();
    }

    public com.usc.boardgames.gousc.model.dto.Game get(Long gameId) throws GameNotFoundException {
        return com.usc.boardgames.gousc.model.dto.Game.from(find(gameId));
    }

    /**
     * Ejecuta una jugada (colocar piedra o pasar). Valida turno y estado de la
     * partida, aplica las reglas del Go y persiste el nuevo estado.
     */
    @Transactional
    public com.usc.boardgames.gousc.model.dto.Game playMove(Long gameId, Long userId,
                                                             com.usc.boardgames.gousc.model.dto.Move move)
            throws GameNotFoundException, GameStateException, InvalidMoveException, NotAPlayerException {
        var game = findForUpdate(gameId);
        if (game.getStatus() != GameStatus.ACTIVE) {
            throw new GameStateException(gameId, "La partida no está en curso");
        }
        StoneColor color = colorOf(game, userId);
        if (color != game.getCurrentTurn()) {
            throw new InvalidMoveException(InvalidMoveException.Reason.NOT_YOUR_TURN);
        }

        if (move.isPass()) {
            return doPass(game);
        }
        if (!move.isValidMove()) {
            throw new InvalidMoveException(InvalidMoveException.Reason.OUT_OF_RANGE);
        }

        Map<String, String> board = toBoard(game.getBoardState());
        Map<String, String> previous = toBoard(game.getPreviousBoardState());
        var outcome = goRules.placeStone(board, game.getBoardSize().getSize(),
                move.x(), move.y(), color, previous);

        game.setPreviousBoardState(toJson(board));
        game.setBoardState(toJson(outcome.board()));
        if (color == StoneColor.BLACK) {
            game.setCapturesBlack(game.getCapturesBlack() + outcome.captures());
        } else {
            game.setCapturesWhite(game.getCapturesWhite() + outcome.captures());
        }
        game.setCurrentTurn(color.opposite());
        game.setConsecutivePasses(0);
        appendMove(game, goRules.formatCoordinate(move.x(), move.y()));

        return changed(game);
    }

    private com.usc.boardgames.gousc.model.dto.Game doPass(Game game) {
        game.setConsecutivePasses(game.getConsecutivePasses() + 1);
        game.setCurrentTurn(game.getCurrentTurn().opposite());
        appendMove(game, "-");

        if (game.getConsecutivePasses() >= 2) {
            finishGame(game);
        }
        return changed(game);
    }

    private void finishGame(Game game) {
        Map<String, String> board = toBoard(game.getBoardState());
        int[] territory = goRules.calculateTerritory(board, game.getBoardSize().getSize());

        double blackScore = game.getCapturesBlack() + territory[0];
        double whiteScore = game.getCapturesWhite() + territory[1] + game.getKomi();

        game.setStatus(GameStatus.FINISHED)
                .setFinishedAt(LocalDateTime.now())
                .setFinalScoreBlack(blackScore)
                .setFinalScoreWhite(whiteScore);

        if (blackScore > whiteScore) {
            game.setWinner(game.getBlackPlayer());
            applyElo(game, game.getBlackPlayer(), game.getWhitePlayer());
        } else {
            game.setWinner(game.getWhitePlayer());
            applyElo(game, game.getWhitePlayer(), game.getBlackPlayer());
        }
    }

    private void applyElo(Game game,
                          com.usc.boardgames.gousc.model.entity.User winner,
                          com.usc.boardgames.gousc.model.entity.User loser) {
        if (game.getMode() != GameMode.RANKED) {
            return;
        }
        int[] deltas = eloService.deltas(winner.getElo(), loser.getElo());
        userService.recordResult(winner, loser, deltas[0], deltas[1]);
        if (winner.getId().equals(game.getBlackPlayer().getId())) {
            game.setEloChangeBlack(deltas[0]).setEloChangeWhite(deltas[1]);
        } else {
            game.setEloChangeBlack(deltas[1]).setEloChangeWhite(deltas[0]);
        }
    }

    private Game findForUpdate(Long gameId) throws GameNotFoundException {
        return gameRepository.findForUpdate(gameId)
                .orElseThrow(() -> new GameNotFoundException(gameId));
    }

    private Game find(Long gameId) throws GameNotFoundException {
        return gameRepository.findById(gameId)
                .orElseThrow(() -> new GameNotFoundException(gameId));
    }

    private StoneColor colorOf(Game game, Long userId) throws NotAPlayerException {
        if (game.getBlackPlayer().getId().equals(userId)) {
            return StoneColor.BLACK;
        }
        if (game.getWhitePlayer() != null && game.getWhitePlayer().getId().equals(userId)) {
            return StoneColor.WHITE;
        }
        throw new NotAPlayerException(game.getId());
    }

    private void appendMove(Game game, String entry) {
        game.setMoveHistory(game.getMoveHistory().isEmpty()
                ? entry
                : game.getMoveHistory() + "," + entry);
    }

    private Map<String, String> toBoard(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (JacksonException e) {
            throw new IllegalStateException("Estado de tablero corrupto", e);
        }
    }

    private String toJson(Map<String, String> board) {
        try {
            return objectMapper.writeValueAsString(board);
        } catch (JacksonException e) {
            throw new IllegalStateException("No se pudo serializar el tablero", e);
        }
    }
}

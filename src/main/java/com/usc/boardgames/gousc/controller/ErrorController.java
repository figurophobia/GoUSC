package com.usc.boardgames.gousc.controller;

import com.usc.boardgames.gousc.exception.DuplicateFriendshipException;
import com.usc.boardgames.gousc.exception.DuplicateUserException;
import com.usc.boardgames.gousc.exception.FriendshipNotFoundException;
import com.usc.boardgames.gousc.exception.FriendshipStateException;
import com.usc.boardgames.gousc.exception.GameFullException;
import com.usc.boardgames.gousc.exception.GameNotFoundException;
import com.usc.boardgames.gousc.exception.GameStateException;
import com.usc.boardgames.gousc.exception.InvalidRefreshTokenException;
import com.usc.boardgames.gousc.exception.InvalidMoveException;
import com.usc.boardgames.gousc.exception.MessageNotFoundException;
import com.usc.boardgames.gousc.exception.NotAPlayerException;
import com.usc.boardgames.gousc.utils.patch.exceptions.JsonPatchFailedException;
import org.springframework.data.core.PropertyReferenceException;
import com.usc.boardgames.gousc.exception.UserNotFoundException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.MvcUriComponentsBuilder;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.net.URI;
import java.util.Map;

@RestControllerAdvice
public class ErrorController extends ResponseEntityExceptionHandler {

    @ExceptionHandler(UserNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse handle(UserNotFoundException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        error.setDetail("No existe ningún usuario con identificador " + ex.getIdentifier());
        error.setType(uri("user-not-found"));
        error.setTitle("Usuario no encontrado");
        return ErrorResponse.builder(ex, error).build();
    }

    @ExceptionHandler(DuplicateUserException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handle(DuplicateUserException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        error.setDetail("El usuario " + ex.getUser().getUsername() + " ya existe en la base de datos");
        error.setType(uri("duplicated-user"));
        error.setTitle("Usuario ya existente");
        return ErrorResponse.builder(ex, error)
                .header(HttpHeaders.LOCATION, MvcUriComponentsBuilder
                        .fromMethodName(UserController.class, "get", ex.getUser().getId(), null)
                        .build().toUriString())
                .build();
    }

    @ExceptionHandler(BadCredentialsException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public ErrorResponse handle(BadCredentialsException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.UNAUTHORIZED);
        // Mismo error para usuario inexistente y contraseña incorrecta: no revela qué usuarios existen
        error.setDetail("Usuario o contraseña incorrectos");
        error.setType(uri("bad-credentials"));
        error.setTitle("Credenciales inválidas");
        return ErrorResponse.builder(ex, error).build();
    }

    @ExceptionHandler(InvalidRefreshTokenException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public ErrorResponse handle(InvalidRefreshTokenException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.UNAUTHORIZED);
        error.setDetail("El refresh token no existe, ha caducado o ya se usó. Inicia sesión de nuevo");
        error.setType(uri("invalid-refresh-token"));
        error.setTitle("Refresh token inválido");
        return ErrorResponse.builder(ex, error).build();
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorResponse handle(AccessDeniedException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        error.setDetail("No tienes permiso para realizar esta operación");
        error.setType(uri("forbidden"));
        error.setTitle("Acceso denegado");
        return ErrorResponse.builder(ex, error).build();
    }

    @ExceptionHandler(GameNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse handle(GameNotFoundException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        error.setDetail("No existe ninguna partida con id " + ex.getGameId());
        error.setType(uri("game-not-found"));
        error.setTitle("Partida no encontrada");
        return ErrorResponse.builder(ex, error).build();
    }

    @ExceptionHandler(NotAPlayerException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorResponse handle(NotAPlayerException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        error.setDetail("No participas en la partida " + ex.getGameId());
        error.setType(uri("not-a-player"));
        error.setTitle("No eres jugador de esta partida");
        return ErrorResponse.builder(ex, error).build();
    }

    @ExceptionHandler(MessageNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse handle(MessageNotFoundException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        error.setDetail("No existe ningún mensaje con id " + ex.getMessageId());
        error.setType(uri("message-not-found"));
        error.setTitle("Mensaje no encontrado");
        return ErrorResponse.builder(ex, error).build();
    }

    @ExceptionHandler(GameFullException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handle(GameFullException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        error.setDetail("La partida " + ex.getGameId() + " ya tiene ambos jugadores");
        error.setType(uri("game-full"));
        error.setTitle("Partida completa");
        return ErrorResponse.builder(ex, error).build();
    }

    @ExceptionHandler(GameStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handle(GameStateException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        error.setDetail(ex.getMessage());
        error.setType(uri("game-state"));
        error.setTitle("Estado de partida no válido");
        return ErrorResponse.builder(ex, error).build();
    }

    @ExceptionHandler(InvalidMoveException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handle(InvalidMoveException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        error.setDetail("Jugada inválida: " + ex.getReason());
        error.setType(uri("invalid-move"));
        error.setTitle("Jugada inválida");
        return ErrorResponse.builder(ex, error).build();
    }

    @ExceptionHandler(FriendshipNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse handle(FriendshipNotFoundException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        error.setDetail("No existe ninguna solicitud de amistad con id " + ex.getFriendshipId());
        error.setType(uri("friendship-not-found"));
        error.setTitle("Solicitud de amistad no encontrada");
        return ErrorResponse.builder(ex, error).build();
    }

    @ExceptionHandler(DuplicateFriendshipException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handle(DuplicateFriendshipException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        error.setDetail("Ya existe una solicitud de amistad entre "
                + ex.getFriendship().getRequester().getUsername() + " y "
                + ex.getFriendship().getAddressee().getUsername());
        error.setType(uri("duplicated-friendship"));
        error.setTitle("Solicitud de amistad duplicada");
        return ErrorResponse.builder(ex, error).build();
    }

    @ExceptionHandler(FriendshipStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handle(FriendshipStateException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        error.setDetail(ex.getMessage());
        error.setType(uri("friendship-state"));
        error.setTitle("Estado de solicitud no válido");
        return ErrorResponse.builder(ex, error).build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handle(IllegalArgumentException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        error.setDetail(ex.getMessage());
        error.setType(uri("bad-request"));
        error.setTitle("Petición inválida");
        return ErrorResponse.builder(ex, error).build();
    }

    @ExceptionHandler(JsonPatchFailedException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handle(JsonPatchFailedException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        error.setDetail(ex.getMessage());
        error.setType(uri("patch-failed"));
        error.setTitle("No se pudo aplicar el parche");
        return ErrorResponse.builder(ex, error).build();
    }

    /** ?sort= con un campo que no existe en la entidad. */
    @ExceptionHandler(PropertyReferenceException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handle(PropertyReferenceException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        error.setDetail("No se puede ordenar por '" + ex.getPropertyName() + "'");
        error.setType(uri("bad-request"));
        error.setTitle("Petición inválida");
        return ErrorResponse.builder(ex, error).build();
    }

    /** Validación de @Valid: además del primer error en detail, la lista completa en errors[]. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            org.springframework.web.bind.MethodArgumentNotValidException ex,
            org.springframework.http.HttpHeaders headers,
            org.springframework.http.HttpStatusCode status,
            org.springframework.web.context.request.WebRequest request) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        var errors = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> Map.of("field", e.getField(),
                        "message", e.getDefaultMessage() != null ? e.getDefaultMessage() : "campo inválido"))
                .toList();
        error.setDetail(errors.isEmpty() ? "Datos de entrada inválidos"
                : errors.getFirst().get("field") + ": " + errors.getFirst().get("message"));
        error.setType(uri("bad-request"));
        error.setTitle("Petición inválida");
        error.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(error);
    }

    @Override
    protected ResponseEntity<Object> handleMissingServletRequestParameter(
            org.springframework.web.bind.MissingServletRequestParameterException ex,
            org.springframework.http.HttpHeaders headers,
            org.springframework.http.HttpStatusCode status,
            org.springframework.web.context.request.WebRequest request) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        error.setDetail("Falta el parámetro obligatorio: " + ex.getParameterName());
        error.setType(uri("bad-request"));
        error.setTitle("Petición inválida");
        return ResponseEntity.badRequest().body(error);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            org.springframework.http.converter.HttpMessageNotReadableException ex,
            org.springframework.http.HttpHeaders headers,
            org.springframework.http.HttpStatusCode status,
            org.springframework.web.context.request.WebRequest request) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        error.setDetail("Cuerpo de la petición inválido o mal formado");
        error.setType(uri("bad-request"));
        error.setTitle("Petición inválida");
        return ResponseEntity.badRequest().body(error);
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            org.springframework.beans.TypeMismatchException ex,
            org.springframework.http.HttpHeaders headers,
            org.springframework.http.HttpStatusCode status,
            org.springframework.web.context.request.WebRequest request) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        error.setDetail("Valor inválido para el parámetro: " + ex.getPropertyName());
        error.setType(uri("bad-request"));
        error.setTitle("Petición inválida");
        return ResponseEntity.badRequest().body(error);
    }

    private static URI uri(String slug) {
        return MvcUriComponentsBuilder.fromController(ErrorController.class)
                .pathSegment("error", slug).build().toUri();
    }
}

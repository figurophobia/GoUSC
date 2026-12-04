package com.usc.boardgames.gousc.service;

import com.usc.boardgames.gousc.exception.GameNotFoundException;
import com.usc.boardgames.gousc.exception.GameStateException;
import com.usc.boardgames.gousc.exception.MessageNotFoundException;
import com.usc.boardgames.gousc.exception.NotAPlayerException;
import com.usc.boardgames.gousc.exception.UserNotFoundException;
import com.usc.boardgames.gousc.model.dto.Message;
import com.usc.boardgames.gousc.model.entity.GameStatus;
import com.usc.boardgames.gousc.repository.GameRepository;
import com.usc.boardgames.gousc.repository.MessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class MessageService {

    private final MessageRepository messageRepository;
    private final ApplicationEventPublisher events;
    private final GameRepository gameRepository;
    private final UserService userService;

    /** Mensaje privado entre dos usuarios (chat de amigos). */
    @Transactional
    public Message sendPrivate(Long senderId, Long recipientId, String content)
            throws UserNotFoundException {
        var senderEntity = userService.entity(senderId);
        var recipientEntity = userService.entity(recipientId);
        if (senderEntity.getId().equals(recipientEntity.getId())) {
            throw new IllegalArgumentException("No puedes enviarte un mensaje a ti mismo");
        }
        var message = new com.usc.boardgames.gousc.model.entity.Message(
                senderEntity, recipientEntity, null, content);
        return Message.from(messageRepository.save(message));
    }

    /** Mensaje en el chat de una partida (solo jugadores). */
    @Transactional
    public Message sendGame(Long gameId, Long senderId, String content)
            throws GameNotFoundException, GameStateException, NotAPlayerException, UserNotFoundException {
        var game = gameRepository.findForUpdate(gameId)
                .orElseThrow(() -> new GameNotFoundException(gameId));
        if (game.getStatus() != GameStatus.ACTIVE) {
            throw new GameStateException(gameId, "La partida no está en curso");
        }
        if (!isPlayer(game, senderId)) {
            throw new NotAPlayerException(gameId);
        }
        var senderEntity = userService.entity(senderId);

        var message = new com.usc.boardgames.gousc.model.entity.Message(
                senderEntity, null, game, content);
        Message saved = Message.from(messageRepository.save(message));
        events.publishEvent(new GameEvents.Changed(gameId));
        return saved;
    }

    /** Un mensaje concreto: lo ven el remitente, el destinatario o los jugadores de su partida. */
    public Message get(Long messageId, Long userId) throws MessageNotFoundException {
        var message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFoundException(messageId));
        boolean allowed = message.getSender().getId().equals(userId)
                || (message.getRecipient() != null && message.getRecipient().getId().equals(userId))
                || (message.getGame() != null && isPlayer(message.getGame(), userId));
        if (!allowed) {
            throw new AccessDeniedException("No puedes leer este mensaje");
        }
        return Message.from(message);
    }

    /** Conversación privada entre dos usuarios: página de mensajes anteriores al cursor, en orden cronológico. */
    public List<Message> listPrivate(Long userId, Long otherId, Long before, int limit) throws UserNotFoundException {
        var a = userService.entity(userId);
        var b = userService.entity(otherId);
        return chronological(messageRepository.findPrivateConversation(a, b, cursor(before), Limit.of(limit)));
    }

    /** Mensajes de una partida: página anterior al cursor, en orden cronológico. */
    public List<Message> listGame(Long gameId, Long before, int limit) throws GameNotFoundException {
        if (!gameRepository.existsById(gameId)) {
            throw new GameNotFoundException(gameId);
        }
        return chronological(messageRepository.findByGameIdAndIdLessThanOrderByIdDesc(
                gameId, cursor(before), Limit.of(limit)));
    }

    private static boolean isPlayer(com.usc.boardgames.gousc.model.entity.Game game, Long userId) {
        return game.getBlackPlayer().getId().equals(userId)
                || (game.getWhitePlayer() != null && game.getWhitePlayer().getId().equals(userId));
    }

    /** Sin cursor se empieza por el mensaje más reciente. */
    private static Long cursor(Long before) {
        return before != null ? before : Long.MAX_VALUE;
    }

    /** El repositorio devuelve del más nuevo al más viejo; el chat se pinta en orden cronológico. */
    private static List<Message> chronological(List<com.usc.boardgames.gousc.model.entity.Message> page) {
        return page.reversed().stream().map(Message::from).toList();
    }
}

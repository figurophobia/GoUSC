package com.usc.boardgames.gousc.service;

import com.usc.boardgames.gousc.exception.GameNotFoundException;
import com.usc.boardgames.gousc.exception.GameStateException;
import com.usc.boardgames.gousc.exception.UserNotFoundException;
import com.usc.boardgames.gousc.model.dto.Message;
import com.usc.boardgames.gousc.model.dto.User;
import com.usc.boardgames.gousc.model.entity.GameStatus;
import com.usc.boardgames.gousc.repository.GameRepository;
import com.usc.boardgames.gousc.repository.MessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class MessageService {

    private final MessageRepository messageRepository;
    private final GameRepository gameRepository;
    private final UserService userService;

    /** Mensaje privado entre dos usuarios (chat de amigos). */
    @Transactional
    public Message sendPrivate(User sender, Long recipientId, String content)
            throws UserNotFoundException {
        var senderEntity = userService.entity(sender.id());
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
    public Message sendGame(Long gameId, User sender, String content)
            throws GameNotFoundException, GameStateException, UserNotFoundException {
        var game = gameRepository.findById(gameId)
                .orElseThrow(() -> new GameNotFoundException(gameId));
        if (game.getStatus() != GameStatus.ACTIVE) {
            throw new GameStateException(gameId, "La partida no está en curso");
        }
        var senderEntity = userService.entity(sender.id());
        boolean isPlayer = game.getBlackPlayer().getId().equals(senderEntity.getId())
                || (game.getWhitePlayer() != null
                    && game.getWhitePlayer().getId().equals(senderEntity.getId()));
        if (!isPlayer) {
            throw new GameStateException(gameId, "No participas en esta partida");
        }

        var message = new com.usc.boardgames.gousc.model.entity.Message(
                senderEntity, null, game, content);
        return Message.from(messageRepository.save(message));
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

    /** Sin cursor se empieza por el mensaje más reciente. */
    private static Long cursor(Long before) {
        return before != null ? before : Long.MAX_VALUE;
    }

    /** El repositorio devuelve del más nuevo al más viejo; el chat se pinta en orden cronológico. */
    private static List<Message> chronological(List<com.usc.boardgames.gousc.model.entity.Message> page) {
        return page.reversed().stream().map(Message::from).toList();
    }
}

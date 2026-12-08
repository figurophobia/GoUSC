package com.usc.boardgames.gousc.service;

import com.usc.boardgames.gousc.exception.DuplicateFriendshipException;
import com.usc.boardgames.gousc.exception.FriendshipNotFoundException;
import com.usc.boardgames.gousc.exception.FriendshipStateException;
import com.usc.boardgames.gousc.exception.UserNotFoundException;
import com.usc.boardgames.gousc.model.dto.Friendship;
import com.usc.boardgames.gousc.model.dto.User;
import com.usc.boardgames.gousc.model.entity.FriendshipStatus;
import com.usc.boardgames.gousc.repository.FriendshipRepository;
import lombok.RequiredArgsConstructor;
import com.usc.boardgames.gousc.utils.patch.JsonPatch;
import com.usc.boardgames.gousc.utils.patch.JsonPatchOperation;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class FriendshipService {

    private final FriendshipRepository friendshipRepository;
    private final UserService userService;
    private final ObjectMapper objectMapper;

    @Transactional
    public Friendship request(Long requesterId, Long addresseeId)
            throws UserNotFoundException, DuplicateFriendshipException {
        var requesterEntity = userService.entity(requesterId);
        var addresseeEntity = userService.entity(addresseeId);

        if (requesterEntity.getId().equals(addresseeEntity.getId())) {
            throw new IllegalArgumentException("No puedes enviarte una solicitud a ti mismo");
        }

        var direct = friendshipRepository.findByRequesterAndAddressee(requesterEntity, addresseeEntity);
        var reverse = friendshipRepository.findByRequesterAndAddressee(addresseeEntity, requesterEntity);
        if (direct.isPresent()) {
            throw new DuplicateFriendshipException(direct.get());
        }
        if (reverse.isPresent()) {
            throw new DuplicateFriendshipException(reverse.get());
        }

        var friendship = new com.usc.boardgames.gousc.model.entity.Friendship(requesterEntity, addresseeEntity);
        return Friendship.from(friendshipRepository.save(friendship));
    }

    /**
     * Responde a una solicitud con JSON-Patch: {"op":"replace","path":"/status","value":"ACCEPTED"|"REJECTED"}.
     * Solo el destinatario puede responder, y solo mientras esté pendiente.
     */
    @Transactional
    public Friendship update(Long friendshipId, Long currentId, List<JsonPatchOperation> patch)
            throws FriendshipNotFoundException, FriendshipStateException {
        var friendship = find(friendshipId);
        if (!friendship.getAddressee().getId().equals(currentId)) {
            throw new AccessDeniedException("Solo el destinatario puede responder a la solicitud");
        }
        if (friendship.getStatus() != FriendshipStatus.PENDING) {
            throw new FriendshipStateException(friendshipId, "La solicitud ya fue resuelta");
        }
        for (var op : patch) {
            if (op.path() == null || !op.path().toString().equals("/status")) {
                throw new IllegalArgumentException("Solo se puede modificar /status");
            }
        }
        var document = objectMapper.createObjectNode().put("status", friendship.getStatus().name());
        var status = FriendshipStatus.valueOf(JsonPatch.apply(patch, document).path("status").asString());
        if (status == FriendshipStatus.PENDING) {
            throw new IllegalArgumentException("El estado debe ser ACCEPTED o REJECTED");
        }
        friendship.setStatus(status);
        return Friendship.from(friendshipRepository.save(friendship));
    }

    /** Una solicitud concreta: solo la ven sus dos implicados. */
    public Friendship get(Long friendshipId, Long currentId) throws FriendshipNotFoundException {
        var friendship = find(friendshipId);
        if (!friendship.getRequester().getId().equals(currentId)
                && !friendship.getAddressee().getId().equals(currentId)) {
            throw new AccessDeniedException("La solicitud no es tuya");
        }
        return Friendship.from(friendship);
    }

    /** Solicitudes enviadas y recibidas del usuario, filtradas por estado si se indica. */
    public List<Friendship> list(Long userId, FriendshipStatus status) throws UserNotFoundException {
        var entity = userService.entity(userId);
        var found = status == null
                ? friendshipRepository.findByRequesterOrAddressee(entity, entity)
                : friendshipRepository.findByRequesterAndStatusOrAddresseeAndStatus(entity, status, entity, status);
        return found.stream().map(Friendship::from).toList();
    }

    /** Lista de amigos aceptados (el otro lado de cada relación). */
    public List<User> listFriends(Long userId) throws UserNotFoundException {
        var entity = userService.entity(userId);
        return friendshipRepository
                .findByRequesterAndStatusOrAddresseeAndStatus(entity, FriendshipStatus.ACCEPTED,
                        entity, FriendshipStatus.ACCEPTED)
                .stream()
                .map(f -> f.getRequester().getId().equals(entity.getId()) ? f.getAddressee() : f.getRequester())
                .map(User::publicFrom)
                .toList();
    }

    private com.usc.boardgames.gousc.model.entity.Friendship find(Long friendshipId)
            throws FriendshipNotFoundException {
        return friendshipRepository.findById(friendshipId)
                .orElseThrow(() -> new FriendshipNotFoundException(friendshipId));
    }
}

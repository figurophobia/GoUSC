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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class FriendshipService {

    private final FriendshipRepository friendshipRepository;
    private final UserService userService;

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

    @Transactional
    public Friendship accept(Long friendshipId, Long currentId)
            throws FriendshipNotFoundException, FriendshipStateException, UserNotFoundException {
        var friendship = find(friendshipId);
        requireAddressee(friendship, currentId);
        if (friendship.getStatus() != FriendshipStatus.PENDING) {
            throw new FriendshipStateException(friendshipId, "La solicitud ya fue resuelta");
        }
        friendship.setStatus(FriendshipStatus.ACCEPTED);
        return Friendship.from(friendshipRepository.save(friendship));
    }

    @Transactional
    public Friendship reject(Long friendshipId, Long currentId)
            throws FriendshipNotFoundException, FriendshipStateException, UserNotFoundException {
        var friendship = find(friendshipId);
        requireAddressee(friendship, currentId);
        if (friendship.getStatus() != FriendshipStatus.PENDING) {
            throw new FriendshipStateException(friendshipId, "La solicitud ya fue resuelta");
        }
        friendship.setStatus(FriendshipStatus.REJECTED);
        return Friendship.from(friendshipRepository.save(friendship));
    }

    /** Lista de amigos aceptados (el otro lado de cada relación). */
    public List<User> listFriends(Long userId) throws UserNotFoundException {
        var entity = userService.entity(userId);
        return friendshipRepository
                .findByRequesterAndStatusOrAddresseeAndStatus(entity, FriendshipStatus.ACCEPTED,
                        entity, FriendshipStatus.ACCEPTED)
                .stream()
                .map(f -> f.getRequester().getId().equals(entity.getId()) ? f.getAddressee() : f.getRequester())
                .map(User::from)
                .toList();
    }

    /** Solicitudes de amistad recibidas pendientes de respuesta. */
    public List<Friendship> listPending(Long userId) throws UserNotFoundException {
        var entity = userService.entity(userId);
        return friendshipRepository.findByAddresseeAndStatus(entity, FriendshipStatus.PENDING).stream()
                .map(Friendship::from)
                .toList();
    }

    private com.usc.boardgames.gousc.model.entity.Friendship find(Long friendshipId)
            throws FriendshipNotFoundException {
        return friendshipRepository.findById(friendshipId)
                .orElseThrow(() -> new FriendshipNotFoundException(friendshipId));
    }

    private void requireAddressee(com.usc.boardgames.gousc.model.entity.Friendship friendship, Long currentId)
            throws FriendshipStateException, UserNotFoundException {
        if (!friendship.getAddressee().getId().equals(userService.entity(currentId).getId())) {
            throw new FriendshipStateException(friendship.getId(),
                    "Solo el destinatario puede responder a la solicitud");
        }
    }
}

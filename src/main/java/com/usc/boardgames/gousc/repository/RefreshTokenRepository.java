package com.usc.boardgames.gousc.repository;

import com.usc.boardgames.gousc.model.entity.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, String> {

    void deleteAllByUserId(Long userId);
}

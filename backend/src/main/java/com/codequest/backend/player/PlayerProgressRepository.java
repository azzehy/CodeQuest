package com.codequest.backend.player;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface PlayerProgressRepository extends JpaRepository<PlayerProgress, UUID> {

	/** Row lock, so two finishing attempts for one player update XP and streak one after the other. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from PlayerProgress p where p.playerId = :id")
	Optional<PlayerProgress> findForUpdate(UUID id);
}

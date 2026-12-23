package com.codequest.backend.challenge;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

interface ChallengeRepository extends JpaRepository<Challenge, UUID>, JpaSpecificationExecutor<Challenge> {

	boolean existsBySeedKey(String seedKey);

	@Query("select c.id from Challenge c where c.status = :status")
	List<UUID> findIdsByStatus(ChallengeStatus status);
}

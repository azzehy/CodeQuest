package com.codequest.backend.player;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface PlayerRepository extends JpaRepository<Player, UUID> {

	boolean existsByUsernameIgnoreCase(String username);

	boolean existsByEmailIgnoreCase(String email);

	Optional<Player> findByUsernameIgnoreCase(String username);

	Optional<Player> findByEmailIgnoreCase(String email);
}

package com.codequest.backend.player;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface PlayerProgressRepository extends JpaRepository<PlayerProgress, UUID> {
}

package com.studybloom.battles;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface BattleRoomRepository extends JpaRepository<BattleRoom, UUID> {
    Optional<BattleRoom> findByRoomCodeIgnoreCase(String roomCode);
}

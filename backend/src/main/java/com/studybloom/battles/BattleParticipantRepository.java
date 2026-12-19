package com.studybloom.battles;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BattleParticipantRepository extends JpaRepository<BattleParticipant, UUID> {
    List<BattleParticipant> findByRoomIdOrderByScoreDescJoinedAtAsc(UUID roomId);
    Optional<BattleParticipant> findByRoomIdAndUserId(UUID roomId, UUID userId);
}

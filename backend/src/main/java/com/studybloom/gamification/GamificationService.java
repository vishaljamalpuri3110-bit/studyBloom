package com.studybloom.gamification;

import com.studybloom.common.StudyBloomException;
import com.studybloom.student.StudentProfile;
import com.studybloom.student.StudentProfileRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class GamificationService {

    public record EarnedBadgeDto(String code, String name, String description, int xpReward, Instant earnedAt) {}

    public record GamificationSummaryDto(
            int xp,
            int level,
            int currentStreak,
            int streakShields,
            List<EarnedBadgeDto> earnedBadges,
            List<Badge> availableBadges
    ) {}

    public record LeaderboardEntryDto(int rank, String displayName, int xp, int currentStreak, boolean isCurrentUser) {}

    private final StudentProfileRepository profileRepository;
    private final BadgeRepository badgeRepository;
    private final StudentBadgeRepository studentBadgeRepository;

    public GamificationService(
            StudentProfileRepository profileRepository,
            BadgeRepository badgeRepository,
            StudentBadgeRepository studentBadgeRepository
    ) {
        this.profileRepository = profileRepository;
        this.badgeRepository = badgeRepository;
        this.studentBadgeRepository = studentBadgeRepository;
    }

    @Transactional
    public void recordStudyActivity(UUID userId, int xpDelta) {
        StudentProfile profile = profileRepository.findById(userId)
                .orElseThrow(() -> StudyBloomException.notFound("Student profile not found."));
        if (xpDelta > 0) {
            profile.setXp(profile.getXp() + xpDelta);
        }
        if (profile.getCurrentStreak() == 0) {
            profile.setCurrentStreak(1);
        }
        profileRepository.save(profile);
    }

    @Transactional
    public void awardBadgeIfMissing(UUID userId, String badgeCode) {
        Badge badge = badgeRepository.findByCode(badgeCode).orElse(null);
        if (badge == null || studentBadgeRepository.existsByUserIdAndBadgeId(userId, badge.getId())) {
            return;
        }
        studentBadgeRepository.save(new StudentBadge(userId, badge.getId()));
        StudentProfile profile = profileRepository.findById(userId).orElse(null);
        if (profile != null) {
            profile.setXp(profile.getXp() + badge.getXpReward());
            profileRepository.save(profile);
        }
    }

    @Transactional(readOnly = true)
    public GamificationSummaryDto getSummary(UUID userId) {
        StudentProfile profile = profileRepository.findById(userId)
                .orElseThrow(() -> StudyBloomException.notFound("Student profile not found."));
        Map<UUID, Badge> badgesById = badgeRepository.findAll().stream()
                .collect(Collectors.toMap(Badge::getId, Function.identity()));

        List<EarnedBadgeDto> earned = studentBadgeRepository.findByUserIdOrderByEarnedAtDesc(userId).stream()
                .map(sb -> {
                    Badge b = badgesById.get(sb.getBadgeId());
                    if (b == null) return null;
                    return new EarnedBadgeDto(b.getCode(), b.getName(), b.getDescription(), b.getXpReward(), sb.getEarnedAt());
                })
                .filter(java.util.Objects::nonNull)
                .toList();

        int level = Math.max(1, (profile.getXp() / 150) + 1);
        return new GamificationSummaryDto(
                profile.getXp(),
                level,
                profile.getCurrentStreak(),
                profile.getStreakShields(),
                earned,
                List.copyOf(badgesById.values())
        );
    }

    @Transactional(readOnly = true)
    public List<LeaderboardEntryDto> getLeaderboard(UUID currentUserId) {
        List<StudentProfile> top = profileRepository.findAll(
                PageRequest.of(0, 15, Sort.by(Sort.Direction.DESC, "xp"))
        ).getContent();

        List<LeaderboardEntryDto> rows = new java.util.ArrayList<>(top.size());
        for (int i = 0; i < top.size(); i++) {
            StudentProfile p = top.get(i);
            rows.add(new LeaderboardEntryDto(
                    i + 1,
                    p.getDisplayName(),
                    p.getXp(),
                    p.getCurrentStreak(),
                    p.getUserId().equals(currentUserId)
            ));
        }
        return rows;
    }
}

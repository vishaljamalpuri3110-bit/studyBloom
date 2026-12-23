package com.studybloom.battles;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.ai.ContentGeneratorAi;
import com.studybloom.assessment.Question;
import com.studybloom.assessment.QuestionRepository;
import com.studybloom.common.OwnershipGuard;
import com.studybloom.common.StudyBloomException;
import com.studybloom.curriculum.Subject;
import com.studybloom.curriculum.SubjectRepository;
import com.studybloom.curriculum.Topic;
import com.studybloom.curriculum.TopicRepository;
import com.studybloom.gamification.GamificationService;
import com.studybloom.student.StudentProfile;
import com.studybloom.student.StudentProfileRepository;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class BattleService {

    public static final int TOTAL_QUESTIONS = 10;
    public static final int MARKS_PER_QUESTION = 10;
    public static final int MAX_TOTAL_SCORE = TOTAL_QUESTIONS * MARKS_PER_QUESTION;
    public static final int QUESTION_DURATION_SECONDS = 30;

    public record BattleQuestionInternal(String prompt, List<String> options, String correctAnswer) {}
    public record BattleQuestionPublic(int index, int questionNumber, int marks, String prompt, List<String> options) {}
    public record ParticipantAnswerRecord(
            int questionIdx,
            String selectedOption,
            boolean correct,
            boolean timedOut,
            int marksAwarded
    ) {}
    public record QuestionResultDto(
            int questionNumber,
            String prompt,
            String correctAnswer,
            String yourAnswer,
            boolean correct,
            boolean timedOut,
            int marksAwarded,
            int marksPossible
    ) {}
    public record ParticipantDto(
            UUID userId,
            String displayName,
            int score,
            int answeredCount,
            boolean ready
    ) {}
    public record RoomStateDto(
            UUID roomId,
            String roomCode,
            String title,
            String status,
            UUID hostUserId,
            int currentQuestionIdx,
            int totalQuestions,
            int marksPerQuestion,
            int maxTotalScore,
            int remainingSeconds,
            boolean viewerAnsweredCurrent,
            String viewerSelectedOption,
            BattleQuestionPublic activeQuestion,
            List<ParticipantDto> leaderboard,
            List<String> winnerNames,
            List<QuestionResultDto> questionResults
    ) {}

    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final BattleRoomRepository roomRepository;
    private final BattleParticipantRepository participantRepository;
    private final SubjectRepository subjectRepository;
    private final TopicRepository topicRepository;
    private final QuestionRepository questionRepository;
    private final StudentProfileRepository profileRepository;
    private final ContentGeneratorAi contentGeneratorAi;
    private final GamificationService gamificationService;
    private final OwnershipGuard ownershipGuard;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;

    public BattleService(
            BattleRoomRepository roomRepository,
            BattleParticipantRepository participantRepository,
            SubjectRepository subjectRepository,
            TopicRepository topicRepository,
            QuestionRepository questionRepository,
            StudentProfileRepository profileRepository,
            ContentGeneratorAi contentGeneratorAi,
            GamificationService gamificationService,
            OwnershipGuard ownershipGuard,
            SimpMessagingTemplate messagingTemplate,
            ObjectMapper objectMapper
    ) {
        this.roomRepository = roomRepository;
        this.participantRepository = participantRepository;
        this.subjectRepository = subjectRepository;
        this.topicRepository = topicRepository;
        this.questionRepository = questionRepository;
        this.profileRepository = profileRepository;
        this.contentGeneratorAi = contentGeneratorAi;
        this.gamificationService = gamificationService;
        this.ownershipGuard = ownershipGuard;
        this.messagingTemplate = messagingTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public RoomStateDto createRoom(UUID userId, UUID subjectId, String title) {
        Subject subject = subjectRepository.findById(subjectId)
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));
        ownershipGuard.verifyOwner(subject.getUserId(), userId, "subject");

        List<BattleQuestionInternal> qs = buildTenQuestions(userId, subject);

        String code = generateCode();
        String roomTitle = (title != null && !title.isBlank()) ? title.trim() : subject.getName() + " Battle";
        BattleRoom room = roomRepository.save(new BattleRoom(userId, subjectId, code, roomTitle, writeJson(qs)));

        String displayName = profileRepository.findById(userId).map(StudentProfile::getDisplayName).orElse("Host");
        BattleParticipant host = new BattleParticipant(room.getId(), userId, displayName);
        host.setReady(true);
        participantRepository.save(host);

        RoomStateDto state = buildStateForViewer(room, userId);
        broadcast(room.getRoomCode(), buildBroadcastState(room));
        return state;
    }

    private List<BattleQuestionInternal> buildTenQuestions(UUID userId, Subject subject) {
        List<BattleQuestionInternal> result = new ArrayList<>(TOTAL_QUESTIONS);
        Set<String> seenPrompts = new LinkedHashSet<>();

        List<Question> bank = questionRepository.findByUserIdAndSubjectIdOrderByCreatedAtAsc(userId, subject.getId());
        for (Question q : bank) {
            List<String> opts = readOptions(q.getOptionsJson());
            if (opts.size() >= 2 && seenPrompts.add(q.getPrompt().trim().toLowerCase())) {
                result.add(new BattleQuestionInternal(q.getPrompt().trim(), opts, q.getCorrectAnswer()));
                if (result.size() == TOTAL_QUESTIONS) return result;
            }
        }

        List<Topic> topics = topicRepository.findBySubjectIdOrderByOrderIndexAsc(subject.getId());
        List<String> topicTitles = new ArrayList<>();
        topics.forEach(t -> topicTitles.add(t.getTitle()));
        if (topicTitles.isEmpty()) {
            topicTitles.add(subject.getName());
        }

        int cursor = 0;
        int attempts = 0;
        while (result.size() < TOTAL_QUESTIONS && attempts < 4) {
            attempts++;
            String focusTitle = topicTitles.get(cursor % topicTitles.size());
            cursor++;
            List<ContentGeneratorAi.GeneratedQuestion> gen = contentGeneratorAi.generateQuestions(
                    userId, focusTitle, (attempts % 3) + 1, ""
            );
            for (ContentGeneratorAi.GeneratedQuestion gq : gen) {
                if (seenPrompts.add(gq.prompt().trim().toLowerCase())) {
                    result.add(new BattleQuestionInternal(gq.prompt(), gq.options(), gq.correctAnswer()));
                    if (result.size() == TOTAL_QUESTIONS) return result;
                }
            }
        }

        // Top up deterministically to exact 10 questions using topic-grounded prompts if AI is unconfigured
        int fallbackIdx = 1;
        while (result.size() < TOTAL_QUESTIONS) {
            String tTitle = topicTitles.get((fallbackIdx - 1) % topicTitles.size());
            String prompt = "[" + fallbackIdx + "/" + TOTAL_QUESTIONS + "] When revising \"" + tTitle
                    + "\", which check confirms conceptual understanding?";
            String correct = "Explaining the core mechanism, constraints, and solving an unseen example without notes";
            result.add(new BattleQuestionInternal(
                    prompt,
                    List.of(
                            correct,
                            "Scanning the heading once without recalling steps",
                            "Memorizing page numbers only",
                            "Skipping prerequisite concepts"
                    ),
                    correct
            ));
            fallbackIdx++;
        }
        return result;
    }

    @Transactional
    public RoomStateDto joinRoom(UUID userId, String roomCode) {
        BattleRoom room = findRoomByCode(roomCode);
        if (participantRepository.findByRoomIdAndUserId(room.getId(), userId).isEmpty()) {
            if ("COMPLETED".equals(room.getStatus())) {
                throw StudyBloomException.badRequest("BATTLE_COMPLETED", "This battle room has already finished.");
            }
            if (room.getCreatedAt() != null
                    && Duration.between(room.getCreatedAt(), Instant.now()).toHours() >= 6
                    && "WAITING".equals(room.getStatus())) {
                throw StudyBloomException.badRequest("BATTLE_EXPIRED", "This battle room expired after 6 hours. Create a new room to play.");
            }
            String displayName = profileRepository.findById(userId).map(StudentProfile::getDisplayName).orElse("Student");
            participantRepository.save(new BattleParticipant(room.getId(), userId, displayName));
        }
        broadcast(room.getRoomCode(), buildBroadcastState(room));
        return buildStateForViewer(room, userId);
    }

    @Transactional
    public RoomStateDto setReady(UUID userId, String roomCode, boolean ready) {
        BattleRoom room = findRoomByCode(roomCode);
        BattleParticipant p = participantRepository.findByRoomIdAndUserId(room.getId(), userId)
                .orElseThrow(() -> StudyBloomException.forbidden("Join the room first."));
        p.setReady(ready);
        participantRepository.save(p);
        broadcast(room.getRoomCode(), buildBroadcastState(room));
        return buildStateForViewer(room, userId);
    }

    @Transactional
    public RoomStateDto startOrAdvance(UUID userId, String roomCode) {
        BattleRoom room = findRoomByCode(roomCode);
        BattleParticipant caller = participantRepository.findByRoomIdAndUserId(room.getId(), userId)
                .orElseThrow(() -> StudyBloomException.forbidden("Join the battle room first."));

        boolean isHost = room.getHostUserId().equals(userId);
        boolean timerExpired = isQuestionTimedOut(room);
        if (!isHost && !("ACTIVE".equals(room.getStatus()) && timerExpired)) {
            throw StudyBloomException.forbidden("Only the room host can advance before the question countdown finishes.");
        }

        List<BattleQuestionInternal> qs = readQuestions(room.getQuestionsJson());
        if ("WAITING".equals(room.getStatus())) {
            room.setStatus("ACTIVE");
            room.setCurrentQuestionIdx(0);
            room.setQuestionStartedAt(Instant.now());
        } else if ("ACTIVE".equals(room.getStatus())) {
            // Record unanswered timeout entries cleanly for any participant who did not answer currentQuestionIdx
            recordUnansweredTimeouts(room);
            int nextIdx = room.getCurrentQuestionIdx() + 1;
            if (nextIdx >= qs.size()) {
                room.setStatus("COMPLETED");
                awardCompletionToParticipants(room.getId());
            } else {
                room.setCurrentQuestionIdx(nextIdx);
                room.setQuestionStartedAt(Instant.now());
            }
        }
        roomRepository.save(room);
        broadcast(room.getRoomCode(), buildBroadcastState(room));
        return buildStateForViewer(room, caller.getUserId());
    }

    @Transactional
    public RoomStateDto submitAnswer(UUID userId, String roomCode, int questionIdx, String selectedOption) {
        BattleRoom room = findRoomByCode(roomCode);
        if (!"ACTIVE".equals(room.getStatus()) || questionIdx != room.getCurrentQuestionIdx()) {
            throw StudyBloomException.badRequest("BATTLE_NOT_ACTIVE", "This question is not currently active.");
        }
        BattleParticipant p = participantRepository.findByRoomIdAndUserId(room.getId(), userId)
                .orElseThrow(() -> StudyBloomException.forbidden("Join the room before answering."));

        List<ParticipantAnswerRecord> answers = readAnswers(p.getAnswersJson());
        boolean alreadyAnswered = p.getLastAnsweredIdx() >= questionIdx
                || answers.stream().anyMatch(a -> a.questionIdx() == questionIdx);
        if (alreadyAnswered) {
            return buildStateForViewer(room, userId);
        }

        List<BattleQuestionInternal> qs = readQuestions(room.getQuestionsJson());
        if (questionIdx < 0 || questionIdx >= qs.size()) {
            throw StudyBloomException.badRequest("INVALID_QUESTION_INDEX", "Question index out of bounds.");
        }
        BattleQuestionInternal q = qs.get(questionIdx);

        boolean timedOut = isQuestionTimedOut(room);
        String chosen = timedOut || selectedOption == null ? "" : selectedOption.trim();
        boolean correct = !timedOut && q.correctAnswer().trim().equalsIgnoreCase(chosen);
        int marks = correct ? MARKS_PER_QUESTION : 0;

        List<ParticipantAnswerRecord> updated = new ArrayList<>(answers);
        updated.add(new ParticipantAnswerRecord(questionIdx, chosen, correct, timedOut, marks));

        p.setLastAnsweredIdx(questionIdx);
        p.setScore(recalculateTotalMarks(updated));
        p.setAnswersJson(writeJson(updated));
        participantRepository.save(p);

        broadcast(room.getRoomCode(), buildBroadcastState(room));
        return buildStateForViewer(room, userId);
    }

    @Transactional
    public RoomStateDto getState(UUID userId, String roomCode) {
        BattleRoom room = findRoomByCode(roomCode);
        if (participantRepository.findByRoomIdAndUserId(room.getId(), userId).isEmpty()) {
            throw StudyBloomException.forbidden("Join this battle room to view its state.");
        }
        return buildStateForViewer(room, userId);
    }

    private void recordUnansweredTimeouts(BattleRoom room) {
        int qIdx = room.getCurrentQuestionIdx();
        List<BattleParticipant> all = participantRepository.findByRoomIdOrderByScoreDescJoinedAtAsc(room.getId());
        for (BattleParticipant p : all) {
            List<ParticipantAnswerRecord> answers = new ArrayList<>(readAnswers(p.getAnswersJson()));
            boolean exists = answers.stream().anyMatch(a -> a.questionIdx() == qIdx);
            if (!exists) {
                answers.add(new ParticipantAnswerRecord(qIdx, "", false, true, 0));
                p.setLastAnsweredIdx(Math.max(p.getLastAnsweredIdx(), qIdx));
                p.setScore(recalculateTotalMarks(answers));
                p.setAnswersJson(writeJson(answers));
                participantRepository.save(p);
            }
        }
    }

    private int recalculateTotalMarks(List<ParticipantAnswerRecord> records) {
        return records.stream().mapToInt(ParticipantAnswerRecord::marksAwarded).sum();
    }

    private boolean isQuestionTimedOut(BattleRoom room) {
        if (room.getQuestionStartedAt() == null) return false;
        long elapsed = Duration.between(room.getQuestionStartedAt(), Instant.now()).toSeconds();
        return elapsed >= QUESTION_DURATION_SECONDS;
    }

    private void awardCompletionToParticipants(UUID roomId) {
        for (BattleParticipant p : participantRepository.findByRoomIdOrderByScoreDescJoinedAtAsc(roomId)) {
            gamificationService.recordStudyActivity(p.getUserId(), 20);
            gamificationService.awardBadgeIfMissing(p.getUserId(), "PEER_CHALLENGER");
        }
    }

    private RoomStateDto buildBroadcastState(BattleRoom room) {
        return buildStateForViewer(room, null);
    }

    private RoomStateDto buildStateForViewer(BattleRoom room, UUID viewerUserId) {
        List<BattleQuestionInternal> qs = readQuestions(room.getQuestionsJson());
        int totalQ = qs.size();
        BattleQuestionPublic activeQ = null;
        int remaining = 0;

        if ("ACTIVE".equals(room.getStatus()) && room.getCurrentQuestionIdx() < totalQ) {
            BattleQuestionInternal q = qs.get(room.getCurrentQuestionIdx());
            activeQ = new BattleQuestionPublic(
                    room.getCurrentQuestionIdx(),
                    room.getCurrentQuestionIdx() + 1,
                    MARKS_PER_QUESTION,
                    q.prompt(),
                    q.options()
            );
            if (room.getQuestionStartedAt() != null) {
                long elapsed = Math.max(0, Duration.between(room.getQuestionStartedAt(), Instant.now()).toSeconds());
                remaining = (int) Math.max(0, QUESTION_DURATION_SECONDS - elapsed);
            }
        }

        List<BattleParticipant> participants = participantRepository.findByRoomIdOrderByScoreDescJoinedAtAsc(room.getId());
        List<ParticipantDto> board = participants.stream()
                .map(p -> new ParticipantDto(
                        p.getUserId(),
                        p.getDisplayName(),
                        p.getScore(),
                        readAnswers(p.getAnswersJson()).size(),
                        p.isReady()
                ))
                .toList();

        boolean viewerAnswered = false;
        String viewerSelected = null;
        List<QuestionResultDto> results = List.of();
        if (viewerUserId != null) {
            BattleParticipant viewer = participants.stream()
                    .filter(p -> p.getUserId().equals(viewerUserId))
                    .findFirst()
                    .orElse(null);
            if (viewer != null) {
                List<ParticipantAnswerRecord> vAnswers = readAnswers(viewer.getAnswersJson());
                var currentAns = vAnswers.stream()
                        .filter(a -> a.questionIdx() == room.getCurrentQuestionIdx())
                        .findFirst();
                if (currentAns.isPresent()) {
                    viewerAnswered = true;
                    viewerSelected = currentAns.get().selectedOption();
                }
                if ("COMPLETED".equals(room.getStatus())) {
                    List<QuestionResultDto> breakdown = new ArrayList<>(totalQ);
                    for (int i = 0; i < totalQ; i++) {
                        BattleQuestionInternal q = qs.get(i);
                        int idx = i;
                        ParticipantAnswerRecord rec = vAnswers.stream()
                                .filter(a -> a.questionIdx() == idx)
                                .findFirst()
                                .orElse(new ParticipantAnswerRecord(idx, "", false, true, 0));
                        breakdown.add(new QuestionResultDto(
                                i + 1,
                                q.prompt(),
                                q.correctAnswer(),
                                rec.selectedOption(),
                                rec.correct(),
                                rec.timedOut(),
                                rec.marksAwarded(),
                                MARKS_PER_QUESTION
                        ));
                    }
                    results = breakdown;
                }
            }
        }

        List<String> winners = List.of();
        if ("COMPLETED".equals(room.getStatus()) && !board.isEmpty()) {
            int topScore = board.get(0).score();
            winners = board.stream()
                    .filter(p -> p.score() == topScore)
                    .map(ParticipantDto::displayName)
                    .toList();
        }

        return new RoomStateDto(
                room.getId(),
                room.getRoomCode(),
                room.getTitle(),
                room.getStatus(),
                room.getHostUserId(),
                room.getCurrentQuestionIdx(),
                totalQ,
                MARKS_PER_QUESTION,
                totalQ * MARKS_PER_QUESTION,
                remaining,
                viewerAnswered,
                viewerSelected,
                activeQ,
                board,
                winners,
                results
        );
    }

    private void broadcast(String roomCode, RoomStateDto state) {
        messagingTemplate.convertAndSend("/topic/battle/" + roomCode.toUpperCase(), state);
    }

    private BattleRoom findRoomByCode(String code) {
        return roomRepository.findByRoomCodeIgnoreCase(code.trim())
                .orElseThrow(() -> StudyBloomException.notFound("Battle room not found."));
    }

    private String generateCode() {
        StringBuilder sb = new StringBuilder(6);
        for (int i = 0; i < 6; i++) {
            sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private List<BattleQuestionInternal> readQuestions(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<ParticipantAnswerRecord> readAnswers(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<String> readOptions(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }
}

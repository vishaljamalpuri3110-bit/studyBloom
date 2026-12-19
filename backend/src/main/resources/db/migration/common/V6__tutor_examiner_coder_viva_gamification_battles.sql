CREATE TABLE ai_conversations (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    subject_id UUID NOT NULL REFERENCES subjects(id) ON DELETE CASCADE,
    topic_id UUID REFERENCES topics(id) ON DELETE SET NULL,
    mode VARCHAR(24) NOT NULL DEFAULT 'EXPLAIN',
    title VARCHAR(200) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_ai_conversations_user ON ai_conversations(user_id, updated_at DESC);

CREATE TABLE ai_messages (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL REFERENCES ai_conversations(id) ON DELETE CASCADE,
    sender VARCHAR(16) NOT NULL,
    content TEXT NOT NULL,
    citations_json TEXT NOT NULL DEFAULT '[]',
    mermaid_syntax TEXT,
    ai_source VARCHAR(32) NOT NULL DEFAULT 'GEMINI',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_ai_messages_conv ON ai_messages(conversation_id, created_at ASC);

CREATE TABLE answer_evaluations (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    subject_id UUID NOT NULL REFERENCES subjects(id) ON DELETE CASCADE,
    topic_id UUID REFERENCES topics(id) ON DELETE SET NULL,
    question_text TEXT NOT NULL,
    student_answer TEXT NOT NULL,
    rubric_text TEXT,
    score_out_of_10 INTEGER NOT NULL,
    feedback_json TEXT NOT NULL,
    ai_source VARCHAR(32) NOT NULL DEFAULT 'GEMINI',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_answer_evaluations_user ON answer_evaluations(user_id, created_at DESC);

CREATE TABLE coding_challenges (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    subject_id UUID NOT NULL REFERENCES subjects(id) ON DELETE CASCADE,
    topic_id UUID REFERENCES topics(id) ON DELETE SET NULL,
    title VARCHAR(200) NOT NULL,
    prompt TEXT NOT NULL,
    language_default VARCHAR(32) NOT NULL DEFAULT 'java',
    starter_code_json TEXT NOT NULL,
    test_cases_json TEXT NOT NULL,
    difficulty INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_coding_challenges_user ON coding_challenges(user_id, created_at DESC);

CREATE TABLE coding_submissions (
    id UUID PRIMARY KEY,
    challenge_id UUID NOT NULL REFERENCES coding_challenges(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    language VARCHAR(32) NOT NULL,
    source_code TEXT NOT NULL,
    status VARCHAR(32) NOT NULL,
    passed_count INTEGER NOT NULL DEFAULT 0,
    total_count INTEGER NOT NULL DEFAULT 0,
    stdout TEXT,
    stderr TEXT,
    cpu_time_sec VARCHAR(32),
    memory_kb VARCHAR(32),
    results_json TEXT NOT NULL DEFAULT '[]',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_coding_submissions_user ON coding_submissions(user_id, created_at DESC);

CREATE TABLE viva_sessions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    subject_id UUID NOT NULL REFERENCES subjects(id) ON DELETE CASCADE,
    topic_id UUID NOT NULL REFERENCES topics(id) ON DELETE CASCADE,
    status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    current_round INTEGER NOT NULL DEFAULT 1,
    max_rounds INTEGER NOT NULL DEFAULT 3,
    average_score DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    transcript_json TEXT NOT NULL DEFAULT '[]',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_viva_sessions_user ON viva_sessions(user_id, created_at DESC);

CREATE TABLE study_notes (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    subject_id UUID NOT NULL REFERENCES subjects(id) ON DELETE CASCADE,
    topic_id UUID REFERENCES topics(id) ON DELETE SET NULL,
    source_type VARCHAR(24) NOT NULL,
    source_reference VARCHAR(500) NOT NULL,
    title VARCHAR(200) NOT NULL,
    summary TEXT NOT NULL,
    structured_markdown TEXT NOT NULL,
    ai_source VARCHAR(32) NOT NULL DEFAULT 'GEMINI',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_study_notes_user ON study_notes(user_id, created_at DESC);

CREATE TABLE badges (
    id UUID PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(300) NOT NULL,
    xp_reward INTEGER NOT NULL DEFAULT 25
);

CREATE TABLE student_badges (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    badge_id UUID NOT NULL REFERENCES badges(id) ON DELETE CASCADE,
    earned_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (user_id, badge_id)
);

CREATE INDEX idx_student_badges_user ON student_badges(user_id, earned_at DESC);

CREATE TABLE battle_rooms (
    id UUID PRIMARY KEY,
    host_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    subject_id UUID REFERENCES subjects(id) ON DELETE SET NULL,
    room_code VARCHAR(16) NOT NULL UNIQUE,
    title VARCHAR(160) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'WAITING',
    questions_json TEXT NOT NULL DEFAULT '[]',
    current_question_idx INTEGER NOT NULL DEFAULT 0,
    question_started_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE battle_participants (
    id UUID PRIMARY KEY,
    room_id UUID NOT NULL REFERENCES battle_rooms(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    display_name VARCHAR(120) NOT NULL,
    score INTEGER NOT NULL DEFAULT 0,
    ready BOOLEAN NOT NULL DEFAULT FALSE,
    last_answered_idx INTEGER NOT NULL DEFAULT -1,
    joined_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (room_id, user_id)
);

INSERT INTO badges (id, code, name, description, xp_reward) VALUES
('10000000-0000-0000-0000-000000000001', 'FIRST_SUBJECT', 'Garden Planter', 'Created your first subject in StudyBloom', 25),
('10000000-0000-0000-0000-000000000002', 'SYLLABUS_ARCHITECT', 'Syllabus Architect', 'Approved your first structured syllabus', 40),
('10000000-0000-0000-0000-000000000003', 'FIRST_LESSON', 'Deep Reader', 'Completed your first topic lesson', 20),
('10000000-0000-0000-0000-000000000004', 'QUIZ_STREAK', 'Sharp Streak', 'Answered 3 consecutive quiz questions correctly', 35),
('10000000-0000-0000-0000-000000000005', 'FIRST_CODE_PASS', 'Code Crafter', 'Passed all test cases on a Coder Arena challenge', 50),
('10000000-0000-0000-0000-000000000006', 'EXAM_READY_TOPIC', 'Exam Ready', 'Reached 80%+ deterministic mastery on a topic', 60),
('10000000-0000-0000-0000-000000000007', 'PEER_CHALLENGER', 'Arena Competitor', 'Completed a real-time Peer Battle round', 40);

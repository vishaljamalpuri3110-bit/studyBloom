import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';

export interface TopicRef {
  id: string;
  title: string;
}

export interface LessonResponse {
  topicId: string;
  subjectId: string;
  subjectName: string;
  topicTitle: string;
  unitName: string;
  estimatedMinutes: number;
  learningObjectives: string;
  conceptExplanation: string;
  steps: string[];
  examples: string[];
  mermaidSyntax: string | null;
  resources: string[];
  personalNotes: string | null;
  aiSource: string;
  completed: boolean;
  masteryScore: number;
  statusBand: string;
  prerequisites: TopicRef[];
  relatedTopics: TopicRef[];
}

export interface FlashcardItem {
  id: string;
  subjectId: string;
  topicId: string | null;
  topicTitle: string | null;
  frontText: string;
  backText: string;
  sourceType: string;
  sourceLabel: string | null;
  difficulty: number;
  repetition: number;
  intervalDays: number;
  easeFactor: number;
  nextReviewAt: string;
  lastRating: string | null;
  reviewedAt?: string | null;
}

export type FlashcardDeckState =
  | 'NO_SYLLABUS'
  | 'DRAFT_PENDING_APPROVAL'
  | 'APPROVED_NO_CARDS'
  | 'CARDS_UP_TO_DATE'
  | 'CARDS_DUE';

export interface FlashcardStatusResponse {
  subjectId: string;
  subjectName: string;
  state: FlashcardDeckState;
  draftSyllabusId: string | null;
  draftAiSource: string | null;
  approvedTopicCount: number;
  uncoveredTopicCount: number;
  totalCardCount: number;
  dueCardCount: number;
  reviewedCardCount: number;
  uploadedDocumentCount: number;
  notesDocumentCount: number;
  aiConfigured: boolean;
  nextUpcomingReviewAt: string | null;
}

export interface FlashcardGenerationResponse {
  created: FlashcardItem[];
  topicsProcessed: number;
  uncoveredTopicsRemaining: number;
  skippedExistingTopics: number;
  aiSource: string;
  warningMessage: string | null;
}

export interface BatchGenerationResult {
  topicsProcessed: number;
  lessonsGenerated: number;
  flashcardsCreated: number;
}

export interface QuestionPublic {
  id: string;
  topicId: string;
  type: string;
  difficulty: number;
  prompt: string;
  options: string[];
}

export interface QuizStartResponse {
  attemptId: string;
  subjectId: string;
  topicId: string | null;
  mode: string;
  currentDifficulty: number;
  questions: QuestionPublic[];
}

export interface QuizSubmitResponse {
  attemptId: string;
  score: number;
  total: number;
  nextDifficulty: number;
  recommendPrerequisiteReview: boolean;
  weakPrerequisiteTitles: string[];
  updatedMasteryScore: number;
  statusBand: string;
  visibilityWarnings: number;
  outcomes: Array<{
    questionId: string;
    prompt: string;
    selectedOption: string;
    correctAnswer: string;
    correct: boolean;
    explanation: string;
  }>;
}

export interface KnowledgeGraphData {
  subjectId: string;
  subjectName: string;
  nodes: Array<{
    topicId: string;
    title: string;
    unitName: string;
    description: string;
    estimatedMinutes: number;
    masteryScore: number;
    statusBand: string;
    locked: boolean;
    lockReason: string | null;
    prerequisiteTopicIds: string[];
    prerequisiteTitles: string[];
  }>;
  edges: Array<{ fromTopicId: string; toTopicId: string }>;
  recommendedNext: Array<{ topicId: string; title: string; masteryScore: number }>;
}

@Injectable({ providedIn: 'root' })
export class LearningApiService {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthStore);

  getLesson(topicId: string): Promise<LessonResponse> {
    return firstValueFrom(this.http.get<LessonResponse>(`/api/learning/topics/${topicId}`));
  }

  async regenerateLesson(topicId: string): Promise<LessonResponse> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(this.http.post<LessonResponse>(`/api/learning/topics/${topicId}/generate`, {}));
  }

  async generateSubjectMaterials(subjectId: string): Promise<BatchGenerationResult> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(
      this.http.post<BatchGenerationResult>(`/api/learning/subjects/${subjectId}/generate-materials`, {})
    );
  }

  async saveNotes(topicId: string, personalNotes: string): Promise<LessonResponse> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(
      this.http.put<LessonResponse>(`/api/learning/topics/${topicId}/notes`, { personalNotes })
    );
  }

  async markLessonComplete(topicId: string): Promise<LessonResponse> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(this.http.post<LessonResponse>(`/api/learning/topics/${topicId}/complete`, {}));
  }

  listFlashcards(subjectId?: string, topicId?: string): Promise<FlashcardItem[]> {
    const params = new URLSearchParams();
    if (subjectId) params.set('subjectId', subjectId);
    if (topicId) params.set('topicId', topicId);
    const qs = params.toString();
    return firstValueFrom(this.http.get<FlashcardItem[]>(`/api/flashcards${qs ? '?' + qs : ''}`));
  }

  getFlashcardStatus(subjectId: string): Promise<FlashcardStatusResponse> {
    return firstValueFrom(
      this.http.get<FlashcardStatusResponse>(`/api/flashcards/status?subjectId=${encodeURIComponent(subjectId)}`)
    );
  }

  dueFlashcards(subjectId?: string): Promise<FlashcardItem[]> {
    const url = subjectId ? `/api/flashcards/due?subjectId=${encodeURIComponent(subjectId)}` : '/api/flashcards/due';
    return firstValueFrom(this.http.get<FlashcardItem[]>(url));
  }

  async createFlashcard(payload: {
    subjectId: string;
    topicId?: string | null;
    frontText: string;
    backText: string;
    difficulty?: number;
  }): Promise<FlashcardItem> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(this.http.post<FlashcardItem>('/api/flashcards', payload));
  }

  async generateFlashcards(topicId: string): Promise<FlashcardItem[]> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(this.http.post<FlashcardItem[]>(`/api/flashcards/generate/${topicId}`, {}));
  }

  async generateFlashcardsWithMeta(topicId: string): Promise<FlashcardGenerationResponse> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(
      this.http.post<FlashcardGenerationResponse>(`/api/flashcards/generate/${topicId}/meta`, {})
    );
  }

  async generateFlashcardsForSubject(subjectId: string): Promise<FlashcardItem[]> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(
      this.http.post<FlashcardItem[]>(`/api/flashcards/generate-subject/${subjectId}`, {})
    );
  }

  async generateFlashcardsBatch(subjectId: string): Promise<FlashcardGenerationResponse> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(
      this.http.post<FlashcardGenerationResponse>(`/api/flashcards/generate-subject/${subjectId}/batch`, {})
    );
  }

  async reviewFlashcard(flashcardId: string, rating: 'AGAIN' | 'HARD' | 'GOOD' | 'EASY'): Promise<FlashcardItem> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(this.http.post<FlashcardItem>(`/api/flashcards/${flashcardId}/review`, { rating }));
  }

  async updateFlashcard(
    flashcardId: string,
    payload: { frontText: string; backText: string; difficulty?: number }
  ): Promise<FlashcardItem> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(this.http.put<FlashcardItem>(`/api/flashcards/${flashcardId}`, payload));
  }

  async deleteFlashcard(flashcardId: string): Promise<void> {
    await this.auth.ensureCsrfCookie();
    await firstValueFrom(this.http.delete(`/api/flashcards/${flashcardId}`));
  }

  async startTopicQuiz(topicId: string, difficulty = 0): Promise<QuizStartResponse> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(
      this.http.post<QuizStartResponse>(`/api/practice/topics/${topicId}/start?difficulty=${difficulty}`, {})
    );
  }

  async startExamSim(subjectId: string): Promise<QuizStartResponse> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(this.http.post<QuizStartResponse>(`/api/practice/exam-sim/${subjectId}/start`, {}));
  }

  async autosaveQuiz(
    attemptId: string,
    answers: Array<{ questionId: string; selectedOption: string }>,
    visibilityWarnings: number
  ): Promise<void> {
    await this.auth.ensureCsrfCookie();
    await firstValueFrom(
      this.http.post(`/api/practice/attempts/${attemptId}/autosave`, { answers, visibilityWarnings })
    );
  }

  async submitQuiz(
    attemptId: string,
    answers: Array<{ questionId: string; selectedOption: string }>,
    visibilityWarnings: number
  ): Promise<QuizSubmitResponse> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(
      this.http.post<QuizSubmitResponse>(`/api/practice/attempts/${attemptId}/submit`, {
        answers,
        visibilityWarnings,
      })
    );
  }

  getKnowledgeGraph(subjectId: string): Promise<KnowledgeGraphData> {
    return firstValueFrom(this.http.get<KnowledgeGraphData>(`/api/knowledge-graph/subjects/${subjectId}`));
  }
}

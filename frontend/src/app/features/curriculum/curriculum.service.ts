import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';

export interface SubjectSummary {
  id: string;
  name: string;
  code: string | null;
  colorToken: string;
  targetExamDate: string | null;
  unitCount: number;
  topicCount: number;
  createdAt: string;
}

export interface TopicItem {
  id: string;
  unitId: string;
  title: string;
  moduleName: string | null;
  description: string | null;
  learningObjectives: string | null;
  estimatedMinutes: number;
  curriculumWeight: number;
  difficultyLevel: number;
  prerequisiteTopicIds: string[];
}

export interface UnitWithTopics {
  id: string;
  title: string;
  description: string | null;
  orderIndex: number;
  topics: TopicItem[];
}

export interface SubjectDetail {
  id: string;
  name: string;
  code: string | null;
  colorToken: string;
  targetExamDate: string | null;
  units: UnitWithTopics[];
}

export interface UploadedDocumentSummary {
  id: string;
  subjectId: string;
  filename: string;
  docType: 'SYLLABUS' | 'NOTES' | 'PYQ';
  fileSizeBytes: number;
  pageCount: number;
  status: string;
  createdAt: string;
}

export interface EditableTopicDraft {
  title: string;
  moduleName: string;
  description: string;
  learningObjectives: string[];
  prerequisiteTitles: string[];
  estimatedMinutes: number;
  difficultyLevel: number;
}

export interface EditableUnitDraft {
  title: string;
  description: string;
  topics: EditableTopicDraft[];
}

export interface SyllabusDraftResponse {
  id: string;
  subjectId: string;
  documentId: string | null;
  status: 'DRAFT' | 'APPROVED';
  aiSource: string;
  units: EditableUnitDraft[];
  updatedAt: string;
}

@Injectable({ providedIn: 'root' })
export class CurriculumService {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthStore);

  listSubjects(): Promise<SubjectSummary[]> {
    return firstValueFrom(this.http.get<SubjectSummary[]>('/api/subjects'));
  }

  getSubject(subjectId: string): Promise<SubjectDetail> {
    return firstValueFrom(this.http.get<SubjectDetail>(`/api/subjects/${subjectId}`));
  }

  async createSubject(payload: {
    name: string;
    code?: string | null;
    colorToken?: string;
    targetExamDate?: string | null;
  }): Promise<SubjectSummary> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(this.http.post<SubjectSummary>('/api/subjects', payload));
  }

  async deleteSubject(subjectId: string): Promise<void> {
    await this.auth.ensureCsrfCookie();
    await firstValueFrom(this.http.delete(`/api/subjects/${subjectId}`));
  }

  listDocuments(subjectId?: string): Promise<UploadedDocumentSummary[]> {
    const url = subjectId ? `/api/documents?subjectId=${encodeURIComponent(subjectId)}` : '/api/documents';
    return firstValueFrom(this.http.get<UploadedDocumentSummary[]>(url));
  }

  async uploadPdf(
    subjectId: string,
    docType: 'SYLLABUS' | 'NOTES' | 'PYQ',
    file: File
  ): Promise<UploadedDocumentSummary> {
    await this.auth.ensureCsrfCookie();
    const form = new FormData();
    form.append('subjectId', subjectId);
    form.append('docType', docType);
    form.append('file', file);
    return firstValueFrom(this.http.post<UploadedDocumentSummary>('/api/documents/upload', form));
  }

  async deleteDocument(documentId: string): Promise<void> {
    await this.auth.ensureCsrfCookie();
    await firstValueFrom(this.http.delete(`/api/documents/${documentId}`));
  }

  listSyllabi(subjectId: string): Promise<SyllabusDraftResponse[]> {
    return firstValueFrom(
      this.http.get<SyllabusDraftResponse[]>(`/api/syllabi?subjectId=${encodeURIComponent(subjectId)}`)
    );
  }

  async decomposeSyllabus(subjectId: string, documentId: string): Promise<SyllabusDraftResponse> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(
      this.http.post<SyllabusDraftResponse>('/api/syllabi/decompose', { subjectId, documentId })
    );
  }

  async updateDraft(syllabusId: string, units: EditableUnitDraft[]): Promise<SyllabusDraftResponse> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(
      this.http.put<SyllabusDraftResponse>(`/api/syllabi/${syllabusId}`, { units })
    );
  }

  async approveSyllabus(syllabusId: string): Promise<SubjectDetail> {
    await this.auth.ensureCsrfCookie();
    return firstValueFrom(this.http.post<SubjectDetail>(`/api/syllabi/${syllabusId}/approve`, {}));
  }
}

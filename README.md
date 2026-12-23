# StudyBloom – AI-Powered Personalized Learning and Exam Preparation Platform

StudyBloom is an AI-powered personalized learning and exam preparation platform designed to help students organize their syllabus, understand difficult concepts, practice effectively, and prepare for examinations through an integrated learning environment.

Instead of manually organizing study materials, searching for explanations, and creating revision schedules, StudyBloom allows students to upload their syllabus and previous year question papers (PYQs) and use AI-powered tools to support their preparation.

The platform combines Generative AI, document processing, adaptive learning, spaced repetition, and knowledge tracking to create a structured and personalized study experience.

StudyBloom follows a student-centered learning workflow that transforms an uploaded syllabus into manageable topics, learning resources, practice activities, and personalized exam preparation plans.

## Key Features

### 1. User Authentication and Security

- User registration and login.
- Google OAuth authentication.
- Secure session management.
- Password hashing using BCrypt.
- Protected backend API endpoints.
- Student-specific data access and ownership validation.
- Profile and account management.

### 2. Syllabus Management and Decomposition

StudyBloom allows students to upload their academic syllabus and convert it into a structured learning roadmap.

The system:

- Accepts syllabus documents in PDF format.
- Extracts document text using Apache PDFBox.
- Uses Google Gemini API to identify subjects, units, topics, and subtopics.
- Organizes topics into a structured syllabus hierarchy.
- Identifies topic relationships and prerequisite concepts.
- Allows students to review and approve the generated syllabus structure.
- Uses approved topics as the foundation for other learning features.

This process helps students break large syllabuses into smaller and more manageable learning objectives.

### 3. AI-Powered Study Assistant

StudyBloom integrates the Google Gemini API to provide an AI-powered learning assistant.

Students can use the assistant to:

- Understand difficult academic concepts.
- Generate simplified explanations.
- Ask questions related to their uploaded study materials.
- Explore concepts through examples and structured explanations.
- Receive context-aware responses using relevant uploaded documents.
- Learn through diagram-supported explanations.
- Interact with an AI tutor for academic guidance.

The system uses document retrieval and contextual information to make responses more relevant to the student's learning materials.

### 4. Diagram-Based Concept Learning

StudyBloom supports visual explanations to help students understand complex topics.

The system:

- Generates structured diagrams for suitable academic concepts.
- Uses Mermaid-based diagram representations.
- Organizes concepts into visual relationships.
- Supports diagram-based explanations alongside textual descriptions.
- Helps students understand processes, hierarchies, and relationships between concepts.

This approach makes abstract topics easier to explore through visual learning.

### 5. Previous Year Question Paper (PYQ) Analyzer

StudyBloom allows students to upload previous year question papers and analyze examination patterns.

The system:

- Extracts text from uploaded question papers.
- Identifies and organizes questions.
- Associates questions with relevant subjects, units, and topics.
- Analyzes recurring topics and question patterns.
- Helps students understand frequently examined concepts.
- Provides historical question analysis to support exam preparation.

The analysis is intended to help students prioritize revision based on historical evidence rather than treating past trends as guaranteed predictions.

### 6. AI-Generated Flashcards and Spaced Repetition

StudyBloom provides an AI-powered flashcard system for active recall and revision.

- Generates flashcards from study materials.
- Organizes flashcards around syllabus topics.
- Supports question-and-answer-based revision.
- Tracks flashcard review progress.
- Uses the SM-2 spaced repetition algorithm to schedule future reviews.
- Helps students revisit difficult concepts at appropriate intervals.

The spaced repetition system encourages long-term retention by adapting revision intervals based on student performance.

### 7. Adaptive Quizzes and Practice Tests

StudyBloom provides topic-based practice activities to evaluate student understanding.

- Generates questions using AI.
- Supports topic-based quizzes.
- Adjusts question difficulty based on performance.
- Evaluates submitted answers.
- Tracks quiz scores and learning progress.
- Helps students identify weak topics.
- Supports examination-oriented practice.

The adaptive learning approach helps students focus more attention on concepts that require additional practice.

### 8. AI-Powered Answer Evaluation

StudyBloom includes an AI-based evaluation system that helps students assess their written answers.

The system:

- Evaluates submitted answers against expected concepts.
- Uses structured evaluation criteria.
- Provides marks and feedback.
- Identifies missing points and conceptual gaps.
- Suggests areas for improvement.

This feature helps students understand how effectively they communicate their knowledge in examination-style answers.

### 9. Knowledge Graph and Mastery Tracking

StudyBloom tracks learning progress at the topic level.

- Maintains topic-wise learning progress.
- Tracks student performance across quizzes and practice activities.
- Represents relationships between topics.
- Supports prerequisite-based learning.
- Identifies concepts that need additional attention.
- Provides mastery and readiness indicators.

The knowledge graph helps students understand how different concepts relate to one another and which foundational topics should be strengthened.

### 10. Personalized Study Planner

StudyBloom provides a personalized study planning system based on the student's syllabus and examination preparation progress.

- Organizes approved syllabus topics into study tasks.
- Supports examination-oriented preparation schedules.
- Helps students distribute topics across available study time.
- Tracks study progress.
- Supports revision planning.
- Helps students prioritize unfinished and difficult topics.

The planner provides a structured approach to managing academic preparation.

### 11. Exam War-Room

The Exam War-Room provides an examination-focused preparation environment.

It brings important preparation information together, including:

- Syllabus coverage.
- Topic-wise mastery.
- Examination readiness.
- Pending topics.
- Revision priorities.
- Preparation progress.

It helps students monitor their preparation and identify areas that need attention before an examination.

### 12. Viva Simulator

StudyBloom includes an AI-powered viva practice environment.

- Generates subject-related viva questions.
- Simulates an interactive question-and-answer experience.
- Evaluates student responses.
- Provides feedback on answers.
- Helps students improve conceptual understanding and verbal examination preparation.

### 13. Peer Battle

Peer Battle introduces a competitive learning experience.

- Allows students to participate in learning challenges.
- Supports quiz-based competition.
- Encourages active participation.
- Makes practice more engaging through peer-based learning.

### 14. Dashboard and Student Progress

StudyBloom provides a centralized dashboard for accessing learning activities and monitoring preparation.

Students can view:

- Subject and syllabus information.
- Learning progress.
- Topic mastery.
- Quiz performance.
- Revision activities.
- Examination preparation information.
- Access to different study modules.

The dashboard brings the platform's learning tools together in one place.

## Technology Stack

| Component | Technology |
|---|---|
| Backend | Java 21, Spring Boot 3.4 |
| Backend Architecture | Spring MVC, Spring Data JPA |
| Frontend | Angular 21 |
| Database | PostgreSQL |
| Database Hosting | Supabase |
| Authentication | Spring Security, Google OAuth |
| Password Encryption | BCrypt |
| AI Integration | Google Gemini API |
| PDF Processing | Apache PDFBox |
| Vector Search | pgvector |
| AI Document Retrieval | Retrieval-Augmented Generation (RAG) |
| Diagram Generation | Mermaid |
| Flashcard Scheduling | SM-2 Spaced Repetition Algorithm |
| Code Editor | Monaco Editor |
| API Integration | REST APIs |
| Build Tool | Maven |
| Version Control | Git and GitHub |
| Testing | JUnit, Mockito, Angular Testing |

## System Architecture

StudyBloom follows a layered full-stack architecture with a separate Angular frontend and Spring Boot backend.

```text
                   ANGULAR FRONTEND
                          |
                          | REST API
                          |
                  SPRING BOOT BACKEND
                          |
          +---------------+----------------+
          |               |                |
      Controllers      Security          DTOs
          |
       Service Layer
          |
   +------+------+---------------------------+
   |             |                           |
Document       AI Services              Learning Services
Processing        |                           |
   |           Gemini API              +-----+------+
 PDFBox            |                    |            |
   |          RAG / Retrieval        Quizzes     Flashcards
   |               |                    |            |
   +---------------+--------------------+------------+
                          |
                    Repository Layer
                          |
                    PostgreSQL DB
                          |
                       pgvector
```

The backend handles authentication, document processing, AI integration, learning workflows, and data persistence. The Angular frontend provides the student-facing interface.

## How It Works

1. **Authentication:** Students register or log in securely using the available authentication methods.

2. **Syllabus Upload:** Students upload their academic syllabus in PDF format.

3. **Text Extraction:** Apache PDFBox extracts text from the uploaded document.

4. **Syllabus Decomposition:** Google Gemini processes the extracted content and generates a structured representation of subjects, units, topics, and subtopics.

5. **Syllabus Approval:** Students review the generated syllabus structure and approve it for use across the learning modules.

6. **Learning Material:** The platform uses the approved syllabus and uploaded documents to support AI-assisted learning and concept explanations.

7. **Practice and Assessment:** Students practice using flashcards, adaptive quizzes, and examination-style answer evaluation.

8. **Progress Tracking:** Student performance updates topic mastery and learning progress.

9. **Personalized Preparation:** The study planner and Exam War-Room help students organize revision and monitor examination readiness.

10. **Continuous Revision:** Spaced repetition and topic-wise practice help students revisit concepts and strengthen their understanding.

## Project Structure

The project is organized into separate frontend and backend applications.

```text
StudyBloom/
|
|-- backend/
|   |-- src/
|   |   |-- main/
|   |   |   |-- java/
|   |   |   |   |-- common/
|   |   |   |   |-- identity/
|   |   |   |   |-- student/
|   |   |   |   |-- syllabus/
|   |   |   |   |-- learning/
|   |   |   |   |-- ai/
|   |   |   |-- resources/
|   |   |   |   |-- db/
|   |   |   |   |-- ai-prompts/
|   |   |-- test/
|   |-- pom.xml/
|
|-- frontend/
|   |-- src/
|   |   |-- app/
|   |   |-- assets/
|   |   |-- environments/
|   |-- angular.json
|   |-- package.json
|
|-- .env.example
|-- .gitignore
|-- README.md
```

The backend follows a layered architecture with controllers, services, repositories, entities, DTOs, security, AI integration, configuration, database migrations, and exception handling.

The frontend follows Angular's component-based architecture, with reusable UI components, application services, routing, and state management.

## Installation and Setup

### Prerequisites

Make sure the following tools and services are available:

- Java 21
- Maven
- Node.js and npm
- Angular CLI
- PostgreSQL database or Supabase project
- Google Gemini API key
- Git

### 1. Clone the Repository

```bash
git clone <https://github.com/vishaljamalpuri3110-bit/studyBloom.git>
cd StudyBloom
```

### 2. Database Setup

Create a PostgreSQL project using Supabase or configure a local PostgreSQL database.

Obtain the database connection details from your database provider.

Configure the required database environment variables:

```properties
SPRING_DATASOURCE_URL=your_database_jdbc_url
SPRING_DATASOURCE_USERNAME=your_database_username
SPRING_DATASOURCE_PASSWORD=your_database_password
```

Make sure the database connection uses the appropriate SSL configuration for your hosting provider.

StudyBloom uses Flyway migrations to manage database schema changes.

### 3. Backend Setup

Navigate to the backend directory:

```bash
cd backend
```

Configure the required environment variables for database connectivity and AI integration.

Example:

```properties
SPRING_DATASOURCE_URL=your_database_jdbc_url
SPRING_DATASOURCE_USERNAME=your_database_username
SPRING_DATASOURCE_PASSWORD=your_database_password

GEMINI_API_KEY=your_gemini_api_key
```

Configure additional authentication and service credentials according to the project's environment configuration.

Do not commit API keys, database passwords, OAuth secrets, or other credentials to GitHub.

Build and run the backend:

```bash
mvn clean install
mvn spring-boot:run
```

The backend will run on the configured Spring Boot port, typically:

```text
http://localhost:8080
```

### 4. Frontend Setup

Open another terminal and navigate to the frontend directory:

```bash
cd frontend
```

Install dependencies:

```bash
npm install
```

Start the Angular application:

```bash
ng serve
```

The frontend will run at:

```text
http://localhost:4200
```

## REST API Endpoints

StudyBloom exposes REST APIs for authentication, student management, syllabus processing, learning activities, and AI-powered functionality.

The exact endpoints and request formats should be verified against the backend implementation.

Typical API groups include:

| API Group | Purpose |
|---|---|
| `/api/auth/**` | Registration, login, and authentication |
| `/api/student/**` | Student profile and preferences |
| `/api/syllabus/**` | Syllabus upload, decomposition, and approval |
| `/api/subjects/**` | Subject and topic management |
| `/api/ai/**` | AI-powered learning assistance |
| `/api/pyq/**` | Previous year question paper analysis |
| `/api/flashcards/**` | Flashcard creation and revision |
| `/api/quizzes/**` | Quiz generation and assessment |
| `/api/mastery/**` | Topic mastery and progress tracking |
| `/api/planner/**` | Personalized study planning |
| `/api/viva/**` | Viva practice |
| `/api/battles/**` | Peer Battle functionality |

Refer to the actual backend controllers and API documentation for the complete endpoint list.

## Important Technical Concepts

**Generative AI:** Uses large language models to generate explanations, analyze academic content, and support personalized learning activities.

**Google Gemini API:** Provides AI capabilities for syllabus decomposition, academic explanations, question generation, and other learning workflows.

**Apache PDFBox:** A Java library used to extract text from PDF documents before further processing.

**Retrieval-Augmented Generation (RAG):** Combines document retrieval with generative AI to provide responses using relevant information from uploaded study materials.

**pgvector:** A PostgreSQL extension that supports vector storage and similarity search, enabling semantic retrieval of relevant document content.

**Semantic Embeddings:** Numerical representations of text used to identify semantically related content.

**SM-2 Algorithm:** A spaced repetition scheduling algorithm that determines suitable review intervals based on recall performance.

**Adaptive Learning:** Adjusts practice activities and difficulty based on student performance and learning progress.

**Knowledge Graph:** Represents relationships between academic concepts and topics, helping organize prerequisite dependencies and learning paths.

**OAuth 2.0:** An authorization framework used to support secure third-party authentication, including Google sign-in.

**Spring Security:** Provides authentication, authorization, and protection for backend application resources.

**Flyway:** Manages database schema changes through version-controlled migration scripts.

## Development Status

StudyBloom's core learning, AI assistance, assessment, and examination preparation modules are implemented and functional.

- **Coder Arena:** Removed from this branch (backend package, JDoodle integration, frontend view, routes, and `monaco-editor` dependency).

## Database Migrations & Configuration Notes

- Copy `.env.example` to `.env` and configure `SPRING_DATASOURCE_*`, `GOOGLE_CLIENT_*`, and `GEMINI_API_KEY` (`APP_AI_GEMINI_MODEL=gemini-3.8-flash` by default; optional `OCR_SERVICE_URL` and SMTP settings).
- Flyway runs `V1`–`V9` (`V2` and `V4` are PostgreSQL/pgvector-only). **Important:** `V9__remove_coder_arena.sql` drops `coding_submissions` and `coding_challenges` permanently—back up any rows before applying it to a persistent database, and verify `flyway_schema_history` before removing `ignore-migration-patterns: "versioned:missing"` from `backend/src/main/resources/application.yml`.

## Limitations

- AI-generated explanations and assessments depend on the quality of the uploaded content and the underlying language model.
- PDF text extraction quality can vary depending on document formatting and structure.
- Scanned documents may require OCR before their content can be processed effectively.
- AI-generated syllabus structures and questions should be reviewed for academic accuracy.
- Semantic retrieval depends on document extraction, chunking, embedding quality, and retrieval relevance.
- Mastery and examination readiness indicators are estimates of learning progress, not guarantees of examination performance.

## Screenshots

Application screenshots will be added in a future update.

## Author

**Vishal**

Project: StudyBloom – AI-Powered Personalized Learning and Exam Preparation Platform

---

**StudyBloom aims to make learning more structured, engaging, and personalized by combining Generative AI, adaptive learning, document intelligence, and intelligent examination preparation tools.**

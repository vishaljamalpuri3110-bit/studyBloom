# StudyBloom — Your little world of learning

StudyBloom is a personal AI study companion built with **Java 21 + Spring Boot 3.4** (modular monolith), **Angular 21** (standalone components + Signals + Tailwind CSS), and **PostgreSQL / Supabase (`pgvector`)**.

## Local Development (No Docker Required)

### 1. Configure Environment Variables
Copy `.env.example` to `.env` (or export variables in your shell):
- **Database**: `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` (Supabase PostgreSQL with `pgvector`)
- **Google OAuth**: `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`
- **Gemini AI**: `GEMINI_API_KEY`, `APP_AI_GEMINI_MODEL=gemini-2.5-flash`
- **JDoodle Coder Arena**: `JDOODLE_CLIENT_ID`, `JDOODLE_CLIENT_SECRET`
- **OCR Microservice (optional)**: `OCR_SERVICE_URL=http://localhost:8000`
- **SMTP Mail (optional)**: `APP_MAIL_ENABLED`, `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`

### 2. Run the Backend
```powershell
cd backend
mvn spring-boot:run
```
Flyway automatically validates `V1`–`V2` and applies `V3`–`V6` on startup. Health check: `GET http://localhost:8080/api/health`.

### 3. Run the Frontend
```powershell
cd frontend
npm install
npm start
```
Open `http://localhost:4200`. Angular proxies `/api`, `/oauth2`, and `/login/oauth2` to `http://localhost:8080` via `frontend/proxy.conf.json`.

### 4. Optional Local PaddleOCR Service
```powershell
cd ocr-service
pip install -r requirements.txt
uvicorn main:app --host 0.0.0.0 --port 8000
```

## Verification Commands
- Backend tests: `cd backend && mvn test`
- Frontend build: `cd frontend && npm run build`
- Frontend unit tests: `cd frontend && npx ng test --watch=false`

## Production Deployment
- **Backend**: Deploy `backend/` to Render using `render.yaml` (`backend/Dockerfile`) with `APP_COOKIE_SECURE=true`.
- **Frontend**: Deploy `frontend/` to Vercel (`frontend/vercel.json`) or Netlify (`frontend/netlify.toml`), updating the backend URL rewrite target to your Render service URL so session cookies remain same-site.

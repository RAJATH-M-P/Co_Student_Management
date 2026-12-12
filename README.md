# CampusFlow — Full-stack Student Management System

Your original Spring Boot + MySQL student REST API has been expanded with a React frontend and modules for student records, attendance, marks, fee tracking, announcements, dashboard summaries and CSV reports.

## Stack
- Backend: Java 17, Spring Boot 3.5, Spring Web, Spring Data JPA, Spring Security, JWT, MySQL 8
- Frontend: React, Vite, Lucide icons, responsive CSS
- API: REST/JSON, bearer-token authentication

## Project layout
- `src/main/java/com/example/demo/` — Spring Boot entities, repositories, authentication and API controllers
- `src/main/resources/application.properties` — backend/database/JWT configuration
- `frontend/` — React app
- `docker-compose.yml` — MySQL and backend containers

## Run locally (recommended for first run)

### 1. Start MySQL
Install MySQL 8 and create a database named `studentdb`, or run only the database service using Docker:

```bash
docker compose up -d mysql-db
```

Copy `.env.example` to `.env` and set a local database password and a random `JWT_SECRET` of at least 32 characters. For the Docker MySQL service the host port is `3307`; the backend container uses `mysql-db:3306`.

### 2. Start backend
From the project root:

```bash
./mvnw spring-boot:run
```

Windows PowerShell:

```powershell
$env:DB_URL = "jdbc:mysql://localhost:3307/studentdb?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:DB_USERNAME = "root"
$env:DB_PASSWORD = "your-local-database-password"
$env:JWT_SECRET = "your-random-secret-at-least-32-characters"
$env:GEMINI_API_KEY = "your-Gemini-API-key"
.\mvnw.cmd spring-boot:run
```

Backend: `http://localhost:8081`

### 3. Start React frontend
Open a second terminal:

```bash
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`.

## First login
Choose **Create account** on the login screen to register the first administrator. Password must be at least 8 characters. Then sign in. The sample form is prefilled with username `admin` and password `admin1234`; these are only convenient form defaults and do not represent an existing account. Create the account before signing in.

## API routes
All `/api/**` routes require `Authorization: Bearer <token>` after signing in.

| Method | Route | Purpose |
|---|---|---|
| POST | `/auth/register` | Create administrator account |
| POST | `/auth/login` | Login and receive JWT |
| GET | `/api/dashboard` | Dashboard totals and recent items |
| GET/POST | `/api/students` | List/search and create students |
| PUT/DELETE | `/api/students/{id}` | Update/delete a student |
| GET/POST | `/api/attendance` | List and mark attendance (one record per student/date) |
| GET/POST | `/api/marks` | List and add marks |
| DELETE | `/api/marks/{id}` | Delete a mark record |
| GET/POST | `/api/fees` | List and add fee records |
| DELETE | `/api/fees/{id}` | Delete a fee record |
| GET/POST | `/api/notifications` | List and publish announcements |
| DELETE | `/api/notifications/{id}` | Delete an announcement |
| POST | `/api/admin/chatbot` | Ask the authenticated administrator assistant |
| GET | `/api/reports/students.csv` | Download student CSV |
| GET | `/api/reports/fees.csv` | Download fee CSV |

The chatbot accepts `{"message":"Show students below 75% attendance"}` and responds with `success`, `reply`, `data` and `type`. It uses repository-backed aggregates for campus questions and uses Gemini only to explain those verified facts; general academic questions are sent without querying CampusFlow data. The backend uses Google's `generateContent` REST API at `https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent`, with `x-goog-api-key` and `GEMINI_MODEL` (default `gemini-3.6-flash`). The model, base URL and timeouts can be configured through `GEMINI_MODEL`, `GEMINI_BASE_URL`, `GEMINI_CONNECT_TIMEOUT_MS` and `GEMINI_READ_TIMEOUT_MS`.

The endpoint/request format and model default were checked against Google's [GenerateContent API reference](https://ai.google.dev/api/generate-content) and [Gemini models documentation](https://ai.google.dev/gemini-api/docs/models).

## Test the chatbot with Postman

1. Sign in with an administrator using `POST http://localhost:8081/auth/login` and JSON body `{"username":"admin","password":"your-password"}`. Copy the returned `token`.
2. Send `POST http://localhost:8081/api/admin/chatbot` with `Authorization: Bearer <token>`, `Content-Type: application/json`, and a JSON body such as:

   ```json
   {"message":"Give me an overall college summary"}
   ```

   Successful responses include `success: true`, an AI-written `reply`, structured `data` rows from the backend, and a query `type`. The reply can vary; the structured values are the verified records.
3. Use these questions to exercise each data path:
   - `How many students are registered?`
   - `Show students below 75% attendance`
   - `Show the top 10 performing students`
   - `Which students have pending fees?`
   - `What are the latest announcements?`
   - `Explain Java interfaces` (general academic assistance; no CampusFlow data query)
4. To create local sample data, use the existing authenticated endpoints: `POST /api/students` with `{"name":"Sample Student","email":"sample.student@example.test","department":"Computing","yearOfStudy":"Year 1","status":"Active"}`. Use its returned `id` in these requests:

   Send four separate `POST /api/attendance` requests:

   ```json
   {"studentId":1,"attendanceDate":"2026-12-01","status":"Present"}
   {"studentId":1,"attendanceDate":"2026-12-02","status":"Present"}
   {"studentId":1,"attendanceDate":"2026-12-03","status":"Absent"}
   {"studentId":1,"attendanceDate":"2026-12-04","status":"Absent"}
   ```

   Then send `POST /api/marks` with `{"studentId":1,"subject":"Java","examType":"Internal 1","marksObtained":35,"maxMarks":100}` and `POST /api/fees` with `{"studentId":1,"description":"Tuition","amount":1000,"paidAmount":250,"dueDate":"2026-12-20"}`.

   Replace `1` with the returned student ID. These records should produce 50% attendance, a 35% mark, and ₹750 pending. Attendance below 75% follows the existing frontend rule: `Present` rows divided by all recorded attendance rows; a student without recorded rows is shown as 0%. For the marks ranking, add another student with a higher percentage.
5. Example of an attendance response shape (the AI wording may vary; structured `data` is calculated by the backend):

   ```json
   {
     "success": true,
     "reply": "Sample Student has 50% attendance across 4 recorded days.",
     "data": [
       {
         "studentId": 1,
         "name": "Sample Student",
         "department": "Computing",
         "presentRecords": 2,
         "totalRecords": 4,
         "attendancePercentage": 50.0
       }
     ],
     "type": "ATTENDANCE_BELOW_THRESHOLD"
   }
   ```

6. Authentication checks: no token or an invalid token must not receive chatbot data. The chatbot route checks the verified JWT role on the backend; a non-ADMIN role is forbidden. An empty `GEMINI_API_KEY` returns `503`; a provider rate limit returns `429`; other provider failures return a generic `502` without exposing the provider response or API key. Automated tests use a local stub for the Gemini HTTP contract; a live Google request requires a valid key.
7. To test the UI, log in at `http://localhost:5173`, use the floating **AI Assistant** button, select a suggested question, then try Enter, Clear conversation, a long response/table, and a mobile viewport.

## Docker run
Copy `.env.example` to `.env`, set `DB_PASSWORD` and `JWT_SECRET`, and optionally set `GEMINI_API_KEY`. If reusing an existing `mysql_data` volume, `DB_PASSWORD` must match the password already stored in that MySQL volume; changing the variable does not reset or delete the volume. The Gemini key is passed only to the backend container. Then start the stack:

```bash
docker compose up --build
```

Backend is exposed on port 8081 and MySQL remains on host port 3307 with its existing named volume. Run the React frontend separately using the steps above, or deploy the frontend build to a static web server. Do not use `docker compose down -v` if the database volume must be preserved.

## Important production notes
- Keep `.env` out of source control; `.env.example` contains placeholders only. Set a unique database password and `JWT_SECRET` before deployment.
- Registration currently remains publicly accessible and creates an `ADMIN` account, as in the original application. Disable or restrict `/auth/register` before public deployment; the chatbot itself requires an authenticated token with the signed `ADMIN` role.
- Database-derived chatbot facts are sent to Google Gemini for response generation. Review Google's API data-use terms and your institution's privacy requirements before sending student-related context.
- This is a practical starter application, not a production-hardened college ERP. It currently has one administrator role; student self-service login, password reset, payment gateway integration, email/SMS delivery and PDF generation are not implemented. Reports currently export CSV, which opens in Excel.
- Student deletion currently deletes the student row only. Review related attendance, marks and fee rows before deleting real records.

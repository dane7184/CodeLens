# CodeLens: how to run it and how it works

This guide has two parts: getting the project running on your machine, and a walk through what happens inside it. The [README](../README.md) is the reference for the REST API, the evaluation rules and every configuration variable.

- [Part 1: Running the project](#part-1-running-the-project)
  - [Option A: everything in Docker](#option-a-everything-in-docker)
  - [Option B: local development](#option-b-local-development)
  - [Using a real model instead of the demo analyzer](#using-a-real-model-instead-of-the-demo-analyzer)
  - [Running the tests](#running-the-tests)
  - [Troubleshooting](#troubleshooting)
- [Part 2: How it works](#part-2-how-it-works)
  - [The three services](#the-three-services)
  - [What happens when you analyze code](#what-happens-when-you-analyze-code)
  - [Sign-in and sessions](#sign-in-and-sessions)
  - [Evaluation](#evaluation)
  - [Where to find things in the code](#where-to-find-things-in-the-code)

---

## Part 1: Running the project

CodeLens is three services: a PostgreSQL database, a Spring Boot API (`backend/`) and a Next.js web app (`frontend/`). You can run all three in Docker, or run only the database in Docker and the other two from source.

Commands are shown for PowerShell. In bash, use `cp` instead of `Copy-Item` and `./gradlew` instead of `.\gradlew.bat`.

### Option A: everything in Docker

Use this if you only want to try the application. You need Docker Desktop, and it must be running.

1. Create the environment file:

   ```powershell
   Copy-Item .env.example .env
   ```

2. Open `.env` and set `POSTGRES_PASSWORD` to any value. Everything else has a working default.

3. Build and start:

   ```powershell
   docker compose up --build
   ```

   The first build takes several minutes because the backend image installs Semgrep.

4. Open <http://localhost:3000>, register an account, and go to **Analyze**.

To stop, press `Ctrl+C`, or run `docker compose down`. Your data stays in the `postgres-data` volume; `docker compose down -v` deletes it.

### Option B: local development

Use this if you want to change code and see the result immediately.

**Prerequisites**

| Tool | Version | Used for |
|---|---|---|
| JDK | 21 | Backend. The Gradle wrapper runs on JDK 17 to 24, not newer. |
| Node.js | 22 or newer | Frontend, and ESLint for the backend |
| Docker Desktop | any recent | The PostgreSQL container |

**1. Environment file**

```powershell
Copy-Item .env.example .env
```

In `.env`, set `POSTGRES_PASSWORD` and set `DB_PASSWORD` to the same value.

**2. Database**

```powershell
docker compose up -d postgres
```

PostgreSQL is now on `localhost:5433`. You do not create tables yourself: Flyway runs the migrations in `backend/src/main/resources/db/migration` when the backend starts.

**3. Backend**, on <http://localhost:8080>

```powershell
cd backend
.\gradlew.bat bootRun
```

The backend reads `../.env` by itself. It is ready when the log shows `Started CodeLensApplication`. You can check it at <http://localhost:8080/api/v1/health>.

If your default JDK is newer than 24, point `JAVA_HOME` at a JDK 21 for this terminal first:

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-21"
```

**4. Frontend**, on <http://localhost:3000>, in a second terminal

```powershell
cd frontend
npm install
npm run dev
```

**5. Static analysis tools (optional)**

Outside Docker the two tools are optional. A missing tool is skipped and the analysis still runs on the model alone.

- **ESLint** (JavaScript and TypeScript): run `npm ci` once in `backend/tools/eslint`.
- **Semgrep** (Java, JavaScript, TypeScript, Python): `pip install semgrep` so that `semgrep` is on the `PATH`, or set `SEMGREP_COMMAND` in `.env` to the executable.

The health endpoint lists the analyzers the backend found.

### Using a real model instead of the demo analyzer

By default `LLM_PROVIDER=demo`. The demo analyzer is a set of built-in pattern rules, **not a language model**. It exists so the application runs without an API key, and its output is labelled as demo output in the UI. Do not judge the quality of the analysis from it.

To use a real model, edit `.env` and restart the backend:

```ini
# Claude
LLM_PROVIDER=anthropic
LLM_API_KEY=your-key
# LLM_MODEL is optional and defaults to claude-opus-5-5

# or any OpenAI-compatible service (a gateway, Ollama, vLLM)
LLM_PROVIDER=openai-compatible
LLM_BASE_URL=https://api.example.com/v1
LLM_MODEL=model-name
LLM_API_KEY=your-key-if-needed
```

The key is read only by the backend and is never sent to the browser.

### Running the tests

No test needs an API key, a running database or the static analysis tools.

```powershell
cd backend;  .\gradlew.bat test      # JUnit 5 with an in-memory H2 database
cd frontend; npm test                # Vitest and Testing Library
cd frontend; npm run lint; npm run typecheck
```

### Troubleshooting

| Symptom | Cause and fix |
|---|---|
| `Set POSTGRES_PASSWORD in .env` | `.env` is missing or the password is empty. |
| `docker compose` cannot connect to the Docker engine | Docker Desktop is not running. Start it and wait until it is ready. |
| A port is already in use (Docker) | Change `FRONTEND_HOST_PORT`, `BACKEND_HOST_PORT` or `POSTGRES_HOST_PORT` in `.env`. If you change the backend port, set `NEXT_PUBLIC_API_URL` to match and rebuild the frontend. If you change the frontend port, set `CORS_ALLOWED_ORIGINS` to match. |
| A port is already in use (local development) | Backend: set `SERVER_PORT` in `.env`. Frontend: `npm run dev -- -p 3100`. Then tell each side about the other: put `NEXT_PUBLIC_API_URL=http://localhost:<backend port>` in `frontend/.env.local`, and set `CORS_ALLOWED_ORIGINS=http://localhost:<frontend port>` in `.env`. Restart both. |
| Gradle fails immediately with an unsupported Java version | Your default JDK is too new. Set `JAVA_HOME` to a JDK 21 as shown above. |
| Backend fails with a database authentication error | `DB_PASSWORD` differs from `POSTGRES_PASSWORD`, or the database volume was created with an older password. `docker compose down -v` resets the volume (and deletes its data). |
| The UI says it could not reach the CodeLens API | The backend is not running, or `NEXT_PUBLIC_API_URL` points to the wrong port. |
| Requests fail in the browser with a CORS error | The address you opened the frontend on is not in `CORS_ALLOWED_ORIGINS`. |
| You are signed out every time the backend restarts | `JWT_SECRET` is empty, so a new signing key is generated at each start. Set it to a fixed value of at least 32 bytes. |
| The code editor does not load | The Monaco editor is loaded from a CDN, so the browser needs internet access. |

---

## Part 2: How it works

### The three services

```
 Browser
    │
    ▼
 Frontend  (Next.js, port 3000)        pages, forms, editor, charts
    │   JSON over HTTP, /api/v1/...
    ▼
 Backend   (Spring Boot, port 8080)    auth, analysis pipeline, history, evaluation
    │                  │                      │
    ▼                  ▼                      ▼
 PostgreSQL      Semgrep / ESLint        LLM provider
 users, analyses,   (local processes)    (Anthropic, OpenAI-compatible,
 findings, runs                           or the built-in demo analyzer)
```

The frontend holds no business logic. It calls the backend's REST API from the browser, and the backend is the only part that talks to the database, the static analysis tools and the model.

### What happens when you analyze code

An analysis can take a minute or more, so it does not run inside the HTTP request. The request stores the job and returns at once, a worker thread does the work, and the browser polls for progress.

**1. Submit.** The Analyze page sends `POST /api/v1/analyses` with the code, language, mode (explain, bugs, security or full) and depth (quick, standard or deep). `AnalysisService.submit` validates the code, checks the user's rate limit, saves a row with status `PENDING`, hands the job to a thread pool and returns `202` with the new analysis id.

**2. Poll.** The frontend hook `useAnalysis` requests `GET /api/v1/analyses/{id}` once a second and shows the current stage in the progress panel. It stops when the status becomes `COMPLETED` or `FAILED`.

**3. Run the pipeline.** On the worker thread, `AnalysisRunner` runs `AnalysisPipeline` and updates the stage in the database as it goes:

| Stage | What happens |
|---|---|
| `VALIDATING` | The code must be non-empty, within the size and line limits, and text rather than binary. A heuristic also compares the code with the selected language and adds a warning if they clearly disagree. |
| `STATIC_ANALYSIS` | Every installed tool that supports the language runs: Semgrep with the bundled rules, and ESLint for JavaScript and TypeScript. A tool that fails adds a warning instead of failing the analysis. Explain mode skips this stage. |
| `AI_ANALYSIS` | `PromptBuilder` assembles the prompt from the templates in `resources/prompts`, including the numbered source lines and the tool findings. The configured `LlmProvider` is called, and `AiResponseParser` validates the JSON reply. A reply that cannot be parsed is retried once with a note saying what was wrong. |
| `MERGING` | `FindingMerger` puts the model's issues and the tool findings into one shape. When a tool finding and a model issue overlap on the same lines and describe the same thing, they become one finding. |
| `DONE` | The summary, explanation, findings and suggested corrected code are saved, and the status becomes `COMPLETED`. |

If any step fails, the analysis is saved as `FAILED` with a message that is safe to show the user. Internal details go to the server log only.

**4. Show the result.** The next poll returns the full result and the page renders it in tabs: overview, issues, fixes, corrected code (a read-only diff against the original) and explanation.

Some rules the pipeline follows, which explain what you see in the UI:

- **Submitted code is never executed.** The tools parse it and the model reads it as text. Suggested fixes are text too and are never applied.
- **Each finding states its source:** `AI` (the model), `STATIC` (a tool) or `MERGED` (both).
- **Line numbers are not guessed.** A location the model returns that lies outside the submitted code is discarded, and the finding is shown without a location.
- **User code is treated as data.** It is placed in the user message between markers containing a random per-request token, and the system prompt tells the model to report any instructions embedded in the code as a finding rather than follow them.

### Sign-in and sessions

- Registering or signing in returns a short-lived **access token** (a JWT, 15 minutes) and sets a **refresh token** as an `httpOnly` cookie.
- The frontend keeps the access token in memory only and sends it as `Authorization: Bearer ...` on every API call.
- When a call returns `401`, the API client (`frontend/src/lib/api/client.ts`) calls `POST /api/v1/auth/refresh` once, gets a new access token, and repeats the original call. The refresh token is rotated on each use.
- On the backend, `JwtAuthenticationFilter` validates the token on each request. Every query for an analysis includes the user id, so one user can never read another's analyses.

### Evaluation

The Evaluation page measures how well the configured analyzer detects known defects. The dataset is ten small snippets in `backend/src/main/resources/evaluation`, each with one known bug, its expected lines and a reference fix.

Starting a run sends every case through the same pipeline a normal analysis uses, then compares the findings with the expected issue by location and by keywords. The result is a detection rate, precision and F1 score, plus a structural check of each suggested fix. The exact matching rules are in the README.

A run with the demo analyzer measures the built-in pattern rules, not a model.

### Where to find things in the code

| You want to change | Look in |
|---|---|
| Pipeline steps and their order | `backend/src/main/java/com/codelens/analysis/pipeline/AnalysisPipeline.java` |
| What the model is asked | `backend/src/main/resources/prompts/` and `ai/PromptBuilder.java` |
| How the model's reply is validated | `ai/AiResponseParser.java` |
| LLM providers (add one by implementing `LlmProvider`) | `ai/provider/` |
| Static analyzers (add one by implementing `StaticAnalyzer`) | `staticanalysis/` |
| Semgrep rules | `backend/src/main/resources/static/semgrep/codelens-rules.yml` |
| Sign-in, tokens, security configuration | `auth/` |
| History search and dashboard statistics | `history/` |
| Evaluation cases and scoring | `evaluation/` and `resources/evaluation/dataset.json` |
| Database schema | `backend/src/main/resources/db/migration/` |
| Default settings and limits | `backend/src/main/resources/application.yml` |
| Pages and routes | `frontend/src/app/` |
| UI components | `frontend/src/components/` |
| API calls and response types | `frontend/src/lib/api/` |

Backend paths without a prefix are under `backend/src/main/java/com/codelens/`.

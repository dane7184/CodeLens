# CodeLens

CodeLens is a web application for understanding unfamiliar source code. You paste or upload code, and it returns a structured result: what the code does, potential bugs and vulnerabilities with the lines they affect, why each one happens, and a suggested fix you can compare side by side with your original.

It is a structured analysis tool rather than a chatbot. Every analysis runs through the same pipeline and comes back in the same shape.

- **Languages:** Java, JavaScript, TypeScript, Python, SQL
- **Modes:** explain code, detect bugs, security review, full analysis
- **Stack:** Next.js (App Router) and TypeScript on the frontend; Java 21 and Spring Boot 3.5 on the backend; PostgreSQL; Semgrep and ESLint for static analysis; any LLM behind a provider interface

## Contents

- [Quick start with Docker](#quick-start-with-docker)
- [Choosing an LLM provider](#choosing-an-llm-provider)
- [Local development](#local-development)
- [How an analysis works](#how-an-analysis-works)
- [Evaluation](#evaluation)
- [Security](#security)
- [REST API](#rest-api)
- [Testing](#testing)
- [Project layout](#project-layout)
- [Configuration reference](#configuration-reference)
- [Known limitations](#known-limitations)

## Quick start with Docker

You need Docker with Compose.

```bash
cp .env.example .env
# Edit .env and set POSTGRES_PASSWORD (any value). Everything else has a default.
docker compose up --build
```

Then open <http://localhost:3000>, create an account and analyze some code.

The first build takes several minutes because the backend image installs Semgrep. If port 3000, 8080 or 5433 is already in use, change `FRONTEND_HOST_PORT`, `BACKEND_HOST_PORT` or `POSTGRES_HOST_PORT` in `.env`. When you change the backend port, set `NEXT_PUBLIC_API_URL` to match and rebuild the frontend, and when you change the frontend port, set `CORS_ALLOWED_ORIGINS` to match.

Out of the box the stack runs with the **demo analyzer**, which needs no API key. See the next section before judging the results.

## Choosing an LLM provider

The provider is selected with `LLM_PROVIDER` in `.env`.

| `LLM_PROVIDER` | What it is | Required settings |
|---|---|---|
| `demo` (default) | Built-in pattern rules. **Not a language model.** It lists declarations and flags a handful of common defects so the application can be run and demonstrated without a key. Its output is labelled as demo output everywhere in the UI. | none |
| `anthropic` | Claude through the official Anthropic Java SDK. | `LLM_API_KEY`; `LLM_MODEL` is optional and defaults to `claude-opus-5-5` |
| `openai-compatible` | Any service that implements the OpenAI chat-completions protocol, including gateways and local servers such as Ollama or vLLM. | `LLM_BASE_URL`, `LLM_MODEL`; `LLM_API_KEY` if the service needs one |

Notes on the Anthropic provider:

- The reply is constrained to the analysis JSON schema with structured outputs.
- Analysis depth maps to the model's `effort` setting (quick, standard, deep to low, medium, high). Current Claude models reject sampling parameters, so `LLM_TEMPERATURE` is not sent to this provider.
- Server-side refusal fallbacks are on by default: if the primary model declines a request on policy grounds, which can happen when reviewing deliberately vulnerable code, the API reruns it on a fallback model within the same call. Set `LLM_REFUSAL_FALLBACK=false` to turn this off.

API keys are read only by the backend. They are never sent to the browser.

To add another provider, implement `com.codelens.ai.LlmProvider` and add a case to `LlmProviderConfig`. Nothing else in the application refers to a concrete provider.

## Local development

Prerequisites: JDK 21, Node.js 22 or newer, and Docker for the database. (The Gradle wrapper runs on JDK 17 to 24. If your default JDK is newer, point `JAVA_HOME` at a JDK 21 before running `./gradlew`.)

```bash
cp .env.example .env            # set POSTGRES_PASSWORD and the same value for DB_PASSWORD
docker compose up -d postgres   # PostgreSQL on localhost:5433
```

Backend, on <http://localhost:8080>:

```bash
cd backend
./gradlew bootRun               # reads ../.env automatically
```

Frontend, on <http://localhost:3000>:

```bash
cd frontend
npm install
npm run dev
```

Flyway creates the schema on first start, and the evaluation dataset is loaded from `backend/src/main/resources/evaluation`.

### Static analysis tools when running outside Docker

The backend Docker image ships both tools. Outside Docker they are optional: a missing tool is detected at startup, skipped, and re-checked every few minutes, and the analysis still runs.

- **Semgrep:** install it (`pip install semgrep`) so that `semgrep` is on the `PATH`, or set `SEMGREP_COMMAND` to the executable.
- **ESLint:** run `npm ci` once in `backend/tools/eslint`.

`GET /api/v1/health` lists the analyzers that are currently available, and the workspace shows the same list.

## How an analysis works

`POST /api/v1/analyses` stores the submission and returns `202` immediately. A worker runs the pipeline while the client polls `GET /api/v1/analyses/{id}`, which reports the current stage.

1. **Validate** the code: not empty, within the size and line limits, and text rather than binary.
2. **Check the language.** A heuristic detector adds a warning when the code clearly looks like a different language than the one selected.
3. **Run static analysis.** Semgrep (bundled rules in `resources/static/semgrep`) for Java, JavaScript, TypeScript and Python; ESLint for JavaScript and TypeScript.
4. **Build the prompt** from the templates in `resources/prompts`.
5. **Call the model** with the code and the tool findings.
6. **Validate the reply.** Unparseable replies are retried once. Missing optional sections become empty, unknown enum values fall back to neutral defaults, and unusable issues are dropped.
7. **Normalize** AI and tool findings into one shape.
8. **Merge duplicates.** A tool finding and an AI issue on overlapping lines that share a category or vocabulary become one finding.
9. **Save** the result.
10. **Return** it to the client.

Things worth knowing about the result:

- **Every finding states its source.** `AI` came from the model, `STATIC` from a tool, and `MERGED` was reported by both. Tool findings have no confidence score, and the UI says "Rule match" instead of inventing one.
- **Line numbers are never guessed.** The model sees numbered lines. A location it returns that falls outside the submitted code is discarded, and the finding is shown with "Location not established".
- **Findings are potential issues.** The UI presents them that way, with the model's own confidence, and an empty list is described as "nothing reported" rather than "no bugs".
- **Fixes are suggestions.** The corrected code is shown in a read-only diff next to the original with a copy button. Nothing is applied or overwritten.

Explain mode skips static analysis and returns no issues.

## Evaluation

The Evaluation page measures detection quality against ten fixed snippets, each containing one known defect:

| # | Case | Language |
|---|---|---|
| 1 | Null pointer dereference | Java |
| 2 | Incorrect equals comparison | Java |
| 3 | SQL injection | Java |
| 4 | Missing await in asynchronous code | JavaScript |
| 5 | Incorrect array boundary | JavaScript |
| 6 | Unsafe type assertion | TypeScript |
| 7 | Mutable default argument | Python |
| 8 | File resource not properly closed | Python |
| 9 | Division by zero | Java |
| 10 | Exposed API secret | JavaScript |

Each case is defined in `evaluation/dataset.json` with its source file, expected lines, expected issue, reference fix and scoring rules. A run sends every case through the same pipeline users get, in full-analysis mode at standard depth, so the dataset, settings and rules are the same every time. A run makes one model request per case.

### When a finding counts

A finding matches the expected issue only if both are true:

- **Location:** its line range overlaps the expected range, allowing one line either side. A finding with no location never matches.
- **Substance:** its title, description and root cause contain at least one term from *every* keyword group defined for the case. For SQL injection, for example: (`sql` or `query`) and (`inject`, `concatenat`, `parameteriz` or `prepared`).

Category and severity are not used for matching, so a finding is not correct merely because it carries the right label.

Every other finding is a **false positive**, with three exceptions that are ignored: a second finding for the same expected issue, findings of `INFO` severity, and findings that match a secondary observation the case explicitly tolerates (such as a missing HTTP status check in the secret-exposure snippet).

### Metrics

```
Detection rate = TP / (TP + FN)
Precision      = TP / (TP + FP)
F1             = 2 × Precision × Recall / (Precision + Recall)
```

TP is the number of cases whose issue was detected, FN the number missed (a case whose analysis failed counts as missed), and FP the number of incorrect reports across all cases. A ratio with a zero denominator is reported as undefined and shown as a dash.

**Fix validation** checks the suggested code for each detected issue against patterns defined for the case: the constructs a real fix needs must be present and the defective construct must be gone. Suggested code is never executed, so this is a structural check, not proof that a fix is correct.

A run made with the demo analyzer is labelled as such. Its numbers describe the built-in pattern rules and say nothing about a real model.

## Security

- **Submitted code is never executed.** Static analyzers parse it; ESLint receives it on stdin with a fixed configuration and Semgrep reads it from a temporary file that is deleted afterwards. Processes are started with an argument list (no shell), a timeout and an output cap. Suggested fixes are text and are never applied or run.
- **Prompt injection.** User code appears only in the user message, between markers that contain a random per-request token the submitter cannot predict, and each line carries a number prefix. The system prompt states that the fenced content is data and asks the model to report embedded instructions as a finding. The reply is schema-constrained where the provider supports it and validated on the backend in every case, so the worst a successful injection can do is distort the findings of that one analysis.
- **Passwords** are hashed with BCrypt (cost 12).
- **Sessions.** A 15-minute JWT access token is kept in memory by the frontend. The refresh token is opaque, stored hashed, rotated on every use, and sent as an `httpOnly`, `SameSite` cookie scoped to `/api/v1/auth`.
- **Ownership.** Every query for an analysis includes the user id. Another user's analysis and a non-existent one both return `404`.
- **Rate limits** apply to analysis submissions (per user), evaluation runs (per user), and sign-in and sign-up attempts. They are in memory, per instance.
- **Input limits.** Source size and line count are configurable, and upload type and size are checked in the browser before a file is read.
- **Errors** returned to clients never include stack traces, provider responses or other internals.
- **Secrets** come from environment variables. `.env` is ignored by git.

## REST API

All responses use one envelope:

```json
{ "success": true,  "data": { }, "error": null, "timestamp": "2026-01-01T00:00:00Z" }
{ "success": false, "data": null, "error": { "code": "VALIDATION_FAILED", "message": "…", "details": [{ "field": "language", "message": "…" }] }, "timestamp": "…" }
```

| Method and path | Purpose |
|---|---|
| `POST /api/v1/auth/register` | Create an account and start a session |
| `POST /api/v1/auth/login` | Start a session |
| `POST /api/v1/auth/refresh` | Exchange the refresh cookie for a new access token |
| `POST /api/v1/auth/logout` | Revoke the refresh token |
| `POST /api/v1/analyses` | Submit code. Returns `202` with the pending analysis |
| `GET /api/v1/analyses` | List your analyses. Filters: `q`, `language`, `from`, `to`, `tz`, `page`, `size` |
| `GET /api/v1/analyses/stats` | Dashboard figures for your analyses. Parameters: `days`, `tz` |
| `GET /api/v1/analyses/{id}` | One analysis, including status, stage and results |
| `DELETE /api/v1/analyses/{id}` | Delete an analysis and its findings |
| `GET /api/v1/evaluations/datasets` | The ten benchmark cases |
| `POST /api/v1/evaluations/run` | Start a run. Returns `202`; one run at a time |
| `GET /api/v1/evaluations/runs` | Recent runs |
| `GET /api/v1/evaluations/runs/{id}` | One run with per-case results |
| `GET /api/v1/health` | Status, database, configured model and available analyzers |

Everything except the auth and health endpoints requires `Authorization: Bearer <access token>`.

## Testing

No test needs a paid API, a database server or the static-analysis tools.

```bash
cd backend && ./gradlew test     # JUnit 5, Mockito, MockMvc, H2 running the real Flyway migrations
cd frontend && npm test          # Vitest and Testing Library
cd frontend && npm run lint && npm run typecheck
```

Backend tests cover authentication and token rotation, the JWT service, rate limiting, AI response parsing, the prompt builder's injection defenses, LLM providers against canned HTTP responses, finding merging, the pipeline, both static-analyzer adapters with a fake process runner, repository queries, ownership through the HTTP API, and the evaluation matcher, metrics and fix validator.

Frontend tests cover form validation, upload checks, API error handling including token refresh, the sign-in and sign-up forms, and rendering of analysis results.

GitHub Actions runs both suites, validates the bundled Semgrep rules and builds the Docker images.

## Project layout

```
backend/
  src/main/java/com/codelens/
    common/          API envelope, error handling, rate limiter, typed configuration
    auth/            register, login, refresh, JWT filter, security configuration
    user/            User entity and service
    analysis/        submission, worker, persistence, and the pipeline
    ai/              LlmProvider interface, providers, prompt builder, response parser
    staticanalysis/  StaticAnalyzer interface, Semgrep and ESLint adapters
    history/         search, filters and dashboard statistics
    evaluation/      dataset loader, matcher, metrics, fix validator, runner
    system/          health endpoint
  src/main/resources/
    db/migration/    Flyway migrations
    prompts/         prompt templates
    static/semgrep/  bundled Semgrep rules
    evaluation/      dataset.json and the case files
  tools/eslint/      pinned ESLint installation and its fixed configuration
frontend/
  src/app/           routes: landing, login, register, dashboard, analyze, analyses/[id], history, evaluation
  src/components/    UI by area, plus shadcn/ui primitives in ui/
  src/lib/           API client, schemas, formatting, constants
docker-compose.yml
.github/workflows/ci.yml
docs/CHECKLIST.md
```

To support another static analyzer, implement `com.codelens.staticanalysis.StaticAnalyzer` as a Spring bean. `StaticAnalysisService` discovers it automatically.

## Configuration reference

`.env.example` documents every variable. The ones you are most likely to change:

| Variable | Default | Meaning |
|---|---|---|
| `POSTGRES_PASSWORD`, `DB_PASSWORD` | none | Database password (required) |
| `JWT_SECRET` | random per start | Access-token signing key, at least 32 bytes |
| `LLM_PROVIDER` | `demo` | `anthropic`, `openai-compatible` or `demo` |
| `LLM_API_KEY`, `LLM_MODEL`, `LLM_BASE_URL` | empty | Provider settings |
| `LLM_MAX_TOKENS` | `32000` | Upper bound on reply tokens |
| `LLM_TIMEOUT`, `LLM_MAX_RETRIES` | `120s`, `2` | Request timeout and retries |
| `ANALYSIS_MAX_SOURCE_CHARS` | `50000` | Source size limit. Keep `MAX_SOURCE_CHARS` in `frontend/src/lib/constants.ts` in step |
| `ANALYSIS_RATE_LIMIT`, `ANALYSIS_RATE_WINDOW` | `20`, `1h` | Analyses per user per window |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000` | Browser origins allowed to call the API |
| `NEXT_PUBLIC_API_URL` | `http://localhost:8080` | API address compiled into the frontend |

## Known limitations

- The demo analyzer is a stand-in so the project runs without a key. It is not representative of model-backed analysis.
- Rate limits and the "one evaluation run at a time" rule are held in memory, so they are per backend instance. Running several instances would need a shared store.
- An analysis in progress when the backend restarts is marked as failed and has to be submitted again.
- The editor loads Monaco from a CDN (the default of `@monaco-editor/react`), so the browser needs internet access.
- Semgrep has no useful SQL support, so SQL is analyzed by the model alone.
- Fix validation is structural. It can pass a fix that is wrong in ways the patterns do not describe.

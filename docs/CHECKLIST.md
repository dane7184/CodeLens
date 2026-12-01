# CodeLens development checklist

Status legend: `[ ]` not started, `[~]` in progress, `[x]` done and verified.

## Phase 1 — Project initialization and UI foundation
- [x] Repository layout, `.gitignore`, `.env.example`
- [x] Next.js (App Router, TypeScript, Tailwind, shadcn/ui) scaffold
- [x] Design tokens: dark theme, severity colours, typography
- [x] App shell (sidebar, top bar) and landing page

## Phase 2 — Backend foundation, database, authentication
- [x] Spring Boot project, Gradle wrapper, Java 21 toolchain
- [x] Flyway migrations for all tables
- [x] Consistent API envelope and global error handling
- [x] Register / login / refresh with BCrypt + JWT
- [x] Health endpoint
- [x] Frontend auth pages and session handling

## Phase 3 — Code editor and analysis API
- [x] Analysis entities, repositories, DTOs
- [x] `POST/GET/DELETE /api/v1/analyses` with ownership checks
- [x] Input size limits and rate limiting
- [x] Workspace screen: Monaco editor, file upload, configuration panel

## Phase 4 — LLM integration and structured explanations
- [x] `LlmProvider` abstraction and providers
- [x] Prompt templates separated from code
- [x] Response parsing and validation
- [x] Timeouts, retries, error handling
- [x] Overview and Code Explanation tabs

## Phase 5 — Bug detection and static analysis
- [x] `StaticAnalyzer` abstraction, Semgrep and ESLint runners
- [x] Finding normalization and duplicate merging
- [x] Detected Issues tab with severity, confidence, source

## Phase 6 — Suggested fixes and code comparison
- [x] Suggested Fixes and Corrected Code tabs
- [x] Side-by-side diff with change explanations and copy

## Phase 7 — Analysis history
- [x] Search, language and date filters, pagination
- [x] Detail view and delete
- [x] Dashboard statistics from real data

## Phase 8 — Evaluation dataset and dashboard
- [x] 10-case dataset
- [x] Matching rules, metrics, repeatable runner
- [x] Evaluation API and dashboard

## Phase 9 — Testing, Docker, documentation
- [x] Backend tests (services, controllers, repositories, auth, parsing, metrics)
- [x] Frontend tests (components, validation, results rendering, API errors)
- [x] Dockerfiles and Docker Compose
- [x] Live end-to-end run against PostgreSQL with Semgrep and ESLint, driven through a browser
- [x] GitHub Actions CI
- [x] README

## Verification notes

- Backend and frontend test suites pass; see the README for what they cover.
- The Anthropic and OpenAI-compatible providers are covered by tests with mocked
  responses only. They have not been exercised against a live model, because no
  API key was available during development.

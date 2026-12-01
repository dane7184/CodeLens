import type { AnalysisDetail, Issue } from "@/lib/api/types";

export function issue(overrides: Partial<Issue> = {}): Issue {
  return {
    id: "issue-1",
    title: "Potential SQL injection",
    category: "SECURITY",
    severity: "CRITICAL",
    confidence: 0.95,
    startLine: 4,
    endLine: 5,
    description: "The query is built by concatenating the name.",
    rootCause: "String concatenation places the value inside the SQL text.",
    impact: "A caller can read other users' data.",
    suggestedFix: "Use a prepared statement and bind the name.",
    correctedCode: 'String sql = "SELECT * FROM users WHERE name = ?";',
    sourceType: "AI",
    tool: null,
    ruleId: null,
    ...overrides,
  };
}

export function analysis(overrides: Partial<AnalysisDetail> = {}): AnalysisDetail {
  const issues = overrides.issues ?? [
    issue(),
    issue({
      id: "issue-2",
      title: "No eval",
      category: "SECURITY",
      severity: "HIGH",
      confidence: null,
      startLine: null,
      endLine: null,
      description: "eval can be harmful.",
      rootCause: null,
      impact: null,
      suggestedFix: null,
      correctedCode: null,
      sourceType: "STATIC",
      tool: "eslint",
      ruleId: "no-eval",
    }),
    issue({
      id: "issue-3",
      title: "Hardcoded secret",
      severity: "LOW",
      confidence: 0.4,
      startLine: 1,
      endLine: 1,
      sourceType: "MERGED",
      tool: "semgrep",
      ruleId: "codelens.js.hardcoded-secret",
    }),
  ];
  const severityCounts = { CRITICAL: 0, HIGH: 0, MEDIUM: 0, LOW: 0, INFO: 0 };
  for (const item of issues) severityCounts[item.severity] += 1;

  return {
    id: "analysis-1",
    title: "UserRepository.java",
    language: "JAVA",
    mode: "FULL",
    depth: "STANDARD",
    status: "COMPLETED",
    stage: "DONE",
    sourceCode: "class UserRepository {}\n",
    summary: "Looks up a user by name.",
    explanation: {
      purpose: "Fetch one user record.",
      executionFlow: [
        { step: 1, description: "Builds the SQL string." },
        { step: 2, description: "Runs the query." },
      ],
      components: [{ name: "findUser", description: "Runs the lookup." }],
      recommendations: ["Add tests for the lookup."],
      warnings: [],
    },
    issues,
    severityCounts,
    correctedCode: "class UserRepository { /* fixed */ }\n",
    llmProvider: "anthropic",
    llmModel: "claude-opus-5-5",
    demoProvider: false,
    staticTools: ["semgrep"],
    errorMessage: null,
    createdAt: "2026-01-05T10:00:00Z",
    completedAt: "2026-01-05T10:00:30Z",
    ...overrides,
  };
}

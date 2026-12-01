import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";

import { AnalysisResults } from "@/components/analysis/results/analysis-results";
import { analysis, issue } from "@/test/fixtures";

// The Monaco editor needs a real browser, so the diff is replaced by a marker.
vi.mock("@/components/analysis/code-editor", () => ({
  CodeDiff: ({ original, modified }: { original: string; modified: string }) => (
    <div data-testid="code-diff" data-original={original} data-modified={modified} />
  ),
  CodeEditor: () => <div data-testid="code-editor" />,
}));

async function openTab(name: RegExp) {
  await userEvent.click(screen.getByRole("tab", { name }));
}

describe("AnalysisResults", () => {
  it("shows the five result tabs with issue and fix counts", () => {
    render(<AnalysisResults analysis={analysis()} />);

    expect(screen.getByRole("tab", { name: /overview/i })).toBeInTheDocument();
    expect(screen.getByRole("tab", { name: /code explanation/i })).toBeInTheDocument();
    expect(screen.getByRole("tab", { name: /detected issues\s*3/i })).toBeInTheDocument();
    // Only two of the three issues carry a suggested fix.
    expect(screen.getByRole("tab", { name: /suggested fixes\s*2/i })).toBeInTheDocument();
    expect(screen.getByRole("tab", { name: /corrected code/i })).toBeInTheDocument();
  });

  it("summarizes the analysis in the overview", () => {
    render(<AnalysisResults analysis={analysis()} />);

    expect(screen.getByText("Looks up a user by name.")).toBeInTheDocument();
    expect(screen.getByRole("heading", { name: "3 potential issues" })).toBeInTheDocument();
    expect(screen.getByText("Builds the SQL string.")).toBeInTheDocument();
    expect(screen.getByText("findUser")).toBeInTheDocument();
    expect(screen.getByText("anthropic · claude-opus-5-5")).toBeInTheDocument();
    expect(screen.getByText("semgrep")).toBeInTheDocument();
  });

  it("describes findings as potential issues, not confirmed bugs", () => {
    render(<AnalysisResults analysis={analysis()} />);

    expect(screen.getByText(/potential issues from automated analysis, not confirmed bugs/i)).toBeInTheDocument();
  });

  it("renders every field of a detected issue", async () => {
    render(<AnalysisResults analysis={analysis()} />);
    await openTab(/detected issues/i);

    const card = screen.getByRole("heading", { name: "Potential SQL injection" }).closest("article") as HTMLElement;
    const scoped = within(card);
    expect(scoped.getByText("Critical")).toBeInTheDocument();
    expect(scoped.getByText("Security")).toBeInTheDocument();
    expect(scoped.getByText("Confidence 95%")).toBeInTheDocument();
    expect(scoped.getByText("Lines 4–5")).toBeInTheDocument();
    expect(scoped.getByText("The query is built by concatenating the name.")).toBeInTheDocument();
    // The first card starts expanded.
    expect(scoped.getByText("Why it happens")).toBeInTheDocument();
    expect(scoped.getByText("String concatenation places the value inside the SQL text.")).toBeInTheDocument();
    expect(scoped.getByText("Potential impact")).toBeInTheDocument();
    expect(scoped.getByText("A caller can read other users' data.")).toBeInTheDocument();
    expect(scoped.getByText("Use a prepared statement and bind the name.")).toBeInTheDocument();
    expect(scoped.getByText('String sql = "SELECT * FROM users WHERE name = ?";')).toBeInTheDocument();
  });

  it("keeps AI, static and merged findings distinguishable", async () => {
    render(<AnalysisResults analysis={analysis()} />);
    await openTab(/detected issues/i);

    const ai = screen.getByRole("heading", { name: "Potential SQL injection" }).closest("article") as HTMLElement;
    const staticOnly = screen.getByRole("heading", { name: "No eval" }).closest("article") as HTMLElement;
    const merged = screen.getByRole("heading", { name: "Hardcoded secret" }).closest("article") as HTMLElement;

    expect(within(ai).getByTitle("Reported by the AI model")).toBeInTheDocument();
    expect(within(staticOnly).getByTitle("Reported by eslint, a rule-based tool")).toBeInTheDocument();
    expect(within(merged).getByTitle("Reported by both the AI model and semgrep")).toHaveTextContent("AI + semgrep");
  });

  it("does not invent a location or a confidence that was not reported", async () => {
    render(<AnalysisResults analysis={analysis()} />);
    await openTab(/detected issues/i);

    const staticOnly = screen.getByRole("heading", { name: "No eval" }).closest("article") as HTMLElement;
    expect(within(staticOnly).getByText("Location not established")).toBeInTheDocument();
    expect(within(staticOnly).getByText("Rule match")).toBeInTheDocument();
    expect(within(staticOnly).queryByText(/confidence \d/i)).not.toBeInTheDocument();
  });

  it("filters issues by severity", async () => {
    render(<AnalysisResults analysis={analysis()} />);
    await openTab(/detected issues/i);

    expect(screen.getByText("Showing 3 of 3 potential issues")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: /critical/i, pressed: true }));

    expect(screen.getByText("Showing 2 of 3 potential issues")).toBeInTheDocument();
    expect(screen.queryByRole("heading", { name: "Potential SQL injection" })).not.toBeInTheDocument();
    expect(screen.getByRole("heading", { name: "No eval" })).toBeInTheDocument();
  });

  it("reveals the affected lines when a location is clicked", async () => {
    const onShowLines = vi.fn();
    render(<AnalysisResults analysis={analysis()} onShowLines={onShowLines} />);
    await openTab(/detected issues/i);

    await userEvent.click(screen.getByRole("button", { name: "Lines 4–5" }));

    expect(onShowLines).toHaveBeenCalledWith(4, 5);
  });

  it("lists only issues that have a fix under suggested fixes", async () => {
    render(<AnalysisResults analysis={analysis()} />);
    await openTab(/suggested fixes/i);

    expect(screen.getByText(/nothing here has been applied to your code or executed/i)).toBeInTheDocument();
    expect(screen.getByRole("heading", { name: "Potential SQL injection" })).toBeInTheDocument();
    expect(screen.getByRole("heading", { name: "Hardcoded secret" })).toBeInTheDocument();
    expect(screen.queryByRole("heading", { name: "No eval" })).not.toBeInTheDocument();
  });

  it("compares the original with the suggestion and offers a copy, never an overwrite", async () => {
    render(<AnalysisResults analysis={analysis()} />);
    await openTab(/corrected code/i);

    const diff = screen.getByTestId("code-diff");
    expect(diff).toHaveAttribute("data-original", "class UserRepository {}\n");
    expect(diff).toHaveAttribute("data-modified", "class UserRepository { /* fixed */ }\n");
    expect(screen.getByText(/your original code is unchanged/i)).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /copy corrected code/i })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /apply|replace|overwrite/i })).not.toBeInTheDocument();
    expect(screen.getByRole("heading", { name: "What changed and why" })).toBeInTheDocument();
  });

  it("copies the corrected code to the clipboard", async () => {
    const user = userEvent.setup();
    render(<AnalysisResults analysis={analysis()} />);
    await user.click(screen.getByRole("tab", { name: /corrected code/i }));

    await user.click(screen.getByRole("button", { name: /copy corrected code/i }));

    await expect(navigator.clipboard.readText()).resolves.toBe("class UserRepository { /* fixed */ }\n");
    expect(screen.getByRole("button", { name: /copied/i })).toBeInTheDocument();
  });

  it("explains why there is no corrected version", async () => {
    render(<AnalysisResults analysis={analysis({ correctedCode: null })} />);
    await openTab(/corrected code/i);

    expect(screen.getByRole("heading", { name: "No corrected version available" })).toBeInTheDocument();
    expect(screen.queryByTestId("code-diff")).not.toBeInTheDocument();
  });

  it("shows an empty state that does not promise the code is defect-free", async () => {
    render(<AnalysisResults analysis={analysis({ issues: [], correctedCode: null })} />);
    await openTab(/detected issues/i);

    expect(screen.getByRole("heading", { name: "No potential issues reported" })).toBeInTheDocument();
    expect(screen.getByText(/this is not a guarantee/i)).toBeInTheDocument();
  });

  it("explains that explain mode does not look for issues", async () => {
    render(<AnalysisResults analysis={analysis({ mode: "EXPLAIN", issues: [], correctedCode: null })} />);
    await openTab(/detected issues/i);

    expect(screen.getByRole("heading", { name: "Issue detection was not requested" })).toBeInTheDocument();
  });

  it("labels demo output and shows pipeline warnings", () => {
    render(
      <AnalysisResults
        analysis={analysis({
          demoProvider: true,
          llmProvider: "demo",
          explanation: { ...analysis().explanation, warnings: ["This code looks like Python, but it was analyzed as Java."] },
        })}
      />,
    );

    expect(screen.getByText("Demo analyzer output")).toBeInTheDocument();
    expect(screen.getByText("Demo analyzer (pattern rules)")).toBeInTheDocument();
    expect(screen.getByText("This code looks like Python, but it was analyzed as Java.")).toBeInTheDocument();
  });

  it("renders text from the analysis as text, not markup", async () => {
    const hostile = issue({ title: "<img src=x onerror=alert(1)>", description: "<script>alert(1)</script>" });
    const { container } = render(<AnalysisResults analysis={analysis({ issues: [hostile] })} />);
    await openTab(/detected issues/i);

    expect(screen.getByRole("heading", { name: "<img src=x onerror=alert(1)>" })).toBeInTheDocument();
    expect(container.querySelector("img")).toBeNull();
    expect(container.querySelector("script")).toBeNull();
  });
});

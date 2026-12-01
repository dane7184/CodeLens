import { describe, expect, it } from "vitest";

import { safeNextPath } from "@/lib/auth/redirect";
import { MAX_SOURCE_CHARS, MAX_UPLOAD_BYTES } from "@/lib/constants";
import { analysisRequestSchema, checkUpload, languageForFileName } from "@/lib/schemas/analysis";
import { loginSchema, registerSchema } from "@/lib/schemas/auth";

const validRequest = { sourceCode: "x = 1", language: "PYTHON", mode: "FULL", depth: "STANDARD" };

function firstMessage(result: { success: boolean; error?: { issues: { message: string }[] } }) {
  return result.success ? null : result.error?.issues[0]?.message;
}

describe("analysisRequestSchema", () => {
  it("accepts a complete request", () => {
    expect(analysisRequestSchema.safeParse(validRequest).success).toBe(true);
  });

  it("rejects empty and whitespace-only code", () => {
    for (const sourceCode of ["", "   \n\t "]) {
      const result = analysisRequestSchema.safeParse({ ...validRequest, sourceCode });
      expect(firstMessage(result)).toBe("Enter some code to analyze.");
    }
  });

  it("enforces the same size limit as the server", () => {
    const atLimit = analysisRequestSchema.safeParse({ ...validRequest, sourceCode: "x".repeat(MAX_SOURCE_CHARS) });
    const overLimit = analysisRequestSchema.safeParse({ ...validRequest, sourceCode: "x".repeat(MAX_SOURCE_CHARS + 1) });

    expect(atLimit.success).toBe(true);
    expect(firstMessage(overLimit)).toContain("too long");
  });

  it("rejects unsupported languages, modes and depths", () => {
    expect(analysisRequestSchema.safeParse({ ...validRequest, language: "COBOL" }).success).toBe(false);
    expect(analysisRequestSchema.safeParse({ ...validRequest, mode: "EVERYTHING" }).success).toBe(false);
    expect(analysisRequestSchema.safeParse({ ...validRequest, depth: "BOTTOMLESS" }).success).toBe(false);
  });

  it("limits the title length", () => {
    expect(analysisRequestSchema.safeParse({ ...validRequest, title: "a".repeat(121) }).success).toBe(false);
    expect(analysisRequestSchema.safeParse({ ...validRequest, title: "notes.py" }).success).toBe(true);
  });
});

describe("file upload checks", () => {
  it("maps file extensions to languages", () => {
    expect(languageForFileName("Main.java")).toBe("JAVA");
    expect(languageForFileName("app.TSX")).toBe("TYPESCRIPT");
    expect(languageForFileName("index.mjs")).toBe("JAVASCRIPT");
    expect(languageForFileName("etl.py")).toBe("PYTHON");
    expect(languageForFileName("schema.sql")).toBe("SQL");
    expect(languageForFileName("archive.zip")).toBeNull();
    expect(languageForFileName("java")).toBeNull();
  });

  it("accepts a supported source file", () => {
    expect(checkUpload({ name: "Main.java", size: 2_000 })).toEqual({ ok: true, language: "JAVA" });
  });

  it("rejects unsupported, empty and oversized files with a reason", () => {
    expect(checkUpload({ name: "photo.png", size: 10 })).toMatchObject({ ok: false });
    expect(checkUpload({ name: "run.exe", size: 10 })).toMatchObject({
      ok: false,
      message: expect.stringContaining("Unsupported file type"),
    });
    expect(checkUpload({ name: "empty.py", size: 0 })).toEqual({ ok: false, message: "The file is empty." });
    expect(checkUpload({ name: "big.py", size: MAX_UPLOAD_BYTES + 1 })).toMatchObject({
      ok: false,
      message: expect.stringContaining("too large"),
    });
  });
});

describe("auth schemas", () => {
  it("validates sign-in input", () => {
    expect(loginSchema.safeParse({ email: "dev@example.com", password: "secret" }).success).toBe(true);
    expect(firstMessage(loginSchema.safeParse({ email: "", password: "x" }))).toBe("Email is required.");
    expect(firstMessage(loginSchema.safeParse({ email: "nope", password: "x" }))).toBe("Enter a valid email address.");
    expect(firstMessage(loginSchema.safeParse({ email: "dev@example.com", password: "" }))).toBe("Password is required.");
  });

  it("validates registration input like the server does", () => {
    const valid = { email: "dev@example.com", username: "dev_1", password: "correct-horse" };
    expect(registerSchema.safeParse(valid).success).toBe(true);
    expect(registerSchema.safeParse({ ...valid, username: "ab" }).success).toBe(false);
    expect(registerSchema.safeParse({ ...valid, username: "has space" }).success).toBe(false);
    expect(registerSchema.safeParse({ ...valid, password: "short" }).success).toBe(false);
    expect(registerSchema.safeParse({ ...valid, password: "x".repeat(73) }).success).toBe(false);
  });

  it("trims the email before validating", () => {
    const parsed = loginSchema.parse({ email: "  dev@example.com ", password: "secret" });
    expect(parsed.email).toBe("dev@example.com");
  });
});

describe("safeNextPath", () => {
  it("returns a same-origin path from the query string", () => {
    expect(safeNextPath("?next=%2Fhistory")).toBe("/history");
    expect(safeNextPath("?next=/analyses/123")).toBe("/analyses/123");
  });

  it("falls back for missing, external or malformed targets", () => {
    expect(safeNextPath("")).toBe("/dashboard");
    expect(safeNextPath("?next=https://evil.example")).toBe("/dashboard");
    expect(safeNextPath("?next=//evil.example")).toBe("/dashboard");
    expect(safeNextPath("?next=/\\evil.example")).toBe("/dashboard");
    expect(safeNextPath("?next=javascript:alert(1)", "/analyze")).toBe("/analyze");
  });
});

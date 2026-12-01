import { z } from "zod";

import {
  ANALYSIS_DEPTHS,
  ANALYSIS_MODES,
  LANGUAGES,
  LANGUAGE_META,
  MAX_SOURCE_CHARS,
  MAX_UPLOAD_BYTES,
  type Language,
} from "@/lib/constants";

export const analysisRequestSchema = z.object({
  sourceCode: z
    .string()
    .refine((value) => value.trim().length > 0, "Enter some code to analyze.")
    .refine(
      (value) => value.length <= MAX_SOURCE_CHARS,
      `The code is too long. The limit is ${MAX_SOURCE_CHARS.toLocaleString("en-US")} characters.`,
    ),
  language: z.enum(LANGUAGES, "Select a programming language."),
  mode: z.enum(ANALYSIS_MODES, "Select an analysis mode."),
  depth: z.enum(ANALYSIS_DEPTHS, "Select an analysis depth."),
  title: z.string().trim().max(120, "The title must be at most 120 characters.").optional(),
});

export type AnalysisRequestValues = z.infer<typeof analysisRequestSchema>;

export const ACCEPTED_EXTENSIONS = LANGUAGES.flatMap((language) => LANGUAGE_META[language].extensions);

export function languageForFileName(fileName: string): Language | null {
  const lower = fileName.toLowerCase();
  return (
    LANGUAGES.find((language) =>
      LANGUAGE_META[language].extensions.some((extension) => lower.endsWith(extension)),
    ) ?? null
  );
}

export type UploadCheck =
  | { ok: true; language: Language }
  | { ok: false; message: string };

/** Checks a file before it is read: by extension and size, never by executing anything. */
export function checkUpload(file: { name: string; size: number }): UploadCheck {
  const language = languageForFileName(file.name);
  if (!language) {
    return {
      ok: false,
      message: `Unsupported file type. Upload one of: ${ACCEPTED_EXTENSIONS.join(", ")}.`,
    };
  }
  if (file.size === 0) {
    return { ok: false, message: "The file is empty." };
  }
  if (file.size > MAX_UPLOAD_BYTES) {
    return {
      ok: false,
      message: `The file is too large. The limit is ${Math.round(MAX_UPLOAD_BYTES / 1024)} KB.`,
    };
  }
  return { ok: true, language };
}

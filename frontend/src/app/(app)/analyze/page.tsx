import type { Metadata } from "next";

import { Workspace } from "@/components/analysis/workspace";

export const metadata: Metadata = { title: "Analyze" };

// The app shell renders this page only after the session is confirmed in the
// browser, so it is absent from the prerender and cannot be validated.
export const instant = false;

export default function AnalyzePage() {
  return <Workspace />;
}

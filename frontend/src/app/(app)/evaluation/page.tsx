import type { Metadata } from "next";

import { EvaluationView } from "@/components/evaluation/evaluation-view";

export const metadata: Metadata = { title: "Evaluation" };

// The app shell renders this page only after the session is confirmed in the
// browser, so it is absent from the prerender and cannot be validated.
export const instant = false;

export default function EvaluationPage() {
  return <EvaluationView />;
}

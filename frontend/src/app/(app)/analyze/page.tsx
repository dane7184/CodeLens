import type { Metadata } from "next";

import { Workspace } from "@/components/analysis/workspace";

export const metadata: Metadata = { title: "Analyze" };

export default function AnalyzePage() {
  return <Workspace />;
}

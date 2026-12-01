import type { Metadata } from "next";
import { Suspense } from "react";

import { AnalysisDetail, AnalysisDetailSkeleton } from "@/components/analysis/analysis-detail";

export const metadata: Metadata = { title: "Analysis" };

// The app shell renders this page only after the session is confirmed in the
// browser, so it is absent from the prerender and cannot be validated.
export const instant = false;

export default function AnalysisPage({ params }: { params: Promise<{ id: string }> }) {
  // The id is only known at request time, so the reader sits in a Suspense boundary.
  return (
    <Suspense fallback={<AnalysisDetailSkeleton />}>
      <AnalysisDetail params={params} />
    </Suspense>
  );
}

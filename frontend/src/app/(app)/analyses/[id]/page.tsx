import type { Metadata } from "next";
import { Suspense } from "react";

import { AnalysisDetail, AnalysisDetailSkeleton } from "@/components/analysis/analysis-detail";

export const metadata: Metadata = { title: "Analysis" };

export default function AnalysisPage({ params }: { params: Promise<{ id: string }> }) {
  // The id is only known at request time, so the reader sits in a Suspense boundary.
  return (
    <Suspense fallback={<AnalysisDetailSkeleton />}>
      <AnalysisDetail params={params} />
    </Suspense>
  );
}

import type { Metadata } from "next";

import { HistoryView } from "@/components/history/history-view";

export const metadata: Metadata = { title: "History" };

// The app shell renders this page only after the session is confirmed in the
// browser, so it is absent from the prerender and cannot be validated.
export const instant = false;

export default function HistoryPage() {
  return <HistoryView />;
}

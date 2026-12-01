import type { Metadata } from "next";

import { DashboardView } from "@/components/dashboard/dashboard-view";

export const metadata: Metadata = { title: "Dashboard" };

// The app shell renders this page only after the session is confirmed in the
// browser, so it is absent from the prerender and cannot be validated.
export const instant = false;

export default function DashboardPage() {
  return <DashboardView />;
}

import { Suspense } from "react";

import { AppShell, FullPageLoader } from "@/components/layout/app-shell";

export default function AppLayout({ children }: { children: React.ReactNode }) {
  // The shell reads the current path, which is only known at request time for
  // dynamic routes, so it renders inside a Suspense boundary.
  return (
    <Suspense fallback={<FullPageLoader label="Loading your workspace" />}>
      <AppShell>{children}</AppShell>
    </Suspense>
  );
}

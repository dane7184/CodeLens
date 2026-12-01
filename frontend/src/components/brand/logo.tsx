import { cn } from "@/lib/utils";

/** CodeLens mark: a lens focused on a pair of code brackets. */
export function LogoMark({ className }: { className?: string }) {
  return (
    <svg
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.9"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      className={cn("size-5 text-primary", className)}
    >
      <circle cx="10.5" cy="10.5" r="7.5" />
      <path d="m21 21-5.2-5.2" />
      <path d="m8.6 8.1-2.4 2.4 2.4 2.4" />
      <path d="m12.4 8.1 2.4 2.4-2.4 2.4" />
    </svg>
  );
}

export function Logo({ className }: { className?: string }) {
  return (
    <span className={cn("inline-flex items-center gap-2 font-semibold tracking-tight", className)}>
      <LogoMark />
      <span>CodeLens</span>
    </span>
  );
}

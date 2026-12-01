import {
  ArrowRight,
  BookOpenText,
  Bug,
  GitCompareArrows,
  History,
  ScanSearch,
  ShieldCheck,
} from "lucide-react";
import Link from "next/link";

import { Logo } from "@/components/brand/logo";
import { ExampleFinding } from "@/components/landing/example-finding";
import { buttonVariants } from "@/components/ui/button";
import { LANGUAGES, LANGUAGE_META } from "@/lib/constants";
import { cn } from "@/lib/utils";

const features = [
  {
    icon: BookOpenText,
    title: "Explanations you can follow",
    body: "A plain-language summary, the execution flow step by step, and what each function or class is responsible for.",
  },
  {
    icon: Bug,
    title: "Potential bugs, with reasons",
    body: "Each finding names the affected lines, why it happens and what it could cause, with a confidence score instead of a verdict.",
  },
  {
    icon: ShieldCheck,
    title: "Security review",
    body: "Injection, exposed secrets and unsafe APIs. Static-analysis results are shown alongside AI findings and labelled by source.",
  },
  {
    icon: GitCompareArrows,
    title: "Side-by-side fixes",
    body: "Compare your code with the suggested version, see what changed and why, and copy it when you are ready. Nothing is overwritten.",
  },
  {
    icon: History,
    title: "Searchable history",
    body: "Every analysis is saved to your account. Search, filter by language and date, and reopen any result.",
  },
  {
    icon: ScanSearch,
    title: "Measured, not assumed",
    body: "A fixed benchmark of known bugs reports detection rate, precision and F1, so you can see how the analyzer actually performs.",
  },
];

const steps = [
  {
    title: "Paste or upload code",
    body: "Drop in a file or paste a snippet, then pick the language, mode and depth.",
  },
  {
    title: "Static analysis runs first",
    body: "Rule-based tools scan the code without executing it. Their findings feed the next step.",
  },
  {
    title: "The model explains and reviews",
    body: "The model receives your code and the tool findings, and returns a structured, validated result.",
  },
  {
    title: "Review and compare",
    body: "Read the explanation, work through the issues, and compare the suggested fix with your original.",
  },
];

export default function LandingPage() {
  return (
    <div className="flex min-h-full flex-col">
      <header className="sticky top-0 z-40 border-b bg-background/85 backdrop-blur">
        <div className="mx-auto flex h-14 w-full max-w-6xl items-center justify-between px-4 sm:px-6">
          <Link href="/" aria-label="CodeLens home">
            <Logo />
          </Link>
          <nav className="flex items-center gap-1.5" aria-label="Primary">
            <Link
              href="#features"
              className={cn(buttonVariants({ variant: "ghost", size: "sm" }), "hidden sm:inline-flex")}
            >
              Features
            </Link>
            <Link
              href="#how-it-works"
              className={cn(buttonVariants({ variant: "ghost", size: "sm" }), "hidden sm:inline-flex")}
            >
              How it works
            </Link>
            <Link href="/login" className={buttonVariants({ variant: "ghost", size: "sm" })}>
              Sign in
            </Link>
            <Link href="/register" className={buttonVariants({ size: "sm" })}>
              Get started
            </Link>
          </nav>
        </div>
      </header>

      <main className="flex-1">
        <section className="mx-auto grid w-full max-w-6xl items-center gap-12 px-4 py-16 sm:px-6 lg:grid-cols-[1fr_1.05fr] lg:py-24">
          <div>
            <p className="font-mono text-xs tracking-wider text-primary uppercase">
              AI code explainer and bug detector
            </p>
            <h1 className="mt-4 text-4xl leading-[1.1] font-semibold tracking-tight text-balance sm:text-5xl">
              Read unfamiliar code like you wrote it.
            </h1>
            <p className="mt-5 max-w-xl text-base leading-relaxed text-muted-foreground sm:text-lg">
              CodeLens explains what a piece of code does, points out potential bugs and
              vulnerabilities with the lines they affect, and shows a suggested fix next to
              your original.
            </p>
            <div className="mt-8 flex flex-wrap items-center gap-3">
              <Link href="/analyze" className={cn(buttonVariants({ size: "lg" }), "h-10 px-4")}>
                Analyze your code
                <ArrowRight data-icon="inline-end" aria-hidden="true" />
              </Link>
              <Link
                href="#how-it-works"
                className={cn(buttonVariants({ variant: "outline", size: "lg" }), "h-10 px-4")}
              >
                See how it works
              </Link>
            </div>
            <p className="mt-5 text-sm text-muted-foreground">
              Your code is analyzed as text. It is never executed.
            </p>
          </div>

          <ExampleFinding />
        </section>

        <section id="features" className="border-t">
          <div className="mx-auto w-full max-w-6xl px-4 py-16 sm:px-6 lg:py-20">
            <h2 className="text-2xl font-semibold tracking-tight sm:text-3xl">
              Built for reviewing code, not chatting about it
            </h2>
            <p className="mt-3 max-w-2xl text-muted-foreground">
              Results come back in a fixed structure, so every analysis reads the same way.
            </p>
            <ul className="mt-10 grid gap-px overflow-hidden rounded-xl border bg-border sm:grid-cols-2 lg:grid-cols-3">
              {features.map(({ icon: Icon, title, body }) => (
                <li key={title} className="bg-card p-6">
                  <Icon className="size-5 text-primary" aria-hidden="true" />
                  <h3 className="mt-4 font-medium">{title}</h3>
                  <p className="mt-2 text-sm leading-relaxed text-muted-foreground">{body}</p>
                </li>
              ))}
            </ul>
          </div>
        </section>

        <section id="how-it-works" className="border-t">
          <div className="mx-auto w-full max-w-6xl px-4 py-16 sm:px-6 lg:py-20">
            <h2 className="text-2xl font-semibold tracking-tight sm:text-3xl">How it works</h2>
            <ol className="mt-10 grid gap-8 sm:grid-cols-2 lg:grid-cols-4">
              {steps.map((step, index) => (
                <li key={step.title} className="border-t pt-5">
                  <span className="font-mono text-sm text-primary">
                    {String(index + 1).padStart(2, "0")}
                  </span>
                  <h3 className="mt-2 font-medium">{step.title}</h3>
                  <p className="mt-2 text-sm leading-relaxed text-muted-foreground">{step.body}</p>
                </li>
              ))}
            </ol>
          </div>
        </section>

        <section id="languages" className="border-t">
          <div className="mx-auto flex w-full max-w-6xl flex-col gap-6 px-4 py-14 sm:px-6 lg:flex-row lg:items-center lg:justify-between">
            <div>
              <h2 className="text-xl font-semibold tracking-tight">Supported languages</h2>
              <p className="mt-2 text-sm text-muted-foreground">
                More analyzers can be plugged in without changing the analysis pipeline.
              </p>
            </div>
            <ul className="flex flex-wrap gap-2">
              {LANGUAGES.map((language) => (
                <li
                  key={language}
                  className="rounded-md border bg-card px-3.5 py-2 font-mono text-sm"
                >
                  {LANGUAGE_META[language].label}
                </li>
              ))}
            </ul>
          </div>
        </section>

        <section className="border-t">
          <div className="mx-auto flex w-full max-w-6xl flex-col items-start gap-5 px-4 py-16 sm:px-6">
            <h2 className="text-2xl font-semibold tracking-tight">
              Start with the code that is confusing you today.
            </h2>
            <Link href="/analyze" className={cn(buttonVariants({ size: "lg" }), "h-10 px-4")}>
              Analyze your code
              <ArrowRight data-icon="inline-end" aria-hidden="true" />
            </Link>
          </div>
        </section>
      </main>

      <footer className="border-t">
        <div className="mx-auto flex w-full max-w-6xl flex-col gap-3 px-4 py-8 text-sm text-muted-foreground sm:flex-row sm:items-center sm:justify-between sm:px-6">
          <Logo className="text-foreground" />
          <p>
            Findings are potential issues identified by automated analysis. Review them before
            acting.
          </p>
        </div>
      </footer>
    </div>
  );
}

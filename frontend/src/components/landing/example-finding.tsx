import { ShieldAlert } from "lucide-react";

const lines = [
  { n: 12, code: "public User findUser(String name) {" },
  { n: 13, code: '  String sql = "SELECT * FROM users WHERE name = \'"', flagged: true },
  { n: 14, code: "      + name + \"'\";", flagged: true },
  { n: 15, code: "  return jdbc.queryForObject(sql, mapper);" },
  { n: 16, code: "}" },
];

/**
 * Static illustration of what a finding looks like in the product. It is
 * labelled as an example so it is never mistaken for live output.
 */
export function ExampleFinding() {
  return (
    <figure className="overflow-hidden rounded-xl border bg-card shadow-2xl shadow-black/40">
      <div className="flex items-center justify-between border-b px-4 py-2.5">
        <span className="font-mono text-xs text-muted-foreground">UserRepository.java</span>
        <span className="rounded border px-1.5 py-0.5 text-[11px] text-muted-foreground">
          Example output
        </span>
      </div>

      <pre className="overflow-x-auto py-3 font-mono text-[13px] leading-6">
        {lines.map((line) => (
          <div
            key={line.n}
            className={
              line.flagged
                ? "border-l-2 border-severity-critical bg-severity-critical/10 pr-4 pl-3.5"
                : "border-l-2 border-transparent pr-4 pl-3.5"
            }
          >
            <span className="mr-4 inline-block w-5 text-right text-muted-foreground/60 select-none">
              {line.n}
            </span>
            <span className="text-foreground/90">{line.code}</span>
          </div>
        ))}
      </pre>

      <figcaption className="border-t bg-background/40 p-4">
        <div className="flex flex-wrap items-center gap-2">
          <ShieldAlert className="size-4 text-severity-critical" aria-hidden="true" />
          <span className="text-sm font-medium">Potential SQL injection</span>
          <span className="rounded-full bg-severity-critical/15 px-2 py-0.5 text-[11px] font-medium text-severity-critical">
            Critical
          </span>
          <span className="rounded-full border px-2 py-0.5 text-[11px] text-muted-foreground">
            Lines 13–14
          </span>
          <span className="rounded-full border px-2 py-0.5 text-[11px] text-muted-foreground">
            Confidence 95%
          </span>
        </div>
        <p className="mt-2 text-sm leading-relaxed text-muted-foreground">
          The query is built by concatenating <code className="text-foreground/90">name</code>{" "}
          into the SQL string, so a caller can change the statement. Bind it as a parameter
          instead.
        </p>
        <pre className="mt-3 overflow-x-auto rounded-md border bg-background/60 p-3 font-mono text-[12.5px] leading-5 text-success">
          {`String sql = "SELECT * FROM users WHERE name = ?";
return jdbc.queryForObject(sql, mapper, name);`}
        </pre>
      </figcaption>
    </figure>
  );
}

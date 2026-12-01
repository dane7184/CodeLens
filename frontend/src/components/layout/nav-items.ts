import { ChartNoAxesColumn, FlaskConical, History, ScanSearch, type LucideIcon } from "lucide-react";

export interface NavItem {
  href: string;
  label: string;
  icon: LucideIcon;
  /** Additional path prefixes that should highlight this item. */
  match?: string[];
}

export const NAV_ITEMS: NavItem[] = [
  { href: "/dashboard", label: "Dashboard", icon: ChartNoAxesColumn },
  { href: "/analyze", label: "Analyze", icon: ScanSearch },
  { href: "/history", label: "History", icon: History, match: ["/analyses"] },
  { href: "/evaluation", label: "Evaluation", icon: FlaskConical },
];

export function isActive(item: NavItem, pathname: string) {
  return [item.href, ...(item.match ?? [])].some(
    (prefix) => pathname === prefix || pathname.startsWith(`${prefix}/`),
  );
}

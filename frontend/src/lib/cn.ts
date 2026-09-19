/**
 * Joins class names, keeping only non-empty strings.
 *
 * Accepts `unknown` deliberately. The common idiom `someValue && 'a-class'`
 * evaluates to `someValue` when it is falsy -- and for a ReactNode that can be
 * `0`, `0n` or `''`, which would otherwise end up rendered as a class name.
 * Filtering to truthy strings makes that whole category of bug impossible.
 *
 * Small on purpose. A full clsx + tailwind-merge setup is not needed while the
 * primitives control their own variants; if class conflicts start appearing we
 * add tailwind-merge then, not speculatively now.
 */
export function cn(...classes: unknown[]): string {
  return classes.filter((c): c is string => typeof c === 'string' && c.length > 0).join(' ')
}

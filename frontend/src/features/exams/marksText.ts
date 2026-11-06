import type { ResultOutcome } from '@/api/types'

/**
 * Marks as a teacher writes them (owner, 2026-11-06): "93", "93.5", never "93.00". The server keeps two
 * decimals; only the words on the page change.
 */
export function marks(value: string | null | undefined): string {
  if (value == null || value === '') return '—'
  const n = Number(value)
  if (!Number.isFinite(n)) return value
  return String(Math.round(n * 100) / 100)
}

/** "9 of 9 passed", or "7 passed, 1 failed, 1 incomplete (of 9)": only the parts that are not zero. */
export function outcomeCounts(rows: { outcome: ResultOutcome }[]): string {
  const count = (o: ResultOutcome) => rows.filter((r) => r.outcome === o).length
  const parts = [`${count('PASS')} passed`]
  if (count('FAIL') > 0) parts.push(`${count('FAIL')} failed`)
  if (count('INCOMPLETE') > 0) parts.push(`${count('INCOMPLETE')} incomplete`)
  if (count('NO_MARKS') > 0) parts.push(`${count('NO_MARKS')} with no marks`)
  return parts.length === 1 ? `${count('PASS')} of ${rows.length} passed` : `${parts.join(', ')} (of ${rows.length})`
}

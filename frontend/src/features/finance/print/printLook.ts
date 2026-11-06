import type { Letterhead } from '@/api/types'
import { showDateTime } from '@/lib/dates'

/**
 * The one look of every printout (owner, 2026-11-06): the same font, the same tables, the same numbers line
 * and the same "Printed on … by …", for the print pages and the report and list printouts alike.
 */

export const PRINT_FONT = "'Noto Sans', 'Segoe UI', Arial, sans-serif"

/** How faint the watermark is: easy to read over, still visible on a black-and-white printer. */
export const WATERMARK_OPACITY = 0.12

/** Tables on paper, under a `.print-doc` (print pages) or the whole body (table printouts). */
export function printTableCss(scope: string): string {
  return `
  ${scope} { font-family: ${PRINT_FONT}; color: #111; }
  ${scope} table { border-collapse: collapse; }
  ${scope} th { font-weight: 600; }
  ${scope} thead { display: table-header-group; }
  ${scope} tr { page-break-inside: avoid; break-inside: avoid; }
  @media print { ${scope} { -webkit-print-color-adjust: exact; print-color-adjust: exact; } }`
}

/** "Affiliation No. 830123 · UDISE 29200100101", or empty when neither is set. */
export function numbersLine(school: Pick<Letterhead, 'affiliationNumber' | 'udiseCode'>): string {
  return [
    school.affiliationNumber ? `Affiliation No. ${school.affiliationNumber}` : null,
    school.udiseCode ? `UDISE ${school.udiseCode}` : null,
  ]
    .filter(Boolean)
    .join(' · ')
}

/** "Printed on 06-11-2026, 3:10 pm by Meena Rao". */
export function printedLine(at: Date, by?: string | null): string {
  const when = showDateTime(at.toISOString())
  return by ? `Printed on ${when} by ${by}` : `Printed on ${when}`
}

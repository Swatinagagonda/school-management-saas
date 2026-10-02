import type { ReportTable } from '@/api/types'
import type { ExportRequest } from '@/lib/tableExport'

/**
 * A report as it is on screen, ready for Excel or the print view.
 *
 * Money columns become numbers in Excel and rupees in print; counts stay
 * numbers; everything else is text. The cells are the server's strings, so the
 * export says exactly what the table says.
 */
export function reportExport(table: ReportTable, schoolName?: string): ExportRequest<string[]> {
  const applied = Object.entries(table.appliedParameters)
    .map(([name, value]) => `${name} ${value}`)
    .join(', ')
  const stamp = Object.values(table.appliedParameters).join('-').replace(/[^0-9A-Za-z-]+/g, '') || 'all'
  return {
    fileName: `${table.reportId}-${stamp}`,
    title: table.title,
    subtitle: [schoolName, applied].filter(Boolean).join(' · ') || undefined,
    columns: table.columns.map((column, index) => ({
      header: column.header,
      kind: column.money ? 'money' : column.align === 'RIGHT' ? 'number' : 'text',
      value: (row: string[]) => row[index],
    })),
    rows: table.rows,
    summary: table.summary,
  }
}

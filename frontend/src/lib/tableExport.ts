import type { Letterhead } from '@/api/types'
import { formatMoney } from '@/features/finance/money'
import { numbersLine, printedLine, printTableCss, PRINT_FONT, WATERMARK_OPACITY } from '@/features/finance/print/printLook'

/** What an exported column holds. Money stays an exact string until the last step. */
export type ExportKind = 'text' | 'number' | 'money'

export interface ExportColumn<T> {
  header: string
  kind?: ExportKind
  /** The plain value: text, a number, or an amount string such as "1250.00". */
  value: (row: T) => string | number | null | undefined
}

export interface ExportRequest<T> {
  /** File name without extension, e.g. "students-2026-09-29". */
  fileName: string
  /** Heading on the printed page. */
  title: string
  /** A line under it: the school, and the filters in force. */
  subtitle?: string
  columns: ExportColumn<T>[]
  rows: T[]
  /** Headline figures, printed above the table and listed under it in Excel. */
  summary?: { label: string; value: string }[]
  /**
   * The school's letterhead, for the printout (owner, 2026-11-06): the same as every print page, with the
   * watermark and "Printed on … by …". Without it the page prints as before.
   */
  letterhead?: PrintLetterhead
}

export interface PrintLetterhead {
  school: Letterhead
  /** The logo as a data: URL, or null. */
  logo: string | null
  printedBy: string | null
}

function plain<T>(column: ExportColumn<T>, row: T): string {
  const value = column.value(row)
  return value == null ? '' : String(value)
}

/** RFC 4180: quote fields holding a comma, quote or line break; double the quotes. */
function csvField(value: string): string {
  // A leading =, +, - or @ makes a spreadsheet run the cell as a formula.
  // Prefixing an apostrophe keeps a parent's name from becoming an attack.
  const safe = /^[=+\-@]/.test(value) && !/^-?\d/.test(value) ? `'${value}` : value
  return /[",\r\n]/.test(safe) ? `"${safe.replace(/"/g, '""')}"` : safe
}

export function toCsv<T>(columns: ExportColumn<T>[], rows: T[]): string {
  const lines = [columns.map((c) => csvField(c.header)).join(',')]
  for (const row of rows) {
    lines.push(columns.map((c) => csvField(plain(c, row))).join(','))
  }
  return lines.join('\r\n')
}

function download(blob: Blob, fileName: string) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  document.body.appendChild(link)
  link.click()
  link.remove()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

export function downloadCsv<T>(request: ExportRequest<T>) {
  // The byte-order mark tells Excel the file is UTF-8, so ₹ and names in
  // Hindi or Kannada open correctly instead of as mojibake.
  const blob = new Blob(['﻿', toCsv(request.columns, request.rows)], { type: 'text/csv;charset=utf-8' })
  download(blob, `${request.fileName}.csv`)
}

/**
 * A real .xlsx. The library is loaded only when someone exports, so it costs
 * nothing on every other page load.
 */
export async function downloadExcel<T>(request: ExportRequest<T>) {
  const { default: writeXlsxFile } = await import('write-excel-file/browser')
  const header = request.columns.map((c) => ({ value: c.header, fontWeight: 'bold' as const }))
  const body = request.rows.map((row) =>
    request.columns.map((c) => {
      const value = c.value(row)
      if (value == null || value === '') return null
      if (c.kind === 'money' || c.kind === 'number') {
        const number = Number(value)
        if (Number.isFinite(number)) {
          return { value: number, type: Number, format: c.kind === 'money' ? '#,##0.00' : undefined }
        }
      }
      return { value: String(value), type: String }
    }),
  )
  const summary = (request.summary ?? []).map((item) => [
    { value: item.label, fontWeight: 'bold' as const },
    { value: item.value, type: String },
  ])
  const sheet = summary.length > 0 ? [header, ...body, [null], ...summary] : [header, ...body]
  const blob = await writeXlsxFile(sheet as never, {
    columns: request.columns.map((c) => ({ width: Math.min(Math.max(c.header.length + 4, 12), 40) })),
  }).toBlob()
  download(blob, `${request.fileName}.xlsx`)
}

function escapeHtml(value: string): string {
  return value.replace(/[&<>"']/g, (ch) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[ch]!)
}

function letterheadHtml(lh: PrintLetterhead): string {
  const s = lh.school
  const lines = [[s.address, s.city].filter(Boolean).join(', '), [s.phone, s.email].filter(Boolean).join(' · '), numbersLine(s)]
    .filter(Boolean)
    .map((line) => `<p class="l">${escapeHtml(line)}</p>`)
    .join('')
  const logo = lh.logo ? `<img src="${lh.logo}" alt="">` : ''
  return `<div class="lh">${logo}<div><p class="n">${escapeHtml(s.name)}</p>${lines}</div></div>`
}

function watermarkHtml(lh: PrintLetterhead): string {
  return `<div class="wm" aria-hidden="true">${lh.logo ? `<img src="${lh.logo}" alt="">` : `<p>${escapeHtml(lh.school.name)}</p>`}</div>`
}

/** The printable page, as HTML. Exported for tests. */
export function printableHtml<T>(request: ExportRequest<T>): string {
  const head = request.columns
    .map((c) => `<th class="${c.kind && c.kind !== 'text' ? 'num' : ''}">${escapeHtml(c.header)}</th>`)
    .join('')
  const body = request.rows
    .map((row) => `<tr>${request.columns.map((c) => {
      const raw = c.value(row)
      const shown = c.kind === 'money' && raw != null && raw !== '' ? formatMoney(String(raw)) : plain(c, row)
      return `<td class="${c.kind && c.kind !== 'text' ? 'num' : ''}">${escapeHtml(shown)}</td>`
    }).join('')}</tr>`)
    .join('')
  const lh = request.letterhead
  const top = lh ? letterheadHtml(lh) : ''
  const mark = lh?.school.watermark ? watermarkHtml(lh) : ''
  const foot = lh
    ? `${request.rows.length} rows · ${escapeHtml(printedLine(new Date(), lh.printedBy))}`
    : `${request.rows.length} rows · printed ${escapeHtml(new Date().toLocaleString('en-IN'))}`
  return `<!doctype html><html><head><meta charset="utf-8"><title>${escapeHtml(request.title)}</title>
<style>
  @page { margin: 0; }
  body { font: 11px/1.4 ${lh ? PRINT_FONT : 'system-ui, sans-serif'}; color: #111; margin: 0; }
  .sheet { border: 14mm solid transparent; border-left-width: 12mm; border-right-width: 12mm; box-decoration-break: clone; -webkit-box-decoration-break: clone; }
  h1 { font-size: 16px; margin: 0 0 2px; } p { margin: 0 0 10px; color: #555; }
  table { width: 100%; border-collapse: collapse; }
  th, td { border-bottom: 1px solid #ddd; padding: 4px 6px; text-align: left; vertical-align: top; }
  th { background: #f3f4f6; font-weight: 600; } .num { text-align: right; white-space: nowrap; }
  .summary { color: #111; }
  thead { display: table-header-group; } tr { page-break-inside: avoid; }
  footer { margin-top: 8px; color: #777; }
  .lh { display: flex; align-items: center; gap: 10px; border-bottom: 1.5px solid #374151; padding-bottom: 6px; margin-bottom: 10px; }
  .lh img { width: 48px; height: 48px; object-fit: contain; } .lh .n { font-size: 16px; font-weight: 700; margin: 0; color: #111; }
  .lh .l { font-size: 10px; margin: 0; color: #444; }
  .wm { position: fixed; inset: 0; display: flex; align-items: center; justify-content: center; opacity: ${WATERMARK_OPACITY}; pointer-events: none; z-index: 0; }
  .wm img { width: 55vmin; filter: grayscale(1); } .wm p { font-size: 56px; font-weight: 700; transform: rotate(-35deg); color: #000; text-align: center; }
  ${lh ? printTableCss('body') : ''}
</style></head><body><div class="sheet">
${mark}${top}<h1>${escapeHtml(request.title)}</h1>${request.subtitle ? `<p>${escapeHtml(request.subtitle)}</p>` : ''}${
  request.summary?.length
    ? `<p class="summary">${request.summary.map((s) => `<b>${escapeHtml(s.label)}:</b> ${escapeHtml(s.value)}`).join(' &middot; ')}</p>`
    : ''
}
<table><thead><tr>${head}</tr></thead><tbody>${body}</tbody></table>
<footer>${foot}</footer>
</div></body></html>`
}

/**
 * Opens the browser's print dialog on a clean page holding just the table.
 * "Save as PDF" in that dialog is how a PDF is made: it needs no library and
 * gives the same layout as paper.
 */
export function printTable<T>(request: ExportRequest<T>) {
  const frame = document.createElement('iframe')
  frame.setAttribute('aria-hidden', 'true')
  frame.style.cssText = 'position:fixed;right:0;bottom:0;width:0;height:0;border:0'
  document.body.appendChild(frame)
  const doc = frame.contentDocument
  if (!doc || !frame.contentWindow) {
    frame.remove()
    return
  }
  doc.open()
  doc.write(printableHtml(request))
  doc.close()
  frame.contentWindow.focus()
  frame.contentWindow.print()
  setTimeout(() => frame.remove(), 60_000)
}

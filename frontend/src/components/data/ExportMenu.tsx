import { Download, FileSpreadsheet, FileText, Printer } from 'lucide-react'
import { useState } from 'react'
import { Menu } from '@/components/ui/Menu'
import { useToast } from '@/components/ui/ToastProvider'
import { usePrintedBy } from '@/features/finance/print/printFrame'
import { withLetterhead } from '@/lib/printLetterhead'
import { downloadCsv, downloadExcel, printTable, type ExportRequest } from '@/lib/tableExport'
import { EXPORT_LIMIT } from './table'

interface ExportMenuProps<T> {
  /** Builds the export on demand: fetches the rows and names the file. */
  build: () => Promise<{ request: ExportRequest<T>; truncated: boolean }>
  disabled?: boolean
  /**
   * Offer CSV too (owner, 2026-11-06): only for accounts data an accountant imports into other software,
   * such as fee bills and receipts. Everywhere else Excel holds the same rows, so CSV is not offered.
   */
  csv?: boolean
}

/** CSV, Excel and a print view (which the browser can save as PDF). */
export function ExportMenu<T>({ build, disabled = false, csv = false }: ExportMenuProps<T>) {
  const toast = useToast()
  const printedBy = usePrintedBy()
  const [busy, setBusy] = useState(false)

  async function run(kind: 'csv' | 'excel' | 'print') {
    if (busy) return
    setBusy(true)
    try {
      const { request, truncated } = await build()
      if (kind === 'csv') downloadCsv(request)
      else if (kind === 'excel') await downloadExcel(request)
      // On the school's letterhead, as every printout (owner, 2026-11-06).
      else printTable(await withLetterhead(request, printedBy))
      if (truncated) {
        toast.error(`Only the first ${EXPORT_LIMIT.toLocaleString('en-IN')} rows were included. Narrow the filters for the rest.`)
      }
    } catch {
      toast.error('The export could not be prepared. Try again.')
    } finally {
      setBusy(false)
    }
  }

  if (disabled) return null

  return (
    <Menu
      label="Export"
      align="right"
      triggerClassName="inline-flex h-10 items-center gap-2 rounded-lg border border-ink-200 bg-white px-3.5 text-sm font-medium text-ink-700 shadow-xs transition-colors hover:bg-ink-50"
      trigger={
        <>
          <Download className="size-4" aria-hidden="true" />
          {busy ? 'Preparing…' : 'Export'}
        </>
      }
      items={[
        { kind: 'button' as const, label: 'Excel', onSelect: () => void run('excel'), icon: <FileSpreadsheet className="size-4" /> },
        { kind: 'button' as const, label: 'Print or save as PDF', onSelect: () => void run('print'), icon: <Printer className="size-4" /> },
        ...(csv
          ? [{ kind: 'button' as const, label: 'CSV (for accounting software)', onSelect: () => void run('csv'), icon: <FileText className="size-4" /> }]
          : []),
      ]}
    />
  )
}

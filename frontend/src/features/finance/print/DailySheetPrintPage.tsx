import { useQuery } from '@tanstack/react-query'
import { useSearchParams } from 'react-router-dom'
import { fetchDailyCollections } from '@/api/endpoints/finance'
import { formatMoney } from '../money'
import { methodLabel, printDate } from './format'
import { Paper, PrintShell } from './PrintShell'

/**
 * The day's collection on paper, with a signature line for each collector and
 * one for the person receiving the cash.
 */
export function DailySheetPrintPage() {
  const [params] = useSearchParams()
  const date = params.get('date') ?? undefined
  const campusId = params.get('campusId') ?? undefined

  const query = useQuery({
    queryKey: ['finance', 'daily', date, campusId ?? ''],
    queryFn: () => fetchDailyCollections(date, { campusId }),
  })
  const sheet = query.data
  const methods = sheet ? Object.keys(sheet.byMethod) : []

  return (
    <PrintShell
      title={sheet ? `Daily collection, ${printDate(sheet.date)}` : 'Daily collection'}
      isLoading={query.isPending}
      error={query.error}
    >
      {sheet && (
        <Paper className="w-full max-w-[210mm] px-8 py-6 text-[12px] leading-snug">
          <header className="flex items-end justify-between border-b-2 border-[#111] pb-2">
            <h2 className="text-lg font-bold">Daily collection</h2>
            <p className="text-sm font-semibold">{printDate(sheet.date)}</p>
          </header>

          <p className="mt-3">
            {sheet.receiptCount} receipt{sheet.receiptCount === 1 ? '' : 's'} · total{' '}
            <span className="font-bold">{formatMoney(sheet.total)}</span>
            {methods.length > 0 && (
              <> ({methods.map((m) => `${methodLabel(m)} ${formatMoney(sheet.byMethod[m])}`).join(', ')})</>
            )}
          </p>

          <h3 className="mt-4 font-bold">By collector</h3>
          <table className="mt-1 w-full border-collapse text-left">
            <thead>
              <tr className="border-y border-[#111]">
                <th className="py-1">Collected by</th>
                <th className="py-1 text-right">Receipts</th>
                {methods.map((m) => (
                  <th key={m} className="py-1 text-right">{methodLabel(m)}</th>
                ))}
                <th className="py-1 text-right">Total</th>
                <th className="w-32 py-1 pl-4">Signature</th>
              </tr>
            </thead>
            <tbody>
              {sheet.collectors.map((c) => (
                <tr key={c.name ?? 'unknown'} className="border-b border-[#ccc]">
                  <td className="py-2">{c.name ?? 'Not recorded'}</td>
                  <td className="py-2 text-right tabular-nums">{c.receiptCount}</td>
                  {methods.map((m) => (
                    <td key={m} className="py-2 text-right tabular-nums">{c.byMethod[m] ? formatMoney(c.byMethod[m]) : '—'}</td>
                  ))}
                  <td className="py-2 text-right font-bold tabular-nums">{formatMoney(c.total)}</td>
                  <td className="py-2 pl-4" />
                </tr>
              ))}
            </tbody>
          </table>

          <h3 className="mt-5 font-bold">Receipts</h3>
          <table className="mt-1 w-full border-collapse text-left">
            <thead>
              <tr className="border-y border-[#111]">
                <th className="py-1">Receipt</th>
                <th className="py-1">Student</th>
                <th className="py-1">Method</th>
                <th className="py-1">Collected by</th>
                <th className="py-1 text-right">Amount</th>
              </tr>
            </thead>
            <tbody>
              {sheet.receipts.map((p) => (
                <tr key={p.id} className="break-inside-avoid border-b border-[#ddd]">
                  <td className="py-1 font-mono text-[11px]">{p.receiptNumber}</td>
                  <td className="py-1">
                    {p.studentName}
                    {p.reversal && <span className="text-[#555]"> (reverses {p.reversalOfReceipt})</span>}
                  </td>
                  <td className="py-1">
                    {methodLabel(p.method)}
                    {p.referenceNumber && <span className="text-[#555]"> {p.referenceNumber}</span>}
                  </td>
                  <td className="py-1">{p.receivedByName ?? '—'}</td>
                  <td className="py-1 text-right tabular-nums">{formatMoney(p.amount)}</td>
                </tr>
              ))}
            </tbody>
            <tfoot>
              <tr className="border-b-2 border-[#111]">
                <td colSpan={4} className="py-1.5 font-bold">Total</td>
                <td className="py-1.5 text-right font-bold tabular-nums">{formatMoney(sheet.total)}</td>
              </tr>
            </tfoot>
          </table>

          <footer className="mt-12 flex justify-end">
            <p className="w-56 border-t border-[#111] pt-1 text-center">Cash received by (name and signature)</p>
          </footer>
        </Paper>
      )}
    </PrintShell>
  )
}

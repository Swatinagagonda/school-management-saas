import type { ClassBoard, ClassFees, ClassFeesRow } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Table, TBody, Td, Th, THead, Tr } from '@/components/ui/Table'
import { formatMoney } from '@/features/finance/money'
import { cn } from '@/lib/cn'

/** Tighter than a list's cells, so nine columns fit beside each other. */
const PAD = 'px-3! sm:px-4!'

/**
 * Class by class: today's register and, for those allowed to see money, this
 * month's fees. Either half may be missing -- a teacher gets no fees, an
 * accountant no register -- and the table shows what it has. The totals row
 * is the server's: money is never added up in the browser.
 *
 * It stays a table on a phone and scrolls inside its card, like the register.
 */
export function ClassTable({ board, fees }: { board?: ClassBoard; fees?: ClassFees }) {
  const feesBySection = new Map((fees?.rows ?? []).map((row) => [row.sectionId, row]))
  const sections = board
    ? board.rows.map((row) => ({ id: row.sectionId, className: row.className, sectionName: row.sectionName }))
    : (fees?.rows ?? []).map((row) => ({ id: row.sectionId ?? '', className: row.className ?? '', sectionName: row.sectionName ?? '' }))
  const registers = new Map((board?.rows ?? []).map((row) => [row.sectionId, row]))

  return (
    <Table>
      <THead>
        <Th className={cn('sticky left-0 bg-ink-50', PAD)}>Class</Th>
        {board && (
          <>
            <Th align="right" className={PAD}>Strength</Th>
            <Th align="right" className={PAD}>Present</Th>
            <Th align="right" className={PAD}>Absent</Th>
            <Th align="right" className={PAD}>Leave</Th>
            <Th align="right" className={PAD}>Not marked</Th>
          </>
        )}
        {fees && (
          <>
            <Th align="right" className={PAD}>Billed</Th>
            <Th align="right" className={PAD}>Paid</Th>
            <Th align="right" className={PAD}>Balance</Th>
          </>
        )}
      </THead>
      <TBody>
        {sections.map((section) => {
          const register = registers.get(section.id)
          const fee = feesBySection.get(section.id)
          const notTaken = register != null && register.strength > 0 && register.notMarked === register.strength
          return (
            <Tr key={section.id}>
              <Td className={cn('sticky left-0 whitespace-nowrap bg-white py-2.5 font-medium text-ink-900', PAD)}>
                {section.className} {section.sectionName}
                {notTaken && (
                  <Badge tone="warning" className="ml-2">
                    Not taken
                  </Badge>
                )}
              </Td>
              {register && (
                <>
                  <Count value={register.strength} strong />
                  <Count value={register.present} tone="text-success-700" />
                  <Count value={register.absent} tone="text-danger-700" />
                  <Count value={register.leave} />
                  <Count value={register.notMarked} tone="text-warning-700" />
                </>
              )}
              {fees && <FeeCells row={fee} />}
            </Tr>
          )
        })}
      </TBody>
      <tfoot className="border-t-2 border-ink-200 bg-ink-50/80 font-semibold">
        <tr>
          <th scope="row" className="sticky left-0 bg-ink-50 px-3 py-2.5 text-left text-ink-900 sm:px-4">
            Total
          </th>
          {board && (
            <>
              <Count value={board.totals.strength} strong />
              <Count value={board.totals.present} tone="text-success-700" />
              <Count value={board.totals.absent} tone="text-danger-700" />
              <Count value={board.totals.leave} />
              <Count value={board.totals.notMarked} tone="text-warning-700" />
            </>
          )}
          {fees && <FeeCells row={fees.totals} />}
        </tr>
      </tfoot>
    </Table>
  )
}

function Count({ value, tone, strong }: { value: number; tone?: string; strong?: boolean }) {
  return (
    <Td align="right" className={cn('py-2.5 tabular', PAD, value > 0 && tone, strong && 'font-semibold text-ink-900')}>
      {value}
    </Td>
  )
}

function FeeCells({ row }: { row?: ClassFeesRow }) {
  return (
    <>
      <Td align="right" className={`whitespace-nowrap py-2.5 tabular ${PAD}`}>{formatMoney(row?.billed ?? '0.00')}</Td>
      <Td align="right" className={`whitespace-nowrap py-2.5 tabular ${PAD} text-success-700`}>{formatMoney(row?.paid ?? '0.00')}</Td>
      <Td align="right" className={`whitespace-nowrap py-2.5 tabular ${PAD} text-warning-700`}>{formatMoney(row?.balance ?? '0.00')}</Td>
    </>
  )
}

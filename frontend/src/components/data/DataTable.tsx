import type { ReactNode } from 'react'
import type { PageResponse } from '@/api/types'
import { Pagination } from '@/components/ui/Pagination'
import { Table, TBody, Td, Th, THead, Tr } from '@/components/ui/Table'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { formatMoney } from '@/features/finance/money'
import { cn } from '@/lib/cn'
import { PAGE_SIZES, screenColumns, type DataColumn } from './table'

interface DataTableProps<T> {
  columns: DataColumn<T>[]
  page: PageResponse<T>
  rowKey: (row: T) => string
  /** The phone layout: one list item per row. */
  mobileRow: (row: T) => ReactNode
  onPageChange: (page: number) => void
  pageSize: number
  onPageSizeChange: (size: number) => void
  isFetching?: boolean
  /** Plural, for the footer: "students". */
  noun: string
  caption: string
}

/**
 * Every paged list's body: a table from `sm` up, a list on phones, and a
 * footer with the position, rows per page and the way on.
 *
 * The page supplies the rows and its own empty and error states; this owns
 * only what every list does the same way.
 */
export function DataTable<T>({
  columns,
  page,
  rowKey,
  mobileRow,
  onPageChange,
  pageSize,
  onPageSizeChange,
  isFetching,
  noun,
  caption,
}: DataTableProps<T>) {
  const shown = screenColumns(columns)
  return (
    <>
      <Table containerClassName="hidden sm:block">
        <caption className="sr-only">{caption}</caption>
        <THead>
          {shown.map((c) => (
            <Th key={c.key} align={c.align ?? (c.kind === 'money' || c.kind === 'number' ? 'right' : 'left')}>
              {c.screenOnly && !c.header ? <span className="sr-only">Actions</span> : c.header}
            </Th>
          ))}
        </THead>
        <TBody>
          {page.content.map((row) => (
            <Tr key={rowKey(row)}>
              {shown.map((c) => (
                <Td
                  key={c.key}
                  align={c.align ?? (c.kind === 'money' || c.kind === 'number' ? 'right' : 'left')}
                  className={cn((c.kind === 'money' || c.kind === 'number') && 'tabular')}
                >
                  {c.cell ? c.cell(row) : defaultCell(c, row)}
                </Td>
              ))}
            </Tr>
          ))}
        </TBody>
      </Table>

      <ul className="divide-y divide-ink-100 sm:hidden" aria-label={caption}>
        {page.content.map((row) => (
          <li key={rowKey(row)}>{mobileRow(row)}</li>
        ))}
      </ul>

      <div className="flex flex-wrap items-center gap-x-3 border-t border-ink-100 pl-5">
        <label className="flex items-center gap-2 pt-3 text-sm text-ink-500 sm:pt-0">
          Rows per page
          <select
            className={cn(fieldStyles, 'w-20 py-1.5')}
            value={pageSize}
            onChange={(e) => onPageSizeChange(Number(e.target.value))}
          >
            {PAGE_SIZES.map((s) => (
              <option key={s} value={s}>{s}</option>
            ))}
          </select>
        </label>
        {/* Its own line on a phone: squeezed beside the page-size picker, the
            Next button ran off the screen. */}
        <div className="w-full min-w-0 -ml-5 sm:ml-0 sm:w-auto sm:flex-1 [&>div]:border-t-0">
          <Pagination
            page={page.page}
            totalPages={page.totalPages}
            totalElements={page.totalElements}
            size={page.size}
            first={page.first}
            last={page.last}
            onChange={onPageChange}
            isFetching={isFetching}
            noun={noun}
          />
        </div>
      </div>
    </>
  )
}

function defaultCell<T>(column: DataColumn<T>, row: T): ReactNode {
  const value = column.value(row)
  if (value == null || value === '') return <span className="text-ink-300">—</span>
  return column.kind === 'money' ? formatMoney(String(value)) : String(value)
}

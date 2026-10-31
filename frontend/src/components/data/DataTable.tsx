import { ArrowDown, ArrowUp, ArrowUpDown } from 'lucide-react'
import { useRef, type CSSProperties, type MouseEvent, type ReactNode } from 'react'
import { useNavigate } from 'react-router-dom'
import type { PageResponse } from '@/api/types'
import { Pagination } from '@/components/ui/Pagination'
import { Table, TBody, Td, Th, THead, Tr } from '@/components/ui/Table'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { formatMoney } from '@/features/finance/money'
import { cn } from '@/lib/cn'
import { PAGE_SIZES, screenColumns, type DataColumn, type SortState } from './table'
import { TableWidthContext, useMeasuredWidth } from './tableWidth'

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
  /** The current order, when the list can be sorted by its headers. */
  sort?: SortState
  /** A header was clicked: its column, ascending first, then the other way. */
  onSortChange?: (sort: SortState) => void
  /** Slightly less space either side of each cell on wide tables; same row height. */
  compact?: boolean
  /**
   * Where a row leads: a click anywhere on it opens this (Ctrl or Cmd: a new
   * tab). The row's own link stays for the keyboard and screen readers; its
   * buttons and menus still do only their own thing.
   */
  rowHref?: (row: T) => string
}

/** See DataColumn.hideWhenNarrow; the container is the table's scroll box. */
const HIDE_WHEN_NARROW = 'hidden @4xl:table-cell'
/**
 * Tighter cells until the table is 64rem wide, so it fits beside the sidebar:
 * a 1280 px window leaves the table about 960 px; tighter still under 48rem.
 */
const NARROW_PADDING = '@max-5xl:px-3! @max-3xl:px-2!'
/** DataTableProps.compact: 16 px instead of 20 either side, from 64rem up. */
const COMPACT_PADDING = '@5xl:px-4!'
/**
 * DataColumn.width, from 56rem up (where hideWhenNarrow columns come back and
 * there is width to spare); the width itself comes in as --col-w.
 */
const COLUMN_WIDTH = '@4xl:w-(--col-w)'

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
  sort,
  onSortChange,
  compact,
  rowHref,
}: DataTableProps<T>) {
  const navigate = useNavigate()
  function openRow(event: MouseEvent<HTMLTableRowElement>, href: string) {
    const target = event.target as HTMLElement
    // Only a plain click on the row itself: not on its links, buttons or menus, not inside a dialog
    // opened from it (React passes those clicks up through the portal), and not the end of selecting text.
    if (event.button !== 0 || !event.currentTarget.contains(target)) return
    if (target.closest('a, button, input, select, textarea, label, [role="menu"]')) return
    if (window.getSelection()?.toString()) return
    if (event.ctrlKey || event.metaKey) window.open(href, '_blank', 'noopener')
    else navigate(href)
  }
  const shown = screenColumns(columns)
  const padding = cn(NARROW_PADDING, compact && COMPACT_PADDING)
  // Shared with the rows, so a cell can pick one layout for the room it has.
  const box = useRef<HTMLDivElement>(null)
  const width = useMeasuredWidth(box)
  const alignOf = (c: DataColumn<T>) => c.align ?? (c.kind === 'money' || c.kind === 'number' ? 'right' : 'left')
  return (
    <>
      <TableWidthContext value={width}>
      <Table containerClassName="hidden sm:block @container" containerRef={box}>
        <caption className="sr-only">{caption}</caption>
        <THead>
          {shown.map((c) => {
            const active = sort && c.sortKey === sort.key ? sort.direction : null
            return (
              <Th
                key={c.key}
                align={alignOf(c)}
                className={cn(padding, c.hideWhenNarrow && HIDE_WHEN_NARROW, c.width && COLUMN_WIDTH)}
                style={c.width ? ({ '--col-w': `${c.width}px` } as CSSProperties) : undefined}
                aria-sort={c.sortKey && onSortChange ? (active === 'asc' ? 'ascending' : active === 'desc' ? 'descending' : 'none') : undefined}
              >
                {c.sortKey && onSortChange ? (
                  <button
                    type="button"
                    onClick={() => onSortChange({ key: c.sortKey!, direction: active === 'asc' ? 'desc' : 'asc' })}
                    className={cn(
                      'group inline-flex items-center gap-1 rounded uppercase tracking-wide hover:text-ink-800',
                      alignOf(c) === 'right' && 'flex-row-reverse',
                      active && 'text-ink-800',
                    )}
                  >
                    {c.header}
                    {active === 'asc' ? (
                      <ArrowUp className="size-3.5" aria-hidden="true" />
                    ) : active === 'desc' ? (
                      <ArrowDown className="size-3.5" aria-hidden="true" />
                    ) : (
                      <ArrowUpDown className="size-3.5 text-ink-300 group-hover:text-ink-500" aria-hidden="true" />
                    )}
                  </button>
                ) : c.screenOnly && !c.header ? (
                  <span className="sr-only">Actions</span>
                ) : (
                  c.header
                )}
              </Th>
            )
          })}
        </THead>
        <TBody>
          {page.content.map((row) => (
            <Tr
              key={rowKey(row)}
              className={rowHref ? 'cursor-pointer' : undefined}
              onClick={rowHref ? (event) => openRow(event, rowHref(row)) : undefined}
            >
              {shown.map((c) => (
                <Td
                  key={c.key}
                  align={alignOf(c)}
                  className={cn((c.kind === 'money' || c.kind === 'number') && 'tabular', padding, c.hideWhenNarrow && HIDE_WHEN_NARROW)}
                >
                  {c.cell ? c.cell(row) : defaultCell(c, row)}
                </Td>
              ))}
            </Tr>
          ))}
        </TBody>
      </Table>
      </TableWidthContext>

      <ul className="divide-y divide-ink-100 sm:hidden" aria-label={caption}>
        {page.content.map((row) => (
          <li key={rowKey(row)}>{mobileRow(row)}</li>
        ))}
      </ul>

      <div className="flex flex-wrap items-center gap-x-3 border-t border-ink-100 pl-5">
        {/* On one line: the shared field style is full width, which squeezed
            "Rows per page" onto three. */}
        <label className="flex shrink-0 items-center gap-2 whitespace-nowrap pt-3 text-sm text-ink-500 sm:pt-0">
          Rows per page
          <select
            className={cn(fieldStyles, 'w-20! py-1.5')}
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

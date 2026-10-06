import { useState } from 'react'
import type { ReactNode } from 'react'
import type { PageResponse } from '@/api/types'
import type { ExportColumn } from '@/lib/tableExport'

/** Helpers shared by every list built on DataTable. */

export interface DataColumn<T> extends ExportColumn<T> {
  key: string
  /** How the cell looks on screen; defaults to the plain value (money formatted). */
  cell?: (row: T) => ReactNode
  align?: 'left' | 'right' | 'center'
  /** In exports only, e.g. a phone number the screen shows under the name. */
  exportOnly?: boolean
  /** On screen only, e.g. an actions column. */
  screenOnly?: boolean
  /** Makes the header a sort button; the value is the server's sort field. */
  sortKey?: string
  /**
   * Hidden while the table itself is narrower than 56rem (896 px), where the
   * row shows it another way. The table's width, not the window's: beside the
   * sidebar a 1280 px window leaves the table less room than a bare 1024.
   */
  hideWhenNarrow?: boolean
  /**
   * The column's width in px once the table is 56rem wide, just enough for
   * its content; columns without one share whatever width is left. Below
   * that the table sizes itself, so it still fits beside the sidebar.
   */
  width?: number
}

/** The order a list is in: a column's sort key and a direction. */
export interface SortState {
  key: string
  direction: 'asc' | 'desc'
}

/** As the API takes it: "name,asc". */
export function sortParam(sort: SortState): string {
  return `${sort.key},${sort.direction}`
}

export const PAGE_SIZES = [10, 25, 50, 100] as const

/** Rows per page, remembered per list in this browser. */
export function usePageSize(list: string, fallback = 25): [number, (size: number) => void] {
  const key = `sm.pageSize.${list}`
  const [size, setSize] = useState<number>(() => {
    try {
      const saved = Number(localStorage.getItem(key))
      return (PAGE_SIZES as readonly number[]).includes(saved) ? saved : fallback
    } catch {
      return fallback
    }
  })
  return [
    size,
    (next: number) => {
      setSize(next)
      try {
        localStorage.setItem(key, String(next))
      } catch {
        // Not remembered; applies for this visit.
      }
    },
  ]
}

/**
 * The page number, back to the first page whenever the filters change.
 *
 * Staying on page 4 of a result set that now has one page shows an empty
 * screen. Keyed on the filters rather than reset in an effect, so there is no
 * extra render with the old page and the new filters.
 */
export function usePageFor(filterKey: string): [number, (page: number) => void] {
  const [state, setState] = useState({ key: filterKey, page: 0 })
  const page = state.key === filterKey ? state.page : 0
  return [page, (next: number) => setState({ key: filterKey, page: next })]
}

/** One page of rows already in memory, shaped like a server page. */
export function pageOf<T>(rows: T[], page: number, size: number): PageResponse<T> {
  const totalPages = Math.max(Math.ceil(rows.length / size), 1)
  const current = Math.min(page, totalPages - 1)
  return {
    content: rows.slice(current * size, (current + 1) * size),
    page: current,
    size,
    totalElements: rows.length,
    totalPages,
    first: current === 0,
    last: current >= totalPages - 1,
  }
}

/** The columns a table shows on screen. */
export function screenColumns<T>(columns: DataColumn<T>[]) {
  return columns.filter((c) => !c.exportOnly)
}

/** The columns that go into CSV, Excel and print. */
export function exportColumns<T>(columns: DataColumn<T>[]) {
  return columns.filter((c) => !c.screenOnly)
}

/** Largest export in one go. Beyond this, narrow the filters or use Reports. */
export const EXPORT_LIMIT = 5000
const BATCH = 100

/**
 * Every row matching the current filters, not just the page on screen.
 *
 * Fetched in pages of 100 (the server's cap) until done or {@link EXPORT_LIMIT}.
 * `truncated` says whether the limit cut it short, so the caller can say so.
 */
export async function fetchAllPages<T>(
  fetchPage: (page: number, size: number) => Promise<PageResponse<T>>,
): Promise<{ rows: T[]; truncated: boolean }> {
  const rows: T[] = []
  for (let page = 0; ; page++) {
    const result = await fetchPage(page, BATCH)
    rows.push(...result.content)
    if (result.last || result.content.length === 0) return { rows, truncated: false }
    if (rows.length >= EXPORT_LIMIT) return { rows: rows.slice(0, EXPORT_LIMIT), truncated: true }
  }
}

/** Campus → Class → Section: the class part a page keeps; campus is workspace-wide. */
export interface ClassFilter {
  classId: string
  sectionId: string
}

export const NO_CLASS_FILTER: ClassFilter = { classId: '', sectionId: '' }

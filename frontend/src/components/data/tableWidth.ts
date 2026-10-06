import { createContext, useContext, useLayoutEffect, useState, type RefObject } from 'react'

/**
 * The width of a list table's box, in px, measured once per table and shared
 * with its rows, so a cell can choose one way to draw itself (for example
 * the Actions column) instead of drawing every way and hiding all but one.
 * Null until measured, and where nothing measures (tests without a size).
 */
export const TableWidthContext = createContext<number | null>(null)

export function useTableWidth(): number | null {
  return useContext(TableWidthContext)
}

/** Watches a box's inner width: the box, not the window, as the container queries do. */
export function useMeasuredWidth(ref: RefObject<HTMLElement | null>): number | null {
  const [width, setWidth] = useState<number | null>(null)
  useLayoutEffect(() => {
    const box = ref.current
    if (!box) return
    // Before the first paint, so the rows do not flash the narrow layout first.
    setWidth(box.clientWidth || null)
    if (typeof ResizeObserver === 'undefined') return
    const observer = new ResizeObserver(() => setWidth(box.clientWidth || null))
    observer.observe(box)
    return () => observer.disconnect()
  }, [ref])
  return width
}

import { createContext } from 'react'
import type { NavPage } from './navigation'

/**
 * The tabs above a screen that shares a menu link with others (Step A, a
 * shorter menu): "Invoices · Receipts · Daily collection · Defaulters" under
 * Fee records. Each tab is an ordinary screen at its own address; the row
 * only makes its neighbours one click away. Set by the shell, drawn by
 * PageContainer (SectionTabs) so it lines up with the page whatever its width.
 */
export interface SectionTabsValue {
  /** The menu link's name, for the row's accessible name. */
  label: string
  tabs: NavPage[]
  /** Steps in order: arrows between the tabs and a "Next" link at the page's foot (owner, 2026-12-07). */
  ordered?: boolean
}

export const SectionTabsContext = createContext<SectionTabsValue | null>(null)

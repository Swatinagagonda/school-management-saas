import { createContext, useContext } from 'react'
import type { PortalChildCard } from '@/api/types'

/**
 * Whose records the portal is showing (owner, 2026-11-06): the student themselves, or the child a parent
 * chose with the chips above the menu row. Shared by the shell (the row's links) and the home page.
 */
export interface PortalChild {
  /** Every child the reader may see: one for a student. */
  cards: PortalChildCard[]
  chosen: PortalChildCard | null
  choose: (childId: string) => void
  /** "/portal/me" for a student, "/portal/children/{id}" for a parent's chosen child. */
  root: string | null
  student: boolean
}

export const PortalChildContext = createContext<PortalChild | null>(null)

export function usePortalChild(): PortalChild | null {
  return useContext(PortalChildContext)
}

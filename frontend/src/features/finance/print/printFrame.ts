import { createContext, useContext } from 'react'
import type { Letterhead } from '@/api/types'
import { useAuth } from '@/features/auth/AuthProvider'

/** What every sheet of a printout shares: the school's letterhead, and who printed it, when. */
export interface PrintFrame {
  school: Letterhead | null
  /** "Printed on 06-11-2026, 3:10 pm by Meena Rao". */
  printed: string
  /** "Meena Rao", or null outside the app's sign-in. */
  printedBy: string | null
}

export const PrintFrameContext = createContext<PrintFrame | null>(null)

/**
 * "Meena Rao", the person signed in, for "Printed on … by …"; null outside the app's sign-in (a printout
 * rendered on its own in a test). The context is always read, so the hook order never changes.
 */
export function usePrintedBy(): string | null {
  try {
    const { user } = useAuth()
    return user ? `${user.firstName} ${user.lastName}`.trim() : null
  } catch {
    return null
  }
}

/** The letterhead and "Printed on … by …" of the printout this page is in; null outside one. */
export function usePrintFrame(): PrintFrame | null {
  return useContext(PrintFrameContext)
}

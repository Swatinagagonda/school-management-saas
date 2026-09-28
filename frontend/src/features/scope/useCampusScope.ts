import { createContext, useContext } from 'react'
import type { Campus } from '@/api/types'

export interface CampusScopeValue {
  /** The campus every list is narrowed to; '' for all campuses. */
  campusId: string
  setCampusId: (id: string) => void
  /** Active campuses, when the user may see them; empty otherwise. */
  campuses: Campus[]
  /** Only worth showing a picker when there is a choice to make. */
  hasChoice: boolean
}

export const CampusScopeContext = createContext<CampusScopeValue>({
  campusId: '',
  setCampusId: () => {},
  campuses: [],
  hasChoice: false,
})

/** The campus every list is narrowed to, and the choices. See CampusScopeProvider. */
export function useCampusScope(): CampusScopeValue {
  return useContext(CampusScopeContext)
}

import { useQuery } from '@tanstack/react-query'
import { useCallback, useMemo, useState, type ReactNode } from 'react'
import { fetchCampuses } from '@/api/endpoints/schoolAdmin'
import { useAuth } from '@/features/auth/AuthProvider'
import { CampusScopeContext } from './useCampusScope'

function storageKey(userId: string | undefined) {
  return `sm.campus.${userId ?? 'anonymous'}`
}

function read(key: string): string {
  try {
    return localStorage.getItem(key) ?? ''
  } catch {
    return ''
  }
}

/**
 * The campus the whole workspace is looking at.
 *
 * One value, shared by the header picker and every filter bar, so choosing a
 * campus in one place narrows every list. Remembered per user in this
 * browser -- a convenience, never a security boundary: the server returns
 * whatever the user may see, and this only narrows it.
 */
export function CampusScopeProvider({ children }: { children: ReactNode }) {
  const { user, can } = useAuth()
  const key = storageKey(user?.id)
  const [stored, setStored] = useState(() => read(key))

  const campusesQuery = useQuery({
    queryKey: ['settings', 'campuses'],
    queryFn: fetchCampuses,
    enabled: can('school:read'),
    staleTime: 5 * 60_000,
  })
  const campuses = useMemo(() => (campusesQuery.data ?? []).filter((c) => c.active), [campusesQuery.data])

  // A branch admin ("Admin of" one campus, 2026-12-01) is fixed to their campus: no choice to make. The server
  // limits them as well; this only keeps the picker honest.
  const locked = user?.campusId ?? null
  // A remembered campus that was since closed, or belongs to another account
  // on this browser, silently falls back to "all".
  const campusId = locked ?? (campuses.some((c) => c.id === stored) ? stored : '')

  const setCampusId = useCallback(
    (id: string) => {
      setStored(id)
      try {
        localStorage.setItem(key, id)
      } catch {
        // Not remembered; still applies for this visit.
      }
    },
    [key],
  )

  const value = useMemo(
    () => locked
      ? { campusId, setCampusId: () => {}, campuses: campuses.filter((c) => c.id === locked), hasChoice: false }
      : { campusId, setCampusId, campuses, hasChoice: campuses.length > 1 },
    [campusId, setCampusId, campuses, locked],
  )
  return <CampusScopeContext.Provider value={value}>{children}</CampusScopeContext.Provider>
}

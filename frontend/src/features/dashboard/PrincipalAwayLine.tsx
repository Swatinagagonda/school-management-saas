import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { fetchPrincipalAway, markPrincipalAway, principalBack } from '@/api/endpoints/leave'
import { useToast } from '@/components/ui/ToastProvider'
import { useAuth } from '@/features/auth/AuthProvider'
import { errorText } from '@/features/students/useStudentPdfs'
import { localToday, showDate } from '@/lib/dates'

/**
 * "Principal away" (owner, 2026-12-07): one quiet line on the dashboard, not a highlighted banner ("not that much
 * important"). Everyone on the staff sees "Principal away until …: leave goes to the office". The principal and an
 * admin who approves leave get one small link to mark it, or "Back now" to end it.
 */
export function PrincipalAwayLine() {
  const { can, refreshUser } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const seen = can('leave:request') || can('leave:approve') || can('attendance:mark')
  const status = useQuery({ queryKey: ['leave', 'principal-away'], queryFn: fetchPrincipalAway, enabled: seen })
  const [picking, setPicking] = useState(false)
  const [until, setUntil] = useState(localToday())
  const done = () => {
    setPicking(false)
    void queryClient.invalidateQueries({ queryKey: ['leave'] })
    // The menu's "Leave requests" follows who decides.
    void refreshUser()
  }
  const away = useMutation({
    mutationFn: () => markPrincipalAway(until),
    onSuccess: done,
    onError: (err) => toast.error(errorText(err, 'Could not mark the principal away.')),
  })
  const back = useMutation({
    mutationFn: principalBack,
    onSuccess: done,
    onError: (err) => toast.error(errorText(err, 'Could not end it.')),
  })

  const s = status.data
  if (!s || (!s.away && !s.canChange)) return null
  const link = 'font-medium text-brand-700 underline-offset-2 hover:underline disabled:text-ink-400'
  return (
    <p className="mb-2 flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-ink-500">
      {s.away && <span>Principal away{s.until ? ` until ${showDate(s.until)}` : ''}: leave goes to the office.</span>}
      {s.canChange && s.away && (
        <button type="button" className={link} onClick={() => back.mutate()} disabled={back.isPending}>Back now</button>
      )}
      {s.canChange && !s.away && !picking && (
        <button type="button" className={link} onClick={() => setPicking(true)} disabled={!s.principalHasStaffRecord}
          title={s.principalHasStaffRecord ? undefined : 'Add the principal under Teachers & staff first'}>
          Principal away?
        </button>
      )}
      {picking && (
        <span className="inline-flex flex-wrap items-center gap-2">
          <label className="inline-flex items-center gap-1.5">
            Away until
            <input type="date" className="rounded border border-ink-200 px-1.5 py-0.5 text-sm text-ink-900" value={until}
              min={localToday()} onChange={(e) => setUntil(e.target.value)} />
          </label>
          <button type="button" className={link} onClick={() => away.mutate()} disabled={!until || away.isPending}>Mark</button>
          <button type="button" className={link} onClick={() => setPicking(false)}>Cancel</button>
        </span>
      )}
    </p>
  )
}

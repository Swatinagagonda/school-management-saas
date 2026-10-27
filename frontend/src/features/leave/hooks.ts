import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError } from '@/api/client'
import { approveLeave, fetchLeaveRequests, rejectLeave } from '@/api/endpoints/leave'
import type { LeaveSummary } from '@/api/types'
import { useToast } from '@/components/ui/ToastProvider'

/** Waiting staff requests: one cache for the dashboard card, the menu count and the list. */
export const PENDING_LEAVE_KEY = ['leave', 'requests', 'REQUESTED'] as const

export function usePendingLeave(enabled: boolean) {
  return useQuery({
    queryKey: PENDING_LEAVE_KEY,
    queryFn: () => fetchLeaveRequests('REQUESTED'),
    enabled,
    staleTime: 0,
  })
}

export function errorText(err: unknown, fallback: string) {
  return err instanceof ApiError ? err.message : fallback
}

/**
 * Approving and rejecting. A decided row leaves the waiting list at once --
 * on the card, in the menu count and on the list page, which all read one
 * cache -- and everything about leave is fetched afresh behind it.
 */
export function useLeaveDecisions() {
  const queryClient = useQueryClient()
  const toast = useToast()

  function settle(id: string) {
    queryClient.setQueryData<LeaveSummary[]>(PENDING_LEAVE_KEY, (rows) => rows?.filter((r) => r.id !== id))
    void queryClient.invalidateQueries({ queryKey: ['leave'] })
    // The staff ring on the dashboard counts people on leave today.
    void queryClient.invalidateQueries({ queryKey: ['dashboard', 'staff-attendance'] })
  }

  const approve = useMutation({
    mutationFn: (row: LeaveSummary) => approveLeave(row.id),
    onSuccess: (_detail, row) => {
      settle(row.id)
      toast.success(`Leave approved for ${row.name}.`)
    },
    onError: (err) => toast.error(errorText(err, 'Could not approve the leave.')),
  })

  const reject = useMutation({
    mutationFn: ({ row, reason }: { row: LeaveSummary; reason: string }) => rejectLeave(row.id, reason),
    onSuccess: (_detail, { row }) => {
      settle(row.id)
      toast.success(`Leave not approved for ${row.name}. They will see your reason.`)
    },
  })

  return { approve, reject }
}

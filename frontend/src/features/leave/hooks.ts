import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError } from '@/api/client'
import {
  approveLeave,
  approveStudentLeave,
  fetchLeaveRequest,
  fetchLeaveRequests,
  fetchStudentLeave,
  fetchStudentLeaveBoard,
  rejectLeave,
  rejectStudentLeave,
} from '@/api/endpoints/leave'
import type { LeaveKind, LeaveSummary, StudentLeaveBoard } from '@/api/types'
import { useToast } from '@/components/ui/ToastProvider'

/** Waiting staff requests: one cache for the dashboard card, the menu count and the list. */
export const PENDING_LEAVE_KEY = ['leave', 'requests', 'REQUESTED'] as const

/** Waiting student requests this reader decides, and the classes they teach: the same, for students. */
export const PENDING_STUDENT_LEAVE_KEY = ['leave', 'students', 'REQUESTED'] as const

export function usePendingLeave(enabled: boolean) {
  return useQuery({
    queryKey: PENDING_LEAVE_KEY,
    queryFn: () => fetchLeaveRequests('REQUESTED'),
    enabled,
    staleTime: 0,
  })
}

export function usePendingStudentLeave(enabled: boolean) {
  return useQuery({
    queryKey: PENDING_STUDENT_LEAVE_KEY,
    queryFn: () => fetchStudentLeaveBoard('REQUESTED'),
    enabled,
    staleTime: 0,
  })
}

/** One request with its reason, from the endpoint for its kind. */
export function fetchLeaveDetail(kind: LeaveKind, id: string) {
  return kind === 'STUDENT' ? fetchStudentLeave(id) : fetchLeaveRequest(id)
}

export function errorText(err: unknown, fallback: string) {
  return err instanceof ApiError ? err.message : fallback
}

/**
 * Approving and rejecting, staff or student. A decided row leaves the
 * waiting list at once -- on the card, in the menu count and on the list
 * page, which all read one cache per kind -- and everything about leave is
 * fetched afresh behind it.
 */
export function useLeaveDecisions() {
  const queryClient = useQueryClient()
  const toast = useToast()

  function settle(id: string) {
    queryClient.setQueryData<LeaveSummary[]>(PENDING_LEAVE_KEY, (rows) => rows?.filter((r) => r.id !== id))
    queryClient.setQueryData<StudentLeaveBoard>(PENDING_STUDENT_LEAVE_KEY, (board) =>
      board ? { ...board, requests: board.requests.filter((r) => r.id !== id) } : board)
    void queryClient.invalidateQueries({ queryKey: ['leave'] })
    // The staff ring on the dashboard counts people on leave today.
    void queryClient.invalidateQueries({ queryKey: ['dashboard', 'staff-attendance'] })
  }

  const approve = useMutation({
    mutationFn: (row: LeaveSummary) => (row.kind === 'STUDENT' ? approveStudentLeave(row.id) : approveLeave(row.id)),
    onSuccess: (_detail, row) => {
      settle(row.id)
      toast.success(`Leave approved for ${row.name}.`)
    },
    onError: (err) => toast.error(errorText(err, 'Could not approve the leave.')),
  })

  const reject = useMutation({
    mutationFn: ({ row, reason }: { row: LeaveSummary; reason: string }) =>
      row.kind === 'STUDENT' ? rejectStudentLeave(row.id, reason) : rejectLeave(row.id, reason),
    onSuccess: (_detail, { row }) => {
      settle(row.id)
      toast.success(`Leave not approved for ${row.name}. ${row.kind === 'STUDENT' ? 'The family' : 'They'} will see your reason.`)
    },
  })

  return { approve, reject }
}

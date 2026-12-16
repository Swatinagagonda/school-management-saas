import { ApiError } from '@/api/client'
import type { StaffType } from '@/api/types'
import { errorText } from '@/features/students/useStudentPdfs'

/** Shared by the hiring screens; in a file of its own so the dialog file holds only components (fast refresh). */
export const STAFF_TYPES: { value: StaffType; label: string }[] = [
  { value: 'TEACHING', label: 'Teaching' },
  { value: 'NON_TEACHING', label: 'Non-teaching' },
  { value: 'ADMIN', label: 'Office and admin' },
]

/** The message when someone else changed the candidate first (409). */
export const CONFLICT = 'Someone else changed this candidate. Reload to see their changes.'

export function conflictOr(err: unknown, fallback: string): string {
  return err instanceof ApiError && err.status === 409 ? CONFLICT : errorText(err, fallback)
}

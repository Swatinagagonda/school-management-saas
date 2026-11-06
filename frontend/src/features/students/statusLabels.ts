import type { StudentStatus } from '@/api/types'

/**
 * What each student status is called on screen (owner, 2026-11-06): Graduated reads "Passed out", the
 * school's own word. The stored values are unchanged.
 */
export const STUDENT_STATUS_LABEL: Record<StudentStatus, string> = {
  ACTIVE: 'Active',
  INACTIVE: 'Inactive',
  GRADUATED: 'Passed out',
  TRANSFERRED: 'Transferred',
  WITHDRAWN: 'Withdrawn',
}

/** The statuses that mean the student has left the school. Never deleted; listed as former students. */
export const LEFT_STATUSES: StudentStatus[] = ['WITHDRAWN', 'TRANSFERRED', 'GRADUATED']

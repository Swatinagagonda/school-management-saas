import type { AttendanceStatus } from '@/api/types'

/**
 * What each attendance status is called, in full and as the register's
 * shorthand. One table, used by the marking screen and the register, so the
 * two can never disagree about what a letter means.
 *
 * Half day is "HD", not "H": in most school registers "H" means a holiday,
 * and a parent or inspector reading the grid would take it that way.
 */
export const STATUS_LABELS: Record<AttendanceStatus, { label: string; short: string }> = {
  PRESENT: { label: 'Present', short: 'P' },
  ABSENT: { label: 'Absent', short: 'A' },
  LATE: { label: 'Late', short: 'L' },
  HALF_DAY: { label: 'Half day', short: 'HD' },
  EXCUSED: { label: 'Excused', short: 'E' },
}

/** In the order a teacher reaches for them: present is most taps, then absent. */
export const STATUS_ORDER: AttendanceStatus[] = ['PRESENT', 'ABSENT', 'LATE', 'HALF_DAY', 'EXCUSED']

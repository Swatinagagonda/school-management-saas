import type { StaffAttendanceStatus } from '@/api/types'

export const STATUS_ORDER: StaffAttendanceStatus[] = ['PRESENT', 'LATE', 'HALF_DAY', 'ABSENT', 'LEAVE']

export const STATUS_LABELS: Record<StaffAttendanceStatus, string> = {
  PRESENT: 'Present',
  LATE: 'Late',
  HALF_DAY: 'Half day',
  ABSENT: 'Absent',
  LEAVE: 'On leave',
}

/** An instant as the time on this device's clock: "08:52". */
export function timeOf(instant: string): string {
  return new Date(instant).toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit', hour12: false })
}

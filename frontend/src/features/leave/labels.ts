import type { LeaveStatus, LeaveSummary, LeaveType } from '@/api/types'
import type { BadgeTone } from '@/components/ui/Badge'

export const LEAVE_TYPE_LABELS: Record<LeaveType, string> = {
  SICK: 'Sick',
  CASUAL: 'Casual',
  PERSONAL: 'Personal',
  FAMILY: 'Family event',
  OTHER: 'Other',
}

/** What a member of staff can ask for, in the order the form offers them. */
export const STAFF_LEAVE_TYPES: LeaveType[] = ['SICK', 'CASUAL', 'PERSONAL', 'OTHER']

export const LEAVE_STATUS_LABELS: Record<LeaveStatus, string> = {
  REQUESTED: 'Waiting',
  APPROVED: 'Approved',
  REJECTED: 'Not approved',
  CANCELLED: 'Cancelled',
}

export const LEAVE_STATUS_TONES: Record<LeaveStatus, BadgeTone> = {
  REQUESTED: 'warning',
  APPROVED: 'success',
  REJECTED: 'danger',
  CANCELLED: 'neutral',
}

function day(value: string, options: Intl.DateTimeFormatOptions): string {
  const [y = 0, m = 1, d = 1] = value.split('-').map(Number)
  return new Date(y, m - 1, d).toLocaleDateString('en-IN', options)
}

/** "3 Nov", "3–5 Nov", "30 Nov – 2 Dec": short, for rows. */
export function leaveDates(from: string, to: string): string {
  if (from === to) return day(from, { day: 'numeric', month: 'short' })
  if (from.slice(0, 7) === to.slice(0, 7)) {
    return `${Number(from.slice(8))}–${day(to, { day: 'numeric', month: 'short' })}`
  }
  return `${day(from, { day: 'numeric', month: 'short' })} – ${day(to, { day: 'numeric', month: 'short' })}`
}

/** "1 day", "3 days", "Half day". */
export function leaveDays(days: string, halfDay = false): string {
  if (halfDay || days === '0.5') return 'Half day'
  return `${days} ${days === '1' ? 'day' : 'days'}`
}

/** One line: "3–5 Nov · 3 days · Sick". The reason never goes on a row. */
export function leaveLine(row: Pick<LeaveSummary, 'fromDate' | 'toDate' | 'days' | 'halfDay' | 'leaveType'>): string {
  return [leaveDates(row.fromDate, row.toDate), leaveDays(row.days, row.halfDay), LEAVE_TYPE_LABELS[row.leaveType]].join(' · ')
}

/** "2 other teachers on leave Mon 3 Nov", or null when nobody else is off. */
export function clashLine(row: Pick<LeaveSummary, 'clash'>): string | null {
  const clash = row.clash
  if (!clash || clash.others < 1) return null
  const when = day(clash.date, { weekday: 'short', day: 'numeric', month: 'short' })
  if (clash.group) {
    return `${clash.others} ${clash.others === 1 ? 'other' : 'others'} in ${clash.group} on leave ${when}`
  }
  const who = clash.teaching
    ? clash.others === 1 ? 'other teacher' : 'other teachers'
    : clash.others === 1 ? 'other member of staff' : 'other staff'
  return `${clash.others} ${who} on leave ${day(clash.date, { weekday: 'short', day: 'numeric', month: 'short' })}`
}

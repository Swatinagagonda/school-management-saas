import type { MarksheetPrint } from '@/api/types'

/**
 * The attendance on a marksheet or a combined result card. A day nobody marked is never an absence:
 * with no marks at all it says so, and with only some days marked it counts
 * against the days recorded, not the working days.
 */
export function attendanceLine(sheet: Pick<MarksheetPrint, 'attended' | 'workingDays' | 'recordedDays'>): string {
  if (sheet.recordedDays === 0) return 'Attendance not recorded'
  if (sheet.recordedDays < sheet.workingDays) return `${sheet.attended} present of ${sheet.recordedDays} recorded days`
  return `${sheet.attended} present of ${sheet.workingDays} days`
}

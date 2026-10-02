import type { ScanFrom, StaffAttendanceStatus } from '@/api/types'

/** "from 103.21.4.7 · 40 m from school (±15 m)", or null when there is nothing to say. */
export function scanFromLine(from: ScanFrom | null | undefined): string | null {
  if (!from) return null
  const parts: string[] = []
  if (from.address) parts.push(`from ${from.address}`)
  if (from.distanceMeters != null) {
    const accuracy = from.accuracyMeters != null ? ` (±${from.accuracyMeters} m)` : ''
    parts.push(`${from.distanceMeters} m from school${accuracy}`)
  }
  return parts.length > 0 ? parts.join(' · ') : null
}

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

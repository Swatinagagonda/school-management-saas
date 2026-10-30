import type { Enquiry, EnquirySource, EnquiryStatus, Relationship } from '@/api/types'
import type { BadgeTone } from '@/components/ui/Badge'
import { localToday, showDate } from '@/lib/dates'

export const ENQUIRY_STATUS_LABELS: Record<EnquiryStatus, string> = {
  NEW: 'New',
  CONTACTED: 'Contacted',
  VISIT_BOOKED: 'Visit booked',
  ADMITTED: 'Admitted',
  CLOSED: 'Closed',
}

export const ENQUIRY_STATUS_TONES: Record<EnquiryStatus, BadgeTone> = {
  NEW: 'info',
  CONTACTED: 'warning',
  VISIT_BOOKED: 'brand',
  ADMITTED: 'success',
  CLOSED: 'neutral',
}

export const ENQUIRY_SOURCE_LABELS: Record<EnquirySource, string> = {
  WALK_IN: 'Walk-in',
  PHONE: 'Phone call',
  WEBSITE: 'Website',
  REFERRAL: 'Referral',
  NEWSPAPER: 'Newspaper or hoarding',
  SOCIAL_MEDIA: 'Social media',
  OTHER: 'Other',
}

export const RELATIONSHIP_LABELS: Record<Relationship, string> = {
  FATHER: 'Father',
  MOTHER: 'Mother',
  GUARDIAN: 'Guardian',
  GRANDPARENT: 'Grandparent',
  SIBLING: 'Sibling',
  OTHER: 'Other',
}

export function childName(e: Pick<Enquiry, 'childFirstName' | 'childLastName'>): string {
  return `${e.childFirstName} ${e.childLastName}`
}

export function parentName(e: Pick<Enquiry, 'parentFirstName' | 'parentLastName'>): string {
  return `${e.parentFirstName} ${e.parentLastName}`
}

/** Still being followed up. */
export function isOpen(status: EnquiryStatus): boolean {
  return status !== 'ADMITTED' && status !== 'CLOSED'
}

/** "10:30:00" to "10:30"; nothing when there is no time. */
export function shortTime(time: string | null): string {
  return time ? time.slice(0, 5) : ''
}

/** The day after a YYYY-MM-DD, as YYYY-MM-DD. */
function nextDay(day: string): string {
  const d = new Date(`${day}T12:00:00`)
  d.setDate(d.getDate() + 1)
  return localToday(d)
}

/** "Visit today 10:30", "Visit tomorrow", "Visit 05-11-2026", or "Visit was 28-10-2026". */
export function visitLine(e: Pick<Enquiry, 'status' | 'visitOn' | 'visitTime'>, today: string = localToday()): string | null {
  if (e.status !== 'VISIT_BOOKED' || !e.visitOn) return null
  const at = e.visitTime ? ` ${shortTime(e.visitTime)}` : ''
  if (e.visitOn === today) return `Visit today${at}`
  if (e.visitOn === nextDay(today)) return `Visit tomorrow${at}`
  if (e.visitOn < today) return `Visit was ${showDate(e.visitOn)}`
  return `Visit ${showDate(e.visitOn)}${at}`
}

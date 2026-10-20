import type { Enquiry, EnquirySource, EnquiryStatus, Relationship } from '@/api/types'
import type { BadgeTone } from '@/components/ui/Badge'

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

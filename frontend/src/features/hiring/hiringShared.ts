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

export function conflictOr(err: unknown, fallback: string, conflict: string = CONFLICT): string {
  return err instanceof ApiError && err.status === 409 ? conflict : errorText(err, fallback)
}

/** The message when someone else changed or removed the question first (409). */
export const QUESTION_CONFLICT = 'Someone else changed this question. Reload to see their changes.'

/**
 * The message for a candidate after a round (owner, 2026-12-16): in our own words, with the round's own name, the post
 * and the school; never marks or the interviewer's notes. The office copies it or opens it in WhatsApp; the app sends
 * nothing itself.
 */
export function roundMessage(r: { roundName: string; result: 'PASSED' | 'FAILED' | 'ON_HOLD' }, c: { firstName: string; appliedFor: string },
  school: string): string {
  const opening = `Dear ${c.firstName}, thank you for attending the ${r.roundName} for the post of ${c.appliedFor} at ${school}.`
  const outcome = r.result === 'PASSED'
    ? 'We are happy to let you know that you have cleared this round. We will contact you about the next step.'
    : r.result === 'ON_HOLD'
      ? 'Your result for this round is on hold for now. We will let you know as soon as we can.'
      : 'After careful thought, we will not be taking your application further at this time. We wish you every success.'
  return `${opening} ${outcome}\n\n${school}`
}

/** A phone number as WhatsApp wants it: digits only, with India's 91 when the number has no country code. */
export function whatsappNumber(phone: string): string {
  const digits = phone.replace(/\D/g, '')
  return digits.length === 10 ? `91${digits}` : digits
}

/** What the offer letter says for the probation: "1 month", "6 months". */
export function probationText(months: number): string {
  return months === 1 ? '1 month' : `${months} months`
}

/** The day a candidate agreed to the notice, in India's time: "16 Dec 2026". */
export function consentDay(at: string): string {
  return new Date(at).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'Asia/Kolkata' })
}

/** A file's size for people: "820 KB", "2.4 MB". */
export function fileSize(bytes: number): string {
  return bytes < 1024 * 1024 ? `${Math.max(1, Math.round(bytes / 1024))} KB` : `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

/** Whether the browser can print this kind of file itself (a PDF or a photo; not Word). */
export function canPrint(contentType: string): boolean {
  return contentType === 'application/pdf' || contentType.startsWith('image/')
}

/** Prints a photo of a paper, filling the page, in a hidden frame (as printPdf does for PDFs). */
export function printImage(blob: Blob): void {
  const url = URL.createObjectURL(blob)
  const frame = document.createElement('iframe')
  frame.setAttribute('aria-hidden', 'true')
  frame.tabIndex = -1
  Object.assign(frame.style, { position: 'fixed', width: '0', height: '0', border: '0', visibility: 'hidden' })
  document.body.appendChild(frame)
  const doc = frame.contentDocument
  if (!doc) { window.open(url, '_blank', 'noopener'); return }
  doc.open()
  doc.write('<!doctype html><title>Question paper</title><style>@page{margin:10mm}html,body{margin:0}img{width:100%;height:auto}</style><img alt="">')
  doc.close()
  const img = doc.querySelector('img')!
  img.onload = () => {
    try {
      frame.contentWindow?.focus()
      frame.contentWindow?.print()
    } catch {
      window.open(url, '_blank', 'noopener')
    }
    window.setTimeout(() => { frame.remove(); URL.revokeObjectURL(url) }, 60_000)
  }
  img.src = url
}

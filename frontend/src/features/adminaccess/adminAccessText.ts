import type { AdminAccessAdmin } from '@/api/endpoints/adminAccess'

/* Admin access: small pieces of wording, kept apart from the page so it exports components only. */

/** What an admin has, in a few words, for the table. */
export function summary(admin: AdminAccessAdmin, total: number): string {
  if (admin.everything) return 'Everything'
  const count = admin.features.length
  return count === 0 ? 'Only the basics' : `${count} of ${total} permissions`
}

/** "Bilal Office" → first name "Bilal", last name "Office"; one word is a first name only. */
export function splitName(name: string): { firstName: string; lastName: string } {
  const words = name.trim().split(/\s+/).filter(Boolean)
  if (words.length <= 1) return { firstName: words[0] ?? '', lastName: '' }
  return { firstName: words.slice(0, -1).join(' '), lastName: words[words.length - 1]! }
}

/** "N students and N staff have no campus": a branch admin will not see them (owner, 2026-12-01). */
export function noCampusWarning({ students, staff }: { students: number; staff: number }): string {
  const people = (n: number, one: string, many: string) => `${n} ${n === 1 ? one : many}`
  return `${people(students, 'student', 'students')} and ${people(staff, 'staff member', 'staff')} have no campus. `
    + 'An admin of one campus will not see them: give them a campus first.'
}

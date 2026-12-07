import type { NewPrincipal } from '@/api/endpoints/platform'

/** A blank principal, and what is missing before sending (owner, 2026-12-07). */
export const EMPTY_PRINCIPAL: NewPrincipal = { firstName: '', lastName: '', gender: 'FEMALE', phone: '', email: '', password: '' }

export function principalProblem(p: NewPrincipal): string | null {
  if (!p.firstName.trim() || !p.lastName.trim()) return "Enter the principal's first and last name."
  if (!p.phone.trim()) return "Enter the principal's phone number."
  if (!/^\S+@\S+\.\S+$/.test(p.email.trim())) return 'Enter a valid sign-in email.'
  if (p.password.length < 10) return 'The password needs at least 10 characters.'
  return null
}

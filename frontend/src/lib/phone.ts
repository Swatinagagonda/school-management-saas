/**
 * Mirrors the server's @PhoneNumber: digits with optional spaces, dashes,
 * brackets and one leading +, holding 7 to 15 digits. Blank is left to the
 * "required" check.
 *
 * Counting digits is what stops a doubled number ("+91 98450 12345+91 98450
 * 12345") from passing, which a characters-only pattern let through.
 */
export function isPhoneNumber(value: string): boolean {
  const trimmed = value.trim()
  if (trimmed === '') return true
  if (!/^\+?[0-9 ()-]+$/.test(trimmed)) return false
  const digits = trimmed.replace(/\D/g, '').length
  return digits >= 7 && digits <= 15
}

export const PHONE_MESSAGE = 'Enter a valid phone number (7 to 15 digits)'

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

/**
 * A phone number as people read one: "+919845020111" is "+91 98450 20111",
 * "9845011111" is "98450 11111". Anything else -- a landline, a number from
 * abroad -- is shown as it was typed.
 */
export function showPhone(value: string | null | undefined): string {
  if (!value) return ''
  const digits = value.replace(/\D/g, '')
  const mobile = (ten: string) => `${ten.slice(0, 5)} ${ten.slice(5)}`
  if (/^\+?91\d{10}$/.test(value.replace(/[\s-]/g, '')) && digits.length === 12) {
    return `+91 ${mobile(digits.slice(2))}`
  }
  if (/^[6-9]\d{9}$/.test(value.replace(/[\s-]/g, ''))) {
    return mobile(digits)
  }
  return value
}

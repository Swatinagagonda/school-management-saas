/**
 * Money helpers.
 *
 * Amounts cross the wire as STRINGS and stay strings everywhere except the one
 * place a comparison is unavoidable. Parsing "4999.99" into a JavaScript number
 * is exactly the precision loss that BigDecimal and NUMERIC(12,2) exist to
 * prevent on the server, so we do not casually undo it in the browser.
 */

/**
 * The currency every amount on screen is in: the signed-in school's.
 *
 * Set once when the session loads (and again if the school changes it), rather
 * than threaded through forty call sites. A school keeps its books in exactly
 * one currency, so there is never a second value to pass.
 */
let currentCurrency = 'INR'

export function setMoneyCurrency(code: string | null | undefined): void {
  currentCurrency = code && /^[A-Z]{3}$/.test(code) ? code : 'INR'
}

/** "₹", "$", "Rs" -- whatever the browser knows for the code, else the code itself. */
function symbolFor(code: string): string {
  if (code === 'INR') return '₹'
  try {
    const part = new Intl.NumberFormat('en', { style: 'currency', currency: code, currencyDisplay: 'narrowSymbol' })
      .formatToParts(0)
      .find((p) => p.type === 'currency')
    return part?.value ?? code
  } catch {
    return code
  }
}

/**
 * Groups the whole-number digits.
 *
 * Rupees use the Indian system -- the last three digits, then pairs:
 * 1,00,000 is one lakh and 1,00,00,000 one crore. Everything else groups in
 * threes. Done on the digit string, never through a Number, for the reason at
 * the top of this file.
 */
function group(whole: string, indian: boolean): string {
  if (!indian || whole.length <= 3) {
    return whole.replace(/\B(?=(\d{3})+(?!\d))/g, ',')
  }
  const lastThree = whole.slice(-3)
  const rest = whole.slice(0, -3).replace(/\B(?=(\d{2})+(?!\d))/g, ',')
  return `${rest},${lastThree}`
}

/**
 * Formats an amount string for display: "₹1,00,000.00", "-₹2,500.00".
 *
 * `currency` overrides the school's, for the rare screen that shows another.
 */
export function formatMoney(amount: string | null | undefined, currency: string = currentCurrency): string {
  if (amount === null || amount === undefined || amount === '') return '—'

  const negative = amount.trimStart().startsWith('-')
  const digits = amount.trim().replace('-', '')
  const [whole = '0', fraction = '00'] = digits.split('.')

  const grouped = group(whole.replace(/^0+(?=\d)/, '') || '0', currency === 'INR')
  return `${negative ? '-' : ''}${symbolFor(currency)}${grouped}.${fraction.padEnd(2, '0').slice(0, 2)}`
}

/** "₹2,500" for a whole amount, "₹2,500.50" otherwise: for short lines such as "Paid ₹2,500". */
export function formatMoneyShort(amount: string | null | undefined, currency: string = currentCurrency): string {
  return formatMoney(amount, currency).replace(/\.00$/, '')
}

/**
 * Compares two amount strings without going through a float.
 *
 * Returns a negative number, zero, or a positive number, like a comparator.
 * Used only for display decisions -- never for arithmetic, which stays on the
 * server.
 */
export function compareMoney(a: string, b: string): number {
  const scale = (value: string) => {
    const negative = value.startsWith('-')
    const [whole = '0', fraction = ''] = value.replace('-', '').split('.')
    // Integer paisa, so the comparison is exact.
    const paisa = BigInt(whole) * 100n + BigInt(fraction.padEnd(2, '0').slice(0, 2) || '0')
    return negative ? -paisa : paisa
  }

  const left = scale(a)
  const right = scale(b)
  return left === right ? 0 : left < right ? -1 : 1
}

/** Whether an amount string is greater than zero. */
export function isPositive(amount: string): boolean {
  return compareMoney(amount, '0') > 0
}

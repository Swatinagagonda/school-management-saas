/**
 * Money helpers.
 *
 * Amounts cross the wire as STRINGS and stay strings everywhere except the one
 * place a comparison is unavoidable. Parsing "4999.99" into a JavaScript number
 * is exactly the precision loss that BigDecimal and NUMERIC(12,2) exist to
 * prevent on the server, so we do not casually undo it in the browser.
 */

/** Formats an amount string for display, with thousands separators. */
export function formatMoney(amount: string | null | undefined): string {
  if (amount === null || amount === undefined || amount === '') return '—'

  const negative = amount.trimStart().startsWith('-')
  const digits = amount.replace('-', '')
  const [whole = '0', fraction = '00'] = digits.split('.')

  const grouped = whole.replace(/\B(?=(\d{3})+(?!\d))/g, ',')
  return `${negative ? '-' : ''}${grouped}.${fraction.padEnd(2, '0').slice(0, 2)}`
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

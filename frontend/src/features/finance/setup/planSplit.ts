/**
 * What a plan's parts look like for a yearly amount (owner, 2026-12-07), for the screen only; the server bills.
 * Same rule as the server: each part rounded down to the paisa, the leftover in the last part. Works in paise
 * (whole numbers), so no floating-point money.
 */
export function splitPaise(amount: string, parts: number): number[] {
  const [rupees, paise = '0'] = amount.split('.')
  const total = Number(rupees) * 100 + Number(paise.padEnd(2, '0').slice(0, 2))
  const each = Math.floor(total / parts)
  return Array.from({ length: parts }, (_, i) => (i < parts - 1 ? each : total - each * (parts - 1)))
}

/** Paise as a money string, "4150.07". */
export function paiseToAmount(paise: number): string {
  return `${Math.floor(paise / 100)}.${String(paise % 100).padStart(2, '0')}`
}

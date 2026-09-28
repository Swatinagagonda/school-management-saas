function pad(n: number): string {
  return String(n).padStart(2, '0')
}

/**
 * Today's date where the user is, as "2026-09-29".
 *
 * Not `new Date().toISOString().slice(0, 10)`: that is today in UTC, which in
 * India is still yesterday until 5:30 in the morning -- so a payment taken at
 * 00:18 was missing from "today's receipts", and attendance opened early
 * defaulted to the day before.
 */
export function localToday(now: Date = new Date()): string {
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
}

/** This month where the user is, as "2026-09". */
export function localMonth(now: Date = new Date()): string {
  return localToday(now).slice(0, 7)
}

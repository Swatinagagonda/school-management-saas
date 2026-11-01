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

/** A bare date is read as local midnight, so it never shows as the day before west of Greenwich. */
function parse(value: string): Date {
  return /^\d{4}-\d{2}-\d{2}$/.test(value) ? new Date(`${value}T00:00:00`) : new Date(value)
}

/**
 * A date as Indian schools write it: "28-10-2026". Empty for none; anything
 * that is not a date is shown as it came.
 */
export function showDate(value: string | null | undefined): string {
  if (!value) return ''
  const date = parse(value)
  if (Number.isNaN(date.getTime())) return value
  return `${pad(date.getDate())}-${pad(date.getMonth() + 1)}-${date.getFullYear()}`
}

/** A moment: "16-10-2026, 12:56 pm", in the user's own time. */
export function showDateTime(value: string | null | undefined): string {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  const time = date.toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit', hour12: true })
  return `${showDate(value)}, ${time.replace(/\s?(AM|PM)$/i, (m) => ' ' + m.trim().toLowerCase())}`
}

/**
 * The same three letters for every month (owner, 2026-11-02): the browser's Indian English writes "Sept",
 * which sat oddly beside "Oct" and "Nov".
 */
const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec']

/** A billing month: "2026-10" is "Oct 2026". */
export function showMonth(value: string | null | undefined): string {
  if (!value) return ''
  const match = /^(\d{4})-(\d{2})$/.exec(value)
  if (!match) return value
  return `${MONTHS[Number(match[2]) - 1]} ${match[1]}`
}

/** "16 Oct 2026": for headings and lists where a friendlier date reads better. */
export function showDay(value: string | null | undefined): string {
  if (!value) return ''
  const date = parse(value)
  if (Number.isNaN(date.getTime())) return value
  return `${date.getDate()} ${MONTHS[date.getMonth()]} ${date.getFullYear()}`
}

const WEEKDAYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat']

/** "3 Nov", "Mon, 3 Nov", "3 Nov 2026": short dates for rows, with the same month names as everywhere else. */
export function dayMonth(date: Date, options: { weekday?: boolean; year?: boolean } = {}): string {
  const text = `${date.getDate()} ${MONTHS[date.getMonth()]}${options.year ? ` ${date.getFullYear()}` : ''}`
  return options.weekday ? `${WEEKDAYS[date.getDay()]}, ${text}` : text
}

/** "October": a month's full name, from "2026-10". */
export function monthName(value: string): string {
  const month = Number(value.slice(5, 7))
  return ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'][month - 1] ?? value
}

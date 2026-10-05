import type { DayCash } from '@/api/types'

/** The wording shared by the screen and the printed sheet. */
export const DATED_NOTE =
  'Shows the payments, expenses and staff loan repayments dated this day. Anything entered later with this date appears here too.'
export const HAND_OVER_TITLE = 'Cash for the day, to hand over'
export const HAND_OVER_NOTE =
  "This day's cash only: cash taken minus cash paid out. It is not the total in the drawer, and UPI, card, cheque and bank transfers are not in it."

/** Whether the day has anything beyond fee receipts to show. */
export function hasDayCash(day: DayCash | undefined): boolean {
  return Boolean(day && (day.people.length > 0 || day.expenses.length > 0 || day.repayments.length > 0))
}

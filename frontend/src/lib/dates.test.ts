import { describe, expect, it } from 'vitest'
import { dayMonth, localMonth, localToday, showDate, showDateTime, showMonth } from './dates'

describe('localToday', () => {
  it('uses the local calendar day, not the UTC one', () => {
    // 00:18 on 1 October, local time: UTC may still say 30 September.
    const justAfterMidnight = new Date(2026, 9, 1, 0, 18)
    expect(localToday(justAfterMidnight)).toBe('2026-10-01')
    expect(localMonth(justAfterMidnight)).toBe('2026-10')
  })

  it('pads single-digit months and days', () => {
    expect(localToday(new Date(2027, 0, 5, 12))).toBe('2027-01-05')
  })
})

describe('dates as people read them', () => {
  it('shows a date day first, as Indian schools write it', () => {
    expect(showDate('2026-10-28')).toBe('28-10-2026')
    expect(showDate('2015-01-05')).toBe('05-01-2015')
    expect(showDate(null)).toBe('')
    expect(showDate('not a date')).toBe('not a date')
  })

  it('shows a moment with the time in am and pm, never the American month first', () => {
    const moment = new Date(2026, 9, 16, 12, 56).toISOString()
    expect(showDateTime(moment)).toBe('16-10-2026, 12:56 pm')
    expect(showDateTime(new Date(2026, 9, 16, 9, 5).toISOString())).toBe('16-10-2026, 9:05 am')
  })

  it('shows a billing month by name', () => {
    expect(showMonth('2026-10')).toBe('Oct 2026')
    expect(showMonth('Term 1')).toBe('Term 1')
    // The same three letters for every month: "Sep", never the browser's "Sept".
    expect(showMonth('2026-09')).toBe('Sep 2026')
  })

  it('writes short dates for rows with the same month names', () => {
    expect(dayMonth(new Date(2026, 8, 7))).toBe('7 Sep')
    expect(dayMonth(new Date(2026, 8, 7), { weekday: true })).toBe('Mon, 7 Sep')
    expect(dayMonth(new Date(2026, 8, 7), { year: true })).toBe('7 Sep 2026')
  })
})

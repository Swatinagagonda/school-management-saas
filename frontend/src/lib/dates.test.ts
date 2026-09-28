import { describe, expect, it } from 'vitest'
import { localMonth, localToday } from './dates'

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

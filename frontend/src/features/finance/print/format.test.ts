import { describe, expect, it } from 'vitest'
import { dayBefore, describeLateFee, methodLabel, monthLabel, printDate } from './format'

describe('print formatting', () => {
  it('writes dates day first, as receipts in India do', () => {
    expect(printDate('2026-04-06')).toBe('06/04/2026')
    expect(printDate(null)).toBe('')
  })

  it('finds the day before, across a month end', () => {
    expect(dayBefore('2026-04-16')).toBe('2026-04-15')
    expect(dayBefore('2026-03-01')).toBe('2026-02-28')
  })

  it('names the billing month', () => {
    expect(monthLabel('2026-09')).toBe('September 2026')
  })

  it('labels payment methods in plain words', () => {
    expect(methodLabel('BANK_TRANSFER')).toBe('Bank transfer')
    expect(methodLabel('ONLINE')).toBe('Online / UPI')
  })

  it('describes each kind of late-fee rule in one sentence', () => {
    expect(describeLateFee({ mode: 'NONE', amount: '0.00', graceDays: 0 })).toBeNull()
    expect(describeLateFee({ mode: 'FIXED', amount: '200.00', graceDays: 0 })).toBe(
      'A late fee of ₹200.00 is added if paid after the due date.',
    )
    expect(describeLateFee({ mode: 'FIXED', amount: '200.00', graceDays: 5 })).toBe(
      'A late fee of ₹200.00 is added if paid more than 5 days after the due date.',
    )
    expect(describeLateFee({ mode: 'PER_DAY', amount: '10.00', graceDays: 1, max: '500.00' })).toBe(
      'A late fee of ₹10.00 a day is added for each day after the first 1 day past the due date, up to ₹500.00 in all.',
    )
  })
})

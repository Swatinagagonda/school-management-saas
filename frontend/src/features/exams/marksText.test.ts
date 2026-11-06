import { describe, expect, it } from 'vitest'
import { marks, outcomeCounts } from './marksText'

describe('Marks and result counts as printed', () => {
  it('writes marks without the trailing .00', () => {
    expect(marks('93.00')).toBe('93')
    expect(marks('93.50')).toBe('93.5')
    expect(marks('100.00')).toBe('100')
    expect(marks(null)).toBe('—')
  })

  it('counts passed always, and failed, incomplete and no marks only when there are some', () => {
    expect(outcomeCounts([{ outcome: 'PASS' }, { outcome: 'PASS' }])).toBe('2 of 2 passed')
    expect(outcomeCounts([{ outcome: 'PASS' }, { outcome: 'FAIL' }, { outcome: 'INCOMPLETE' }]))
      .toBe('1 passed, 1 failed, 1 incomplete (of 3)')
  })
})

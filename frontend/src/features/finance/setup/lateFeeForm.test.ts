import { describe, expect, it } from 'vitest'
import { type LateFeeForm, validateLateFee } from './lateFeeForm'

const BLANK: LateFeeForm = {
  lateFeeMode: 'NONE', lateFeeAmount: '', lateFeeGraceDays: '0', lateFeeMax: '',
  bankName: '', bankAccountName: '', bankAccountNumber: '', bankIfsc: '', bankBranch: '', upiId: '', voucherNote: '',
}

describe('late fee settings validation', () => {
  it('accepts no late fee and no bank details', () => {
    expect(validateLateFee(BLANK)).toBeNull()
  })

  it('needs an amount above zero once a late fee is chosen', () => {
    expect(validateLateFee({ ...BLANK, lateFeeMode: 'FIXED', lateFeeAmount: '0' })).toMatch(/greater than zero/)
    expect(validateLateFee({ ...BLANK, lateFeeMode: 'FIXED', lateFeeAmount: '150' })).toBeNull()
  })

  it('checks grace days and the per-day maximum', () => {
    const daily = { ...BLANK, lateFeeMode: 'PER_DAY', lateFeeAmount: '10' }
    expect(validateLateFee({ ...daily, lateFeeGraceDays: '400' })).toMatch(/0 to 365/)
    expect(validateLateFee({ ...daily, lateFeeGraceDays: 'five' })).toMatch(/whole number/)
    expect(validateLateFee({ ...daily, lateFeeMax: '-5' })).toMatch(/maximum/)
    expect(validateLateFee({ ...daily, lateFeeMax: '500' })).toBeNull()
  })

  it('catches a mistyped IFSC, UPI ID or account number', () => {
    expect(validateLateFee({ ...BLANK, bankIfsc: 'SBIN001234' })).toMatch(/IFSC/)
    expect(validateLateFee({ ...BLANK, bankIfsc: 'sbin0001234' })).toBeNull()
    expect(validateLateFee({ ...BLANK, upiId: 'school' })).toMatch(/UPI/)
    expect(validateLateFee({ ...BLANK, bankAccountNumber: '12ab34' })).toMatch(/digits/)
  })
})

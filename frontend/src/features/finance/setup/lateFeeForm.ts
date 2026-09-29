import type { FeeSettingsRequest } from '@/api/types'
import { isAmount } from './labels'

const IFSC = /^[A-Za-z]{4}0[A-Za-z0-9]{6}$/
const UPI = /^[A-Za-z0-9._-]{2,60}@[A-Za-z]{2,20}$/

/** The late-fee settings form: every field as typed. */
export type LateFeeForm = Record<keyof FeeSettingsRequest, string>

/** What is wrong with the form, in words; null when it can be saved. */
export function validateLateFee(form: LateFeeForm): string | null {
  if (form.lateFeeMode !== 'NONE') {
    if (!isAmount(form.lateFeeAmount) || Number(form.lateFeeAmount) <= 0) {
      return 'Enter the late fee as an amount greater than zero.'
    }
    const grace = Number(form.lateFeeGraceDays)
    if (!/^\d{1,3}$/.test(form.lateFeeGraceDays) || grace > 365) {
      return 'Grace days must be a whole number from 0 to 365.'
    }
    if (form.lateFeeMode === 'PER_DAY' && form.lateFeeMax && (!isAmount(form.lateFeeMax) || Number(form.lateFeeMax) <= 0)) {
      return 'The maximum must be an amount greater than zero, or left blank.'
    }
  }
  if (form.bankIfsc.trim() && !IFSC.test(form.bankIfsc.trim())) return 'An IFSC looks like SBIN0001234.'
  if (form.upiId.trim() && !UPI.test(form.upiId.trim())) return 'A UPI ID looks like school@okaxis.'
  if (form.bankAccountNumber.trim() && !/^[0-9 ]{6,40}$/.test(form.bankAccountNumber.trim())) {
    return 'An account number is digits only.'
  }
  return null
}

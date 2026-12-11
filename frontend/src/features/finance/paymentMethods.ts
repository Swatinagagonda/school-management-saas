import type { PaymentMethod } from '@/api/types'

/** How a family can pay, in the order the office uses most (owner, 2026-12-11). */
export const PAYMENT_METHODS: { value: PaymentMethod; label: string }[] = [
  { value: 'CASH', label: 'Cash' },
  { value: 'ONLINE', label: 'UPI / Online' },
  { value: 'CHEQUE', label: 'Cheque' },
  { value: 'CARD', label: 'Card' },
  { value: 'BANK_TRANSFER', label: 'Bank transfer' },
]

/** Methods the server refuses without a reference number. */
export const NEEDS_REFERENCE: PaymentMethod[] = ['CHEQUE', 'BANK_TRANSFER', 'ONLINE']

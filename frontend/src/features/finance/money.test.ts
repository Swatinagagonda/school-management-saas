import { afterEach, describe, expect, it } from 'vitest'
import { compareMoney, formatMoney, setMoneyCurrency } from './money'

describe('formatMoney', () => {
  afterEach(() => setMoneyCurrency('INR'))

  it('groups rupees in lakhs and crores', () => {
    expect(formatMoney('100000')).toBe('₹1,00,000.00')
    expect(formatMoney('12345678.5')).toBe('₹1,23,45,678.50')
    expect(formatMoney('999')).toBe('₹999.00')
    expect(formatMoney('1000')).toBe('₹1,000.00')
    expect(formatMoney('0')).toBe('₹0.00')
  })

  it('puts the minus sign before the symbol', () => {
    expect(formatMoney('-3000.00')).toBe('-₹3,000.00')
  })

  it('shows a dash for a missing amount', () => {
    expect(formatMoney(null)).toBe('—')
    expect(formatMoney(undefined)).toBe('—')
    expect(formatMoney('')).toBe('—')
  })

  it('never loses paise to floating point', () => {
    expect(formatMoney('9999999999.99')).toBe('₹9,99,99,99,999.99')
  })

  it('groups other currencies in thousands', () => {
    setMoneyCurrency('USD')
    expect(formatMoney('100000')).toBe('$100,000.00')
  })

  it('falls back to rupees for a missing or malformed code', () => {
    setMoneyCurrency(undefined)
    expect(formatMoney('1')).toBe('₹1.00')
    setMoneyCurrency('rupees')
    expect(formatMoney('1')).toBe('₹1.00')
  })
})

describe('compareMoney', () => {
  it('compares exactly', () => {
    expect(compareMoney('0.10', '0.1')).toBe(0)
    expect(compareMoney('10.01', '10.1')).toBeLessThan(0)
    expect(compareMoney('-1', '0')).toBeLessThan(0)
  })
})

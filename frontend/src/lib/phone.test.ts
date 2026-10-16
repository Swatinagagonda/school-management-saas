import { describe, expect, it } from 'vitest'
import { isPhoneNumber, showPhone } from './phone'

describe('isPhoneNumber', () => {
  it.each(['+91 98450 12345', '09845012345', '98450-12345', '(080) 2345 6789', ''])('accepts %j', (v) => {
    expect(isPhoneNumber(v)).toBe(true)
  })

  it.each(['+91 98450 12345+91 98450 12345', '123456', '1234567890123456', '98450 abc 12345'])('refuses %j', (v) => {
    expect(isPhoneNumber(v)).toBe(false)
  })
})

describe('showPhone', () => {
  it('spaces an Indian mobile number as people read it', () => {
    expect(showPhone('+919845020111')).toBe('+91 98450 20111')
    expect(showPhone('+91 98450-20111')).toBe('+91 98450 20111')
    expect(showPhone('9845011111')).toBe('98450 11111')
  })

  it('leaves a landline, a number from abroad or nothing as it was', () => {
    expect(showPhone('0821 234567')).toBe('0821 234567')
    expect(showPhone('+44 20 7946 0958')).toBe('+44 20 7946 0958')
    expect(showPhone(null)).toBe('')
  })
})

import { describe, expect, it } from 'vitest'
import { isPhoneNumber } from './phone'

describe('isPhoneNumber', () => {
  it.each(['+91 98450 12345', '09845012345', '98450-12345', '(080) 2345 6789', ''])('accepts %j', (v) => {
    expect(isPhoneNumber(v)).toBe(true)
  })

  it.each(['+91 98450 12345+91 98450 12345', '123456', '1234567890123456', '98450 abc 12345'])('refuses %j', (v) => {
    expect(isPhoneNumber(v)).toBe(false)
  })
})

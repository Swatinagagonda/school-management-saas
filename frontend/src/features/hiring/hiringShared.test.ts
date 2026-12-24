import { describe, expect, it } from 'vitest'
import { probationText, roundMessage, whatsappNumber } from './hiringShared'

const meena = { firstName: 'Meena', appliedFor: 'Mathematics teacher' }

/* Owner, 2026-12-16: a ready-to-send message after a round, in our own words, with the round's own name. */
describe('Round message', () => {
  it('passed, on hold and not taken further, each with the round, the post and the school; never marks or notes', () => {
    const passed = roundMessage({ roundName: 'Demo lesson', result: 'PASSED' }, meena, 'Greenfield School')
    expect(passed).toContain('Dear Meena, thank you for attending the Demo lesson for the post of Mathematics teacher at Greenfield School.')
    expect(passed).toContain('you have cleared this round')
    expect(passed.endsWith('\n\nGreenfield School')).toBe(true)
    expect(roundMessage({ roundName: 'Written test', result: 'ON_HOLD' }, meena, 'Greenfield School')).toContain('on hold for now')
    const failed = roundMessage({ roundName: 'Written test', result: 'FAILED' }, meena, 'Greenfield School')
    expect(failed).toContain('we will not be taking your application further at this time')
    expect(failed).not.toMatch(/fail|marks|score/i)
  })

  it('a WhatsApp number: digits only, with 91 added to a 10-digit Indian number', () => {
    expect(whatsappNumber('+91 98450 00111')).toBe('919845000111')
    expect(whatsappNumber('98450-00111')).toBe('919845000111')
  })
})

describe('probationText', () => {
  it('reads as months on the letter', () => {
    expect(probationText(1)).toBe('1 month')
    expect(probationText(6)).toBe('6 months')
  })
})

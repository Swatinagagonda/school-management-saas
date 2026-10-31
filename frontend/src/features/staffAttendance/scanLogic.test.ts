import { describe, expect, it } from 'vitest'
import type { ScanResult } from '@/api/types'
import { countLabel, flashKind, isOurCard, RepeatGuard } from './scanLogic'

const CARD = `SMSTAFF1:${'a1'.repeat(16)}`

function result(outcome: ScanResult['outcome'], status?: ScanResult['status']): ScanResult {
  return { outcome, status, atSchoolToday: 1, message: '' }
}

describe('scan logic', () => {
  it('recognises only our card format', () => {
    expect(isOurCard(CARD)).toBe(true)
    expect(isOurCard(` ${CARD} `)).toBe(true)
    expect(isOurCard('upi://pay?pa=shop@okaxis')).toBe(false)
    expect(isOurCard('SMSTAFF1:1234')).toBe(false)
  })

  it('recognises the new ID card: its link to the verify page, in capitals or not, from any site', () => {
    expect(isOurCard(`HTTPS://APP.SCHOOLSOFT.IN/V/${'A1'.repeat(16)}`)).toBe(true)
    expect(isOurCard(`http://localhost:5173/v/${'a1'.repeat(16)}`)).toBe(true)
    expect(isOurCard(`https://example.in/school/V/${'A1'.repeat(16)}/`)).toBe(true)
    expect(isOurCard('https://shop.in/v/1234')).toBe(false)
    expect(isOurCard(`https://shop.in/product/${'a1'.repeat(16)}`)).toBe(false)
    expect(isOurCard(`ftp://x.in/v/${'a1'.repeat(16)}`)).toBe(false)
  })

  it('ignores a card held in front of the camera, but lets the next card straight through', () => {
    const guard = new RepeatGuard(4000)
    expect(guard.accept(CARD, 0)).toBe(true)
    expect(guard.accept(CARD, 100)).toBe(false)
    expect(guard.accept(CARD, 3900)).toBe(false)
    expect(guard.accept('other', 150)).toBe(true)
    expect(guard.accept(CARD, 4100)).toBe(true)
  })

  it('shows green for in, amber for already marked, red for refused', () => {
    expect(flashKind(result('MARKED', 'PRESENT'))).toBe('present')
    expect(flashKind(result('MARKED', 'LATE'))).toBe('late')
    expect(flashKind(result('ALREADY_MARKED', 'PRESENT'))).toBe('duplicate')
    expect(flashKind(result('UNKNOWN_CARD'))).toBe('refused')
    expect(flashKind(result('BLOCKED'))).toBe('refused')
    expect(flashKind(result('NOT_ACTIVE'))).toBe('refused')
    expect(flashKind(result('CARD_SWITCHED_OFF'))).toBe('refused')
    expect(flashKind(result('OLD_CARD'))).toBe('refused')
  })

  it('words the running count', () => {
    expect(countLabel(14)).toBe('14 marked present today')
  })
})

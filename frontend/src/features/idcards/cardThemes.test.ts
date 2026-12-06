import { describe, expect, it } from 'vitest'
import { CARD_THEMES, contrast, themeOf } from './cardThemes'

describe('ID card colour themes (easy flow step 3, 2026-12-06)', () => {
  it('eight themes, each with its own name and four "#RRGGBB" colours', () => {
    expect(CARD_THEMES).toHaveLength(8)
    expect(new Set(CARD_THEMES.map((t) => t.name)).size).toBe(8)
    expect(new Set(CARD_THEMES.map((t) => t.id)).size).toBe(8)
    for (const t of CARD_THEMES) {
      for (const c of [t.mainColour, t.secondColour, t.textColour, t.backgroundColour]) expect(c).toMatch(/^#[0-9A-F]{6}$/)
    }
  })

  it('every theme passes the readable-text rule the server checks (contrast at least 4.5), gradient included', () => {
    for (const t of CARD_THEMES) {
      expect(contrast(t.textColour, t.backgroundColour), `${t.name}: text on the background`).toBeGreaterThanOrEqual(4.5)
      expect(contrast(t.textColour, t.secondColour), `${t.name}: text on a gradient's far end`).toBeGreaterThanOrEqual(4.5)
      expect(contrast('#FFFFFF', t.mainColour), `${t.name}: white writing on the band`).toBeGreaterThanOrEqual(4.5)
    }
  })

  it('works contrast out as the server does: black on white is 21, a colour on itself is 1', () => {
    expect(contrast('#000000', '#FFFFFF')).toBeCloseTo(21, 5)
    expect(contrast('#7A1F2B', '#7A1F2B')).toBe(1)
  })

  it('a theme shows as chosen only when all four colours are exactly its own; missing colours count as the defaults', () => {
    const forest = CARD_THEMES.find((t) => t.id === 'FOREST')!
    expect(themeOf({ ...forest })?.id).toBe('FOREST')
    expect(themeOf({ ...forest, textColour: '#10261b' })).toBeNull()
    expect(themeOf({ mainColour: '#0d2b54' })?.id).toBe('NAVY_GOLD')
    expect(themeOf({ mainColour: '#123456' })).toBeNull()
  })
})

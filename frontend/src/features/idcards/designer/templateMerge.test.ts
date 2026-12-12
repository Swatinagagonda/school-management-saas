import { describe, expect, it } from 'vitest'
import type { CardLayer, CardLayout } from '@/api/endpoints/idCardDesign'
import { mergeTemplate } from './templateMerge'

const layer = (id: string, extra: Partial<CardLayer> = {}) => ({ id, type: 'RECT', name: id, x: 0, y: 0, w: 10, h: 10, ...extra }) as CardLayer
const card = (front: CardLayer[], back: CardLayer[] | null = null) =>
  ({ widthMm: 53.98, heightMm: 85.6, cornerMm: 3, background: '#FFFFFF', font: 'NOTO_SANS', front, back }) as CardLayout

/* Owner, 2026-12-12: a template card's colours and details change, and what was moved by hand stays. */
describe('a template drawn again after its colours or details change', () => {
  it('keeps what was moved, typed, deleted or added by hand; the rest follows the new drawing', () => {
    const before = card([layer('Band', { fill: '#0D2B54' }), layer('Photo', { x: 5 }), layer('Roll no'), layer('Shape', { fill: '#0D2B54' })])
    const after = card([layer('Band', { fill: '#7A1F2B' }), layer('Photo', { x: 5 }), layer('Roll no'), layer('Shape', { fill: '#7A1F2B' }), layer('Blood group')])
    const current = card([layer('Band', { fill: '#0D2B54' }), layer('Photo', { x: 20 }), layer('Shape', { fill: '#00AA00' }), layer('Mine', { fill: '#111827' })])
    const merged = mergeTemplate(before, after, current)
    expect(merged.front.map((l) => l.id)).toEqual(['Band', 'Photo', 'Shape', 'Blood group', 'Mine'])
    expect(merged.front.find((l) => l.id === 'Band')!.fill).toBe('#7A1F2B') // not touched by hand: new colour
    expect(merged.front.find((l) => l.id === 'Photo')!.x).toBe(20) // moved by hand: stays
    expect(merged.front.find((l) => l.id === 'Shape')!.fill).toBe('#00AA00') // recoloured by hand: stays
  })

  it('no back side chosen: the card has none', () => {
    const merged = mergeTemplate(card([], [layer('Rules')]), card([], null), card([], [layer('Rules')]))
    expect(merged.back).toBeNull()
  })
})

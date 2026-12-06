import { contrastWithWhite, MIN_CONTRAST, type IdCardDesignView, type IdCardKind, type IdCardStyleOptions } from '@/api/endpoints/idCardDesign'
import { CARD_THEMES } from './cardThemes'

const HEX = /^#[0-9A-Fa-f]{6}$/

/**
 * A new style's starting options (easy flow step 8, 2026-12-06): the school's own colour for this kind when it has a
 * readable one (else navy), with the matching theme's other colours or the usual gold, dark text on white; an upright
 * card, a round photo, the details the school prints now, and the back on with the signature line at the bottom.
 * Only "New style" uses these: saved styles and the ready-made designs keep their own.
 */
export function startingOptions(saved: IdCardDesignView, kind: IdCardKind): IdCardStyleOptions {
  const own = kind === 'STAFF' ? (saved.staffBrandColour ?? saved.brandColour) : saved.brandColour
  const main = own && HEX.test(own) && contrastWithWhite(own) >= MIN_CONTRAST ? own.toUpperCase() : '#0D2B54'
  const theme = CARD_THEMES.find((t) => t.mainColour === main)
  const now = kind === 'STAFF' ? saved.staffFields : saved.fields
  const allowed = kind === 'STAFF' ? saved.choices.staffFields : saved.choices.fields
  return {
    orientation: 'UPRIGHT',
    mainColour: main,
    secondColour: theme?.secondColour ?? '#F2B705',
    textColour: theme?.textColour ?? '#111827',
    backgroundColour: theme?.backgroundColour ?? '#FFFFFF',
    background: 'PLAIN',
    font: 'NOTO_SANS',
    details: now.length ? now : allowed,
    photoShape: 'ROUND',
    back: true,
    backDetails: ['RETURN_ADDRESS', 'PHONE', 'RULES', 'SIGNATURE_LINE'],
  }
}

/** "New student style", then "New student style 2" and on: the first name not used by a style of this kind. */
export function newStyleName(kind: IdCardKind, taken: string[]): string {
  const base = kind === 'STAFF' ? 'New staff style' : 'New student style'
  const used = new Set(taken.map((t) => t.toLowerCase()))
  for (let n = 1; ; n++) {
    const name = n === 1 ? base : `${base} ${n}`
    if (!used.has(name.toLowerCase())) return name
  }
}

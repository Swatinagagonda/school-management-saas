import type { IdCardStyleOptions } from '@/api/endpoints/idCardDesign'

/**
 * Ready colour themes for a card style (owner, 2026-12-06, easy flow step 3): our own names and colours. Each sets
 * the four colours at once: the main colour (the band, white writing on it), the second colour (the line under the
 * band and a gradient's far end), the text colour and the background. Every theme passes the readable-text rule the
 * server checks on save (WCAG contrast at least 4.5): text on the background, text on the second colour (so a
 * gradient reads too), and white on the main colour.
 */
export interface CardTheme {
  id: string
  name: string
  mainColour: string
  secondColour: string
  textColour: string
  backgroundColour: string
}

export const CARD_THEMES: CardTheme[] = [
  { id: 'NAVY_GOLD', name: 'Navy and gold', mainColour: '#0D2B54', secondColour: '#F2B705', textColour: '#111827', backgroundColour: '#FFFFFF' },
  { id: 'FOREST', name: 'Forest', mainColour: '#1F5130', secondColour: '#A7D7B0', textColour: '#10261A', backgroundColour: '#F4FAF5' },
  { id: 'MAROON', name: 'Maroon', mainColour: '#7A1F2B', secondColour: '#F3C9A5', textColour: '#2A0E12', backgroundColour: '#FFF8F3' },
  { id: 'ROYAL_BLUE', name: 'Royal blue', mainColour: '#1E3A8A', secondColour: '#BFD3FF', textColour: '#0F172A', backgroundColour: '#F5F8FF' },
  { id: 'TEAL', name: 'Teal', mainColour: '#0F5E63', secondColour: '#9ED9D5', textColour: '#0B2A2C', backgroundColour: '#F2FBFA' },
  { id: 'PLUM', name: 'Plum', mainColour: '#5B2A6E', secondColour: '#E2C6EE', textColour: '#241029', backgroundColour: '#FBF6FD' },
  { id: 'CHARCOAL', name: 'Charcoal', mainColour: '#2F3640', secondColour: '#D9DDE2', textColour: '#111317', backgroundColour: '#FFFFFF' },
  { id: 'SAFFRON', name: 'Saffron', mainColour: '#9A3412', secondColour: '#FDD9A0', textColour: '#2B1306', backgroundColour: '#FFFBF2' },
]

/** The colours a style prints in: its own, or the defaults the server fills in for any left out. */
export function coloursOf(options: IdCardStyleOptions) {
  return {
    mainColour: (options.mainColour ?? '#0D2B54').toUpperCase(),
    secondColour: (options.secondColour ?? '#F2B705').toUpperCase(),
    textColour: (options.textColour ?? '#111827').toUpperCase(),
    backgroundColour: (options.backgroundColour ?? '#FFFFFF').toUpperCase(),
  }
}

/** The theme whose four colours are exactly the style's, or null: one changed colour and no theme is shown. */
export function themeOf(options: IdCardStyleOptions): CardTheme | null {
  const now = coloursOf(options)
  return CARD_THEMES.find((t) => t.mainColour === now.mainColour && t.secondColour === now.secondColour
    && t.textColour === now.textColour && t.backgroundColour === now.backgroundColour) ?? null
}

/** WCAG contrast between two "#RRGGBB" colours, worked out as the server does. */
export function contrast(a: string, b: string): number {
  const [la, lb] = [luminance(a), luminance(b)]
  return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05)
}

function luminance(hex: string) {
  const channel = (i: number) => {
    const c = parseInt(hex.slice(i, i + 2), 16) / 255
    return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4
  }
  return 0.2126 * channel(1) + 0.7152 * channel(3) + 0.0722 * channel(5)
}

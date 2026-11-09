/**
 * Real photos on the main page (owner, 2026-11-09). All from Pexels under the
 * Pexels licence (free for commercial use; no credit required, but credited
 * in the footer). Adults only; no child's face; no person shown as a customer.
 * Each is WebP in two widths, cropped and sized for where it is used.
 */
export interface LandingPhoto {
  /** Path without the "-<width>.webp" ending. */
  base: string
  widths: [number, number]
  /** The larger file's size, so the page keeps its layout while loading. */
  width: number
  height: number
  alt: string
}

const DIR = '/landing/photos'

export const PHOTOS = {
  officeHero: { base: `${DIR}/office-hero`, widths: [480, 960], width: 960, height: 1200,
    alt: 'A school office administrator at her desk, working on a laptop with her phone in hand' },
  setupTogether: { base: `${DIR}/setup-together`, widths: [480, 960], width: 960, height: 1200,
    alt: 'Two colleagues setting things up together on a laptop' },
  principal: { base: `${DIR}/principal`, widths: [160, 320], width: 320, height: 320,
    alt: 'A principal going through reports at his desk' },
  teacher: { base: `${DIR}/teacher`, widths: [160, 320], width: 320, height: 320,
    alt: 'A teacher reading a book' },
  parent: { base: `${DIR}/parent`, widths: [160, 320], width: 320, height: 320,
    alt: 'A parent checking his phone at home' },
  hands: { base: `${DIR}/student-book`, widths: [160, 320], width: 320, height: 320,
    alt: 'Hands typing on a laptop' },
} satisfies Record<string, LandingPhoto>

/** Who took them, for the footer. */
export const PHOTO_CREDITS = ['Yan Krukau', 'RDNE Stock project', 'Mouli Ghosh', 'Ketut Subiyanto', 'Fahad Puthawala']

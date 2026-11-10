/**
 * Real photos on the main page (owner, 2026-11-09). All from Pexels under the
 * Pexels licence (free for commercial use; no credit required, and none is
 * shown: owner, 2026-11-09). Adults only; no child's face; no person shown as
 * a customer. The same person never appears twice close together.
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
  principal: { base: `${DIR}/principal`, widths: [160, 320], width: 320, height: 320,
    alt: 'A principal going through reports at his desk' },
  teacher: { base: `${DIR}/teacher`, widths: [160, 320], width: 320, height: 320,
    alt: 'A teacher reading a book' },
  parent: { base: `${DIR}/parent`, widths: [160, 320], width: 320, height: 320,
    alt: 'A parent checking his phone at home' },
  // Who it's for and How it works (owner, 2026-11-09): Rajib Ahmed, Ketut
  // Subiyanto (two), and Mouli Ghosh's teacher again, cropped wider than her
  // round role-tab picture.
  officeStaff: { base: `${DIR}/office-staff`, widths: [400, 800], width: 800, height: 600,
    alt: 'A school office worker at her desk' },
  teacherReading: { base: `${DIR}/teacher-reading`, widths: [400, 800], width: 800, height: 600,
    alt: 'A teacher in a sari reading' },
  parentPhone: { base: `${DIR}/parent-phone`, widths: [400, 800], width: 800, height: 600,
    alt: 'A mother checking her phone at home' },
  setupLaptop: { base: `${DIR}/setup-laptop`, widths: [480, 960], width: 960, height: 640,
    alt: 'Two people setting up on a laptop together, smiling' },
} satisfies Record<string, LandingPhoto>

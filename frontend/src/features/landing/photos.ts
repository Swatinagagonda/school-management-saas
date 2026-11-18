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
  // The hero's full-width photo (owner, 2026-11-10): P Adithya M Naik, Pexels 38296820. No people, no names.
  schoolCorridor: { base: `${DIR}/school-corridor`, widths: [960, 1920], width: 1920, height: 1080,
    alt: 'A bright school corridor looking onto a green courtyard' },
  officeHero: { base: `${DIR}/office-hero`, widths: [480, 960], width: 960, height: 1200,
    alt: 'A school office administrator at her desk, working on a laptop with her phone in hand' },
  teacher: { base: `${DIR}/teacher`, widths: [160, 320], width: 320, height: 320,
    alt: 'A teacher reading a book' },
  parent: { base: `${DIR}/parent`, widths: [160, 320], width: 320, height: 320,
    alt: 'A parent checking his phone at home' },
  // How it works (owner, 2026-11-13): Kindel Media, Pexels 7651733 -- three
  // colleagues going through papers and a laptop together, for "Set up
  // together". The Who it's for cards use drawings (public/landing/art).
  setupMeeting: { base: `${DIR}/setup-meeting`, widths: [480, 960], width: 960, height: 640,
    alt: 'Three colleagues going through papers and a laptop together at a table' },
} satisfies Record<string, LandingPhoto>

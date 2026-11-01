/**
 * "Section B" for a section named "B", but a section a school named "Section B" stays "Section B", never
 * "Section Section B" (owner, 2026-11-02). Names are shown as entered.
 */
export function sectionLabel(name: string): string {
  return /^section\b/i.test(name.trim()) ? name : `Section ${name}`
}

import type { GuideEntry } from '@/api/types'

/** The guide entries that hold every word searched for, in title, place, text or keywords. All when empty. */
export function matchGuide(entries: GuideEntry[], search: string): GuideEntry[] {
  const words = search.toLowerCase().split(/\s+/).filter((w) => w.length > 1)
  if (words.length === 0) return entries
  return entries.filter((e) => {
    const hay = `${e.title} ${e.area} ${e.text} ${e.keywords.join(' ')}`.toLowerCase()
    return words.every((w) => hay.includes(w))
  })
}

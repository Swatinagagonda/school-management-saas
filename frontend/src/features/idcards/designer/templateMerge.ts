import type { CardLayer, CardLayout } from '@/api/endpoints/idCardDesign'

/**
 * A card made from a template, after its colours or details change (owner, 2026-12-12: colours and details and
 * moving by hand in one). The template is drawn again with the new choices, and what was changed by hand stays:
 * for every item and every setting, a value that differs from the old drawing was set by hand and is kept; the rest
 * follows the new drawing. Items deleted by hand stay deleted; items added by hand stay; new details are added.
 */
export function mergeTemplate(before: CardLayout, after: CardLayout, current: CardLayout): CardLayout {
  return {
    ...after,
    ...pick(before, current, ['widthMm', 'heightMm', 'cornerMm', 'background', 'font']),
    front: mergeSide(before.front ?? [], after.front ?? [], current.front ?? []),
    // No back side chosen: none, whatever was on it.
    back: after.back == null ? null : mergeSide(before.back ?? [], after.back, current.back ?? []),
  }
}

function mergeSide(before: CardLayer[], after: CardLayer[], current: CardLayer[]): CardLayer[] {
  const old = new Map(before.map((l) => [l.id, l]))
  const now = new Map(current.map((l) => [l.id, l]))
  const merged: CardLayer[] = []
  for (const layer of after) {
    const was = old.get(layer.id)
    const mine = now.get(layer.id)
    if (was && !mine) continue // deleted by hand
    if (!was || !mine) { merged.push(layer); continue } // new with these choices
    merged.push({ ...layer, ...pick(was, mine, Object.keys({ ...layer, ...mine }) as (keyof CardLayer)[]) })
  }
  // Added by hand: kept, on top.
  for (const layer of current) if (!old.has(layer.id) && !after.some((l) => l.id === layer.id)) merged.push(layer)
  return merged
}

/** The values changed by hand: those that differ from the old drawing. */
function pick<T extends object>(was: T, mine: T, keys: (keyof T)[]): Partial<T> {
  const kept: Partial<T> = {}
  for (const k of keys) {
    if (JSON.stringify(mine[k]) !== JSON.stringify(was[k])) kept[k] = mine[k]
  }
  return kept
}

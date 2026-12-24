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
  // The same item in two drawings: the same id, or else the same name and kind (2026-12-12: cards saved before every
  // item had a fixed id got a second date drawn on top of the first).
  const oldOfNow = pair(current, before)
  const oldOfNew = pair(after, before)
  const nowOfOld = new Map([...oldOfNow].map(([mine, was]) => [was, mine]))
  const merged: CardLayer[] = []
  for (const layer of after) {
    const was = oldOfNew.get(layer)
    const mine = was ? nowOfOld.get(was) : current.find((l) => l.id === layer.id)
    if (was && !mine) continue // deleted by hand
    if (!was || !mine) { merged.push(layer); continue } // new with these choices
    merged.push({ ...layer, ...pick(was, mine, Object.keys({ ...layer, ...mine }) as (keyof CardLayer)[]), id: layer.id })
  }
  // Added by hand: kept, on top.
  for (const layer of current) {
    if (!oldOfNow.has(layer) && !merged.some((l) => l.id === layer.id)) merged.push(layer)
  }
  return merged
}

/** Each item of {@code from} with its match in {@code to}: by id first, then by name and kind, each matched once. */
function pair(from: CardLayer[], to: CardLayer[]): Map<CardLayer, CardLayer> {
  const found = new Map<CardLayer, CardLayer>()
  const taken = new Set<CardLayer>()
  for (const l of from) {
    const m = to.find((t) => t.id === l.id && !taken.has(t))
    if (m) { found.set(l, m); taken.add(m) }
  }
  for (const l of from) {
    if (found.has(l)) continue
    const m = to.find((t) => !taken.has(t) && t.name === l.name && t.type === l.type && (t.field ?? null) === (l.field ?? null))
    if (m) { found.set(l, m); taken.add(m) }
  }
  return found
}

/** The values changed by hand: those that differ from the old drawing. */
function pick<T extends object>(was: T, mine: T, keys: (keyof T)[]): Partial<T> {
  const kept: Partial<T> = {}
  for (const k of keys) {
    if (JSON.stringify(mine[k]) !== JSON.stringify(was[k])) kept[k] = mine[k]
  }
  return kept
}

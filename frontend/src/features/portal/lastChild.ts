/**
 * The child a parent chose last on the portal home (owner, 2026-11-06), so it opens on them next time.
 * This browser only, per person; may be empty, and the page works the same without it.
 */
function key(userId: string | undefined) {
  return `portal:lastChild:${userId ?? 'anyone'}`
}

export function readLastChild(userId: string | undefined): string | null {
  try {
    return localStorage.getItem(key(userId))
  } catch {
    return null
  }
}

export function rememberChild(userId: string | undefined, childId: string) {
  try {
    localStorage.setItem(key(userId), childId)
  } catch {
    // Not remembered this time; nothing depends on it.
  }
}

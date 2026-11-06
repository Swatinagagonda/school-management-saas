/**
 * The report this person chose last, and the filters they last used for each report (owner, 2026-11-06), so
 * the Reports page opens where they left it. Kept in this browser only, per person; a convenience, so it
 * may be empty (a private window) and the page works the same without it.
 */
interface Remembered {
  reportId: string
  values: Record<string, Record<string, string>>
}

function key(userId: string | undefined) {
  return `reports:last:${userId ?? 'anyone'}`
}

export function readLastReport(userId: string | undefined): Remembered {
  try {
    const raw = localStorage.getItem(key(userId))
    const parsed = raw ? (JSON.parse(raw) as Partial<Remembered>) : null
    if (parsed && typeof parsed.reportId === 'string' && parsed.values && typeof parsed.values === 'object') {
      return { reportId: parsed.reportId, values: parsed.values }
    }
  } catch {
    // Storage blocked or damaged: start fresh.
  }
  return { reportId: '', values: {} }
}

export function rememberReport(userId: string | undefined, reportId: string, values: Record<string, string>) {
  try {
    const current = readLastReport(userId)
    localStorage.setItem(key(userId), JSON.stringify({ reportId, values: { ...current.values, [reportId]: values } }))
  } catch {
    // Not remembered this time; nothing else depends on it.
  }
}

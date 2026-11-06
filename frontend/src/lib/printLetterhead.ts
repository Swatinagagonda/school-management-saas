import { fetchImageDataUrl } from '@/api/client'
import { fetchPrintLetterhead } from '@/api/endpoints/print'
import type { ExportRequest, PrintLetterhead } from './tableExport'

let cached: Promise<Omit<PrintLetterhead, 'printedBy'> | null> | null = null

/** The school's letterhead and logo, read once per visit; null when they cannot be read. */
function load(): Promise<Omit<PrintLetterhead, 'printedBy'> | null> {
  cached ??= fetchPrintLetterhead()
    .then(async (school) => ({
      school,
      logo: school.hasLogo ? await fetchImageDataUrl('/settings/school/logo').catch(() => null) : null,
    }))
    .catch(() => {
      cached = null
      return null
    })
  return cached
}

/**
 * The same printout with the school's letterhead, watermark and "Printed on … by …" (owner, 2026-11-06).
 * If the letterhead cannot be read, the table still prints, as before.
 */
export async function withLetterhead<T>(request: ExportRequest<T>, printedBy: string | null): Promise<ExportRequest<T>> {
  const letterhead = await load()
  return letterhead ? { ...request, letterhead: { ...letterhead, printedBy } } : request
}

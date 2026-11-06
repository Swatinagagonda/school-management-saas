import { apiClient } from '../client'
import type { ReportDefinition, ReportTable } from '../types'

/** Reports this user may run. The server filters by permission, not the hub. */
export async function fetchReportCatalogue(): Promise<ReportDefinition[]> {
  const { data } = await apiClient.get<ReportDefinition[]>('/reports')
  return data
}

/**
 * Runs a report for the screen.
 *
 * Blank parameters are dropped rather than sent empty: an unset optional
 * control would otherwise arrive as `classId=`, which the server would have to
 * treat as a value.
 */
export async function runReport(
  id: string,
  parameters: Record<string, string>,
): Promise<ReportTable> {
  const { data } = await apiClient.get<ReportTable>(`/reports/${id}`, {
    params: prune(parameters),
  })
  return data
}

/**
 * Downloads the same report as CSV.
 *
 * Goes through `apiClient` rather than a plain link so the request carries the
 * bearer token and gets the same refresh-on-401 treatment as everything else.
 * A bare `<a href>` cannot set an Authorization header, so it would either
 * need a token in the query string -- which lands in server logs and browser
 * history -- or a cookie the API does not use.
 */
export async function downloadReport(
  id: string,
  parameters: Record<string, string>,
): Promise<void> {
  const response = await apiClient.get<Blob>(`/reports/${id}/export`, {
    params: prune(parameters),
    responseType: 'blob',
    // The shared client allows 15s, which is right for a screen and wrong for
    // an export of every student in the school.
    timeout: 120_000,
  })

  saveBlob(response.data, filenameFrom(response.headers['content-disposition'], id))
}

/**
 * The same report as an Excel file with every row, made on the server (owner, 2026-11-06): Excel now carries
 * everything the CSV did, so the CSV is kept only for accounts data an accountant imports elsewhere.
 */
export async function downloadReportExcel(id: string, parameters: Record<string, string>): Promise<void> {
  const response = await apiClient.get<Blob>(`/reports/${id}/xlsx`, {
    params: prune(parameters),
    responseType: 'blob',
    timeout: 120_000,
  })
  saveBlob(response.data, filenameFrom(response.headers['content-disposition'], id).replace(/\.csv$/, '.xlsx'))
}

/** Drops empty values so an untouched optional control is simply absent. */
function prune(parameters: Record<string, string>): Record<string, string> {
  return Object.fromEntries(
    Object.entries(parameters).filter(([, value]) => value !== '' && value != null),
  )
}

/**
 * The filename the server chose, falling back to one built here.
 *
 * The header is the authority: it carries the date the report actually ran,
 * which matters for a file that will sit in somebody's downloads folder.
 */
export function filenameFrom(disposition: unknown, id: string): string {
  if (typeof disposition === 'string') {
    const match = /filename="?([^"]+)"?/.exec(disposition)
    if (match?.[1]) {
      return match[1]
    }
  }
  return `${id}.csv`
}

/**
 * Hands the blob to the browser as a download.
 *
 * The object URL is revoked afterwards; without it the blob is held for the
 * life of the document, and this is a screen somebody runs repeatedly.
 */
export function saveBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')

  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)

  URL.revokeObjectURL(url)
}

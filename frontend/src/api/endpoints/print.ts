import { apiClient } from '../client'
import type { Letterhead } from '../types'

/** The school's letterhead for any printout: name, contact lines, numbers, and whether the watermark is on. */
export async function fetchPrintLetterhead(): Promise<Letterhead> {
  const { data } = await apiClient.get<Letterhead>('/print/letterhead')
  return data
}

/** A report as a PDF made on the server, with the letterhead. */
export async function downloadReportPdf(reportId: string, parameters: Record<string, string>): Promise<{ blob: Blob; fileName: string }> {
  const response = await apiClient.get<Blob>(`/reports/${encodeURIComponent(reportId)}/pdf`, {
    params: parameters,
    responseType: 'blob',
    timeout: 60_000,
  })
  const disposition: unknown = response.headers['content-disposition']
  const match = typeof disposition === 'string' ? /filename="?([^";]+)"?/.exec(disposition) : null
  return { blob: response.data, fileName: match?.[1] ?? `${reportId}.pdf` }
}

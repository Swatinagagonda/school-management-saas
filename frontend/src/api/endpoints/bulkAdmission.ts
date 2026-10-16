import { apiClient } from '@/api/client'
import { filenameFrom, saveBlob } from '@/api/endpoints/reports'
import type { BulkPreview, BulkResult } from '@/api/types'

/** Reading and checking a whole file is slower than a screen's request. */
const FILE_TIMEOUT = 120_000

/** Downloads the sample file: the columns, an example row and instructions. */
export async function downloadBulkSample(): Promise<void> {
  const response = await apiClient.get<Blob>('/students/bulk/sample', { responseType: 'blob' })
  saveBlob(response.data, filenameFrom(response.headers['content-disposition'], 'bulk-admission-sample.xlsx'))
}

function form(file: File, sectionId: string, admissionDate: string): FormData {
  const data = new FormData()
  data.append('file', file)
  data.append('sectionId', sectionId)
  data.append('admissionDate', admissionDate)
  return data
}

/** Checks the file; nothing is saved. */
export async function previewBulkAdmission(file: File, sectionId: string, admissionDate: string): Promise<BulkPreview> {
  const { data } = await apiClient.post<BulkPreview>('/students/bulk/preview', form(file, sectionId, admissionDate), {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: FILE_TIMEOUT,
  })
  return data
}

/**
 * Admits every row of the previewed file, all or nothing.
 *
 * @param links a parent in the file (by key) to the parent on file chosen as the same person
 */
export async function importBulkAdmission(
  file: File,
  sectionId: string,
  admissionDate: string,
  fileHash: string,
  links: Record<string, string>,
): Promise<BulkResult> {
  const data = form(file, sectionId, admissionDate)
  data.append('fileHash', fileHash)
  for (const [key, guardianId] of Object.entries(links)) {
    data.append('link', `${key}=${guardianId}`)
  }
  const response = await apiClient.post<BulkResult>('/students/bulk/import', data, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: FILE_TIMEOUT,
  })
  return response.data
}

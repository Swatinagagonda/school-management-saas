import { apiClient } from '@/api/client'
import { filenameFrom, saveBlob } from './reports'

/**
 * A student's PDFs -- ID cards and the admission receipt -- made by the
 * server and saved straight to the computer. Through apiClient, so the
 * request carries the sign-in token.
 */
async function download(path: string, fallback: string): Promise<void> {
  const response = await apiClient.get<Blob>(path, {
    responseType: 'blob',
    // A section of forty, each with a photo, takes longer than a screen.
    timeout: 60_000,
  })
  const disposition: unknown = response.headers['content-disposition']
  const named = typeof disposition === 'string' && disposition.includes('filename=')
  saveBlob(response.data, named ? filenameFrom(disposition, fallback) : fallback)
}

/** One child's card. */
export function downloadStudentIdCard(studentId: string): Promise<void> {
  return download(`/students/${studentId}/id-card`, 'id-card.pdf')
}

/** Everyone studying in a section, ten cards to an A4 page. */
export function downloadSectionIdCards(sectionId: string): Promise<void> {
  return download(`/academics/sections/${sectionId}/id-cards`, 'id-cards.pdf')
}

/** The admission receipt for the family. */
export function downloadAdmissionReceipt(studentId: string): Promise<void> {
  return download(`/students/${studentId}/admission-receipt`, 'admission-receipt.pdf')
}

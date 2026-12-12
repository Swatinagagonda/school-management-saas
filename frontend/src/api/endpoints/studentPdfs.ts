import { apiClient } from '@/api/client'
import { filenameFrom, saveBlob } from './reports'

/**
 * PDFs made by the server: student and staff ID cards, and the admission
 * receipt. Through apiClient, so the request carries the sign-in token.
 */

/** A PDF and the name the server gave it. */
export interface PdfFile {
  blob: Blob
  fileName: string
}

/** A picture of ID cards to look at before downloading or printing, and the totals. */
export interface IdCardPreview {
  /** A data: URL, ready for an <img>; nothing to revoke. */
  image: string
  cards: number
  pages: number
  /** Whether the school's logo will print well: OK, MISSING or LOW_QUALITY. */
  logo: 'OK' | 'MISSING' | 'LOW_QUALITY'
  /** Fronts and backs on alternate pages (2026-12-06): to print on both sides of the paper. */
  twoSided?: boolean
  /** How many of the cards have no photo (2026-12-06): said before printing. */
  withoutPhoto?: number
}

async function fetchPdf(path: string, fallback: string): Promise<PdfFile> {
  const response = await apiClient.get<Blob>(path, {
    responseType: 'blob',
    // A section of forty, each with a photo, takes longer than a screen.
    timeout: 60_000,
  })
  const disposition: unknown = response.headers['content-disposition']
  const named = typeof disposition === 'string' && disposition.includes('filename=')
  return { blob: response.data, fileName: named ? filenameFrom(disposition, fallback) : fallback }
}

async function fetchPreview(path: string): Promise<IdCardPreview> {
  const response = await apiClient.get<Blob>(path, { responseType: 'blob', timeout: 60_000 })
  const image = await new Promise<string>((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result))
    reader.onerror = () => reject(reader.error ?? new Error('Could not read the preview'))
    reader.readAsDataURL(response.data)
  })
  return {
    image,
    cards: Number(response.headers['x-cards'] ?? 1),
    pages: Number(response.headers['x-pages'] ?? 1),
    logo: (response.headers['x-logo-check'] as IdCardPreview['logo'] | undefined) ?? 'OK',
    twoSided: response.headers['x-two-sided'] === 'true',
    withoutPhoto: Number(response.headers['x-without-photo'] ?? 0),
  }
}

/** One child's card. */
export function fetchStudentIdCard(studentId: string): Promise<PdfFile> {
  return fetchPdf(`/students/${studentId}/id-card`, 'id-card.pdf')
}

export function fetchStudentIdCardPreview(studentId: string): Promise<IdCardPreview> {
  return fetchPreview(`/students/${studentId}/id-card/preview`)
}

/** Everyone studying in a section, nine cards to an A4 page. */
/**
 * "?look=…" when a look was picked on the Print tab (2026-11-30), "validFor=…" when a validity was (2026-12-03);
 * nothing for the saved look and the session.
 */
function withLook(path: string, look?: string, validFor?: string, output?: IdCardOutput): string {
  const query = [look && `look=${encodeURIComponent(look)}`, validFor && `validFor=${encodeURIComponent(validFor)}`,
    output && output !== 'SHEETS' && `output=${output}`]
    .filter(Boolean).join('&')
  return query ? `${path}?${query}` : path
}

/**
 * How the cards come out (owner, 2026-12-11): A4 sheets to cut, a PVC card printer (one card a page), PNG or JPG
 * pictures in a zip, or one PDF per card in a zip.
 */
export type IdCardOutput = 'SHEETS' | 'PVC' | 'PNG' | 'JPG' | 'PDF_EACH'

/** One card that will not print as it should (owner, 2026-12-11: "Check before printing"). */
export interface IdCardCheck {
  id: string
  name: string
  problems: string[]
}

export function fetchSectionIdCards(sectionId: string, look?: string, validFor?: string, output?: IdCardOutput): Promise<PdfFile> {
  return fetchPdf(withLook(`/academics/sections/${sectionId}/id-cards`, look, validFor, output),
    output && output !== 'SHEETS' && output !== 'PVC' ? 'id-cards.zip' : 'id-cards.pdf')
}

/** Every student's card, class by class, in one file (owner, 2026-12-11: "Print the whole school"). */
export function fetchWholeSchoolIdCards(look?: string, validFor?: string, output?: IdCardOutput): Promise<PdfFile> {
  return fetchPdf(withLook('/id-cards/whole-school', look, validFor, output),
    output && output !== 'SHEETS' && output !== 'PVC' ? 'id-cards-whole-school.zip' : 'id-cards-whole-school.pdf')
}

export function fetchWholeSchoolIdCardsPreview(look?: string, validFor?: string): Promise<IdCardPreview> {
  return fetchPreview(withLook('/id-cards/whole-school/preview', look, validFor))
}

/** "Ready to print?" (owner, 2026-12-11): how many students and staff have no photo yet. */
export interface IdCardReadiness {
  students: number
  studentsWithoutPhoto: number
  staff: number
  staffWithoutPhoto: number
}

export async function fetchIdCardReadiness(): Promise<IdCardReadiness> {
  const { data } = await apiClient.get<IdCardReadiness>('/id-cards/readiness')
  return data
}

export async function fetchSectionIdCardCheck(sectionId: string, look?: string): Promise<IdCardCheck[]> {
  const { data } = await apiClient.get<IdCardCheck[]>(withLook(`/academics/sections/${sectionId}/id-cards/check`, look))
  return data
}

export async function fetchAllStaffIdCardCheck(look?: string): Promise<IdCardCheck[]> {
  const { data } = await apiClient.get<IdCardCheck[]>(withLook('/staff/id-cards/check', look))
  return data
}

export function fetchSectionIdCardsPreview(sectionId: string, look?: string, validFor?: string): Promise<IdCardPreview> {
  return fetchPreview(withLook(`/academics/sections/${sectionId}/id-cards/preview`, look, validFor))
}

/** The signed-in staff member's own card (2026-11-18). */
export function fetchMyIdCard(): Promise<PdfFile> {
  return fetchPdf('/me/id-card', 'my-id-card.pdf')
}

/** One staff member's card. */
export function fetchStaffIdCard(staffId: string): Promise<PdfFile> {
  return fetchPdf(`/staff/${staffId}/id-card`, 'staff-id-card.pdf')
}

export function fetchStaffIdCardPreview(staffId: string): Promise<IdCardPreview> {
  return fetchPreview(`/staff/${staffId}/id-card/preview`)
}

/** Everyone working here, on leave included, nine cards to an A4 page. */
export function fetchAllStaffIdCards(look?: string, validFor?: string, output?: IdCardOutput): Promise<PdfFile> {
  return fetchPdf(withLook('/staff/id-cards', look, validFor, output),
    output && output !== 'SHEETS' && output !== 'PVC' ? 'staff-id-cards.zip' : 'staff-id-cards.pdf')
}

export function fetchAllStaffIdCardsPreview(look?: string, validFor?: string): Promise<IdCardPreview> {
  return fetchPreview(withLook('/staff/id-cards/preview', look, validFor))
}

/** The admission form as a PDF, named "Admission-Form-<name>-<admission no.>.pdf" (owner, 2026-11-06). */
export async function downloadAdmissionFormPdf(studentId: string): Promise<void> {
  const file = await fetchPdf(`/students/${studentId}/admission-form.pdf`, 'Admission-Form.pdf')
  saveBlob(file.blob, file.fileName)
}

/** A staff member's joining form, "Joining-Form-<name>-<employee no.>.pdf" (owner, 2026-11-07). */
export async function downloadJoiningForm(staffId: string): Promise<void> {
  const file = await fetchPdf(`/staff/${staffId}/joining-form.pdf`, 'Joining-Form.pdf')
  saveBlob(file.blob, file.fileName)
}

/** A staff member's document receipt (owner, 2026-11-07). */
export async function downloadStaffDocumentsProof(staffId: string): Promise<void> {
  const file = await fetchPdf(`/staff/${staffId}/documents/proof`, 'Documents-Receipt.pdf')
  saveBlob(file.blob, file.fileName)
}

/** The family's proof of the documents received (owner, 2026-11-06), saved straight away. */
export async function downloadDocumentsProof(studentId: string): Promise<void> {
  const file = await fetchPdf(`/students/${studentId}/documents/proof`, 'documents-received.pdf')
  saveBlob(file.blob, file.fileName)
}

/** One child's ID card, saved straight away (Done's "Download all", owner, 2026-12-07). */
export async function downloadStudentIdCard(studentId: string): Promise<void> {
  const file = await fetchStudentIdCard(studentId)
  saveBlob(file.blob, file.fileName)
}

/** The admission receipt for the family, saved straight away. */
export async function downloadAdmissionReceipt(studentId: string): Promise<void> {
  const file = await fetchPdf(`/students/${studentId}/admission-receipt`, 'admission-receipt.pdf')
  saveBlob(file.blob, file.fileName)
}

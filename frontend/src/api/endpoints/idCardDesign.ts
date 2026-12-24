import { fetchImageDataUrl, apiClient } from '@/api/client'

/** A detail an ID card may print under the name: a child's, or a member of staff's. */
export type IdCardField =
  | 'CLASS_SECTION' | 'ROLL_NUMBER'
  | 'EMPLOYEE_ID' | 'DEPARTMENT' | 'JOINING_DATE'
  | 'BLOOD_GROUP' | 'VALID_TILL'
  // A child's further details (2026-12-06): each off until the school turns it on.
  | 'DATE_OF_BIRTH' | 'ADMISSION_NUMBER' | 'GENDER' | 'STUDENT_PHONE' | 'FATHER_NAME' | 'MOTHER_NAME'
  | 'PARENT_PHONE' | 'EMERGENCY_CONTACT' | 'HOME_ADDRESS' | 'ACADEMIC_YEAR'
  // A member of staff's further details (2026-12-06), with date of birth, address and year above.
  | 'STAFF_PHONE' | 'EMAIL' | 'QUALIFICATION' | 'STAFF_TYPE'

/** The most details one card shows, so each stays readable (2026-12-06); the server says the same. */
export const MAX_CARD_DETAILS = 6
/** Details anyone who finds a lost card can read: phone numbers and addresses. */
export const PRIVATE_DETAILS: IdCardField[] = ['STUDENT_PHONE', 'PARENT_PHONE', 'EMERGENCY_CONTACT', 'HOME_ADDRESS',
  'STAFF_PHONE', 'EMAIL']
export type IdCardLogoPosition = 'HEADER_RIGHT' | 'HEADER_LEFT'
/** How a card looks (2026-11-30): Classic, front only; or a Modern look, which may also print a back. */
export type IdCardLook = 'CLASSIC' | 'MODERN_UPRIGHT' | 'MODERN_SIDEWAYS' | 'OWN_PICTURE'
export type IdCardKind = 'STUDENT' | 'STAFF'
export type LogoCheck = 'OK' | 'MISSING' | 'LOW_QUALITY'

/** A school's ID card design as chosen on the page. */
export interface IdCardDesignChoice {
  brandColour: string
  logoPosition: IdCardLogoPosition
  fields: IdCardField[]
  /** The details on staff cards. Never their phone, address, date of birth, salary or Aadhaar. */
  staffFields: IdCardField[]
  /** Student cards' look, colour, logo corner and back side are the plain ones; staff cards have their own. */
  look: IdCardLook
  staffLook: IdCardLook
  staffBrandColour: string
  staffLogoPosition: IdCardLogoPosition
  back: boolean
  staffBack: boolean
  /** Photo shape and text size (2026-12-03), for the Modern looks and the school's own picture; Classic keeps its own. */
  photoShape?: IdCardPhotoShape
  staffPhotoShape?: IdCardPhotoShape
  textSize?: IdCardTextSize
  staffTextSize?: IdCardTextSize
  /** Where the school name goes on an upright card (2026-12-06): beside the logo, or on its own line, larger. */
  schoolName?: IdCardSchoolName
  staffSchoolName?: IdCardSchoolName
}

export type IdCardSchoolName = 'BESIDE' | 'OWN_LINE'

export type IdCardPhotoShape = 'SQUARE' | 'ROUND'
export type IdCardTextSize = 'NORMAL' | 'LARGE'

/** The design page's view: the design, who last changed it, what may be chosen, how the logo will print. */
export interface IdCardDesignView extends IdCardDesignChoice {
  isDefault: boolean
  changedByName?: string | null
  changedAt?: string | null
  choices: {
    colours: { name: string; hex: string }[]
    customColour: boolean
    logoPositions: IdCardLogoPosition[]
    fields: IdCardField[]
    staffFields: IdCardField[]
    looks: IdCardLook[]
  }
  logo: LogoCheck
  /** The school's own card pictures (2026-12-03): where each is fetched, or null when there is none. */
  studentPictureUrl?: string | null
  staffPictureUrl?: string | null
  /** The saved style that prints for each kind (2026-12-03), its id; null: the look prints. */
  studentStyle?: string | null
  staffStyle?: string | null
  /** A signature uploaded for ID cards only (2026-12-05): where it is fetched, or null (the profile's prints). */
  cardSignatureUrl?: string | null
  /** The school's own back pictures (2026-12-06): where each is fetched, or null when there is none. */
  studentBackPictureUrl?: string | null
  staffBackPictureUrl?: string | null
}

export async function fetchIdCardDesign(): Promise<IdCardDesignView> {
  const { data } = await apiClient.get<IdCardDesignView>('/settings/id-card-design')
  return data
}

export async function saveIdCardDesign(design: IdCardDesignChoice): Promise<IdCardDesignView> {
  const { data } = await apiClient.put<IdCardDesignView>('/settings/id-card-design', design)
  return data
}

/** Back to Classic, navy, logo top right, every detail. */
export async function resetIdCardDesign(): Promise<IdCardDesignView> {
  const { data } = await apiClient.post<IdCardDesignView>('/settings/id-card-design/reset')
  return data
}

/** Whose card a preview shows: a student's or a staff card, on this person or one the server picks; which side. */
export type IdCardPreviewOn = { kind: IdCardKind; id?: string; side?: 'FRONT' | 'BACK' }

/** One side of a card in a design that is not saved yet, as a data: URL. */
export async function previewIdCardDesign(design: IdCardDesignChoice, on: IdCardPreviewOn = { kind: 'STUDENT' }): Promise<string> {
  const person = on.kind === 'STAFF' ? { staffId: on.id } : { studentId: on.id }
  const { data } = await apiClient.post<Blob>('/settings/id-card-design/preview',
    { ...design, kind: on.kind, ...person, side: on.side ?? 'FRONT' },
    { responseType: 'blob', timeout: 60_000 })
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result))
    reader.onerror = () => reject(reader.error ?? new Error('Could not read the preview'))
    reader.readAsDataURL(data)
  })
}

/** "Try print": one sample card on A4 in these choices, front and back, as a PDF. Saves nothing. */
export async function tryPrintIdCardDesign(design: IdCardDesignChoice, kind: IdCardKind): Promise<Blob> {
  const { data } = await apiClient.post<Blob>('/settings/id-card-design/try-print', { ...design, kind },
    { responseType: 'blob', timeout: 60_000 })
  return data
}

/** The looks that print unless another is picked on the Print tab, and whether each kind has the school's own picture. */
export interface SavedLooks {
  student: IdCardLook
  staff: IdCardLook
  studentPicture?: boolean
  staffPicture?: boolean
  /** The school's saved card styles (2026-12-03): offered on the Print tab as "STYLE:<id>". */
  styles?: { id: string; kind: IdCardKind; name: string; pictureMissing?: boolean }[]
  studentStyle?: string | null
  staffStyle?: string | null
}

/** A saved card style's options (V75): choices from fixed lists only; left out, the plain default. */
export interface IdCardStyleOptions {
  orientation?: 'UPRIGHT' | 'SIDEWAYS'
  mainColour?: string
  secondColour?: string
  textColour?: string
  backgroundColour?: string
  background?: 'PLAIN' | 'GRADIENT' | 'PICTURE'
  font?: string
  details?: IdCardField[]
  customLines?: string[]
  photoShape?: 'ROUND' | 'SQUARE' | 'ROUNDED'
  photoSize?: 'SMALL' | 'MEDIUM' | 'LARGE'
  photoPosition?: 'LEFT' | 'CENTRE' | 'RIGHT'
  photoBorder?: boolean
  logoPosition?: 'LEFT' | 'CENTRE' | 'RIGHT'
  logoSize?: 'SMALL' | 'MEDIUM' | 'LARGE'
  signature?: boolean
  corners?: 'SQUARE' | 'ROUNDED'
  border?: 'NONE' | 'THIN' | 'THICK'
  back?: boolean
  backDetails?: ('RETURN_ADDRESS' | 'PHONE' | 'SIGNATURE_LINE' | 'RULES')[]
  backLines?: string[]
  /** On the school's own picture: the school's name and logo in white at the top (2026-12-06). */
  pictureHeader?: boolean
  /** The back: plain, or the school's own back picture (2026-12-06). */
  backBackground?: 'PLAIN' | 'PICTURE'
  /** On an upright card: the school name beside the logo, or on its own line, larger (2026-12-06). */
  schoolName?: IdCardSchoolName
  /**
   * The ready-made design this style was copied from (owner, 2026-12-11): it keeps that design's layout, and only
   * that design's options apply. Absent: the style's own layout.
   */
  base?: IdCardLook | string | null
  /** The school name's colour on the school's own picture; white when left out (owner, 2026-12-11). */
  headerColour?: string
  /** A card drawn by hand in the free designer (owner, 2026-12-11): when set, this is what prints. */
  layout?: CardLayout | null
}

/** The kinds of item on a card drawn by hand. QR and BARCODE are for staff cards only. */
export type CardLayerType = 'TEXT' | 'FIELD' | 'PHOTO' | 'LOGO' | 'SIGNATURE' | 'RECT' | 'CIRCLE' | 'LINE' | 'QR'
  | 'BARCODE' | 'PICTURE' | 'BACK_PICTURE' | 'ICON'

/** One item on a card, in millimetres from the card's top-left corner (the server's CardLayout.Layer). */
export interface CardLayer {
  id: string
  type: CardLayerType
  name: string
  x: number
  y: number
  w: number
  h: number
  text?: string | null
  field?: string | null
  fill?: string | null
  stroke?: string | null
  strokeWidth: number
  radius: number
  size: number
  color?: string | null
  bold: boolean
  align?: 'LEFT' | 'CENTER' | 'RIGHT' | null
  shape?: 'RECT' | 'CIRCLE' | null
  hidden: boolean
  locked: boolean
  rotation: number
  italic: boolean
  underline: boolean
  font?: 'NOTO_SANS' | 'NOTO_SERIF' | null
  icon?: 'PHONE' | 'PIN' | 'DROP' | 'MAIL' | 'GLOBE' | 'STAR' | null
}

export interface CardLayout {
  widthMm: number
  heightMm: number
  cornerMm: number
  background: string
  front: CardLayer[]
  back: CardLayer[] | null
  font: 'NOTO_SANS' | 'NOTO_SERIF'
}

/** Where the free designer starts (owner, 2026-12-11). */
export type DesignerStart = 'MODERN_UPRIGHT' | 'MODERN_SIDEWAYS' | 'OWN_PICTURE' | 'BLANK_UPRIGHT' | 'BLANK_SIDEWAYS'


export interface IdCardStyle {
  id: string
  kind: IdCardKind
  name: string
  options: IdCardStyleOptions
  changedAt?: string | null
  /** Changes saved as a draft (V93, first V80; owner 2026-12-12): never printed until saved. */
  draft?: { name: string; options: IdCardStyleOptions; savedAt: string } | null
}

const STYLES = '/settings/id-card-design/styles'

/** One of the twenty ready templates (owner, 2026-12-11): T01 to T20. */
export interface DesignerTemplate {
  id: string
  name: string
  sideways: boolean
  /** The template's own colours, to start a card made from it (2026-12-12). */
  mainColour?: string
  secondColour?: string
}

/** A card made from a template, item by item, to move about by hand (2026-12-12). Saves nothing. */
export async function fetchTemplateLayout(kind: IdCardKind, options: IdCardStyleOptions): Promise<CardLayout> {
  const { data } = await apiClient.post<CardLayout>(`${STYLES}/layout`, { kind, options })
  return data
}

export async function fetchDesignerTemplates(): Promise<DesignerTemplate[]> {
  const { data } = await apiClient.get<DesignerTemplate[]>(`${STYLES}/templates`)
  return data
}

/** A small picture of a template's front on a made-up sample, for the gallery. */
export function fetchDesignerStartPreview(kind: IdCardKind, from: string): Promise<string> {
  return fetchImageDataUrl(`${STYLES}/starter/preview?kind=${kind}&from=${encodeURIComponent(from)}`)
}

export async function fetchDesignerStart(kind: IdCardKind, from: DesignerStart | string): Promise<CardLayout> {
  const { data } = await apiClient.get<CardLayout>(`${STYLES}/starter`, { params: { kind, from } })
  return data
}

export async function fetchIdCardStyles(): Promise<IdCardStyle[]> {
  const { data } = await apiClient.get<IdCardStyle[]>(STYLES)
  return data
}

/** "Copy and edit": a new saved style; at most 20 per school. */
export async function createIdCardStyle(kind: IdCardKind, name: string, options: IdCardStyleOptions): Promise<IdCardStyle> {
  const { data } = await apiClient.post<IdCardStyle>(STYLES, { kind, name, options })
  return data
}

/** Rename, or change its options. */
export async function changeIdCardStyle(id: string, name: string, options: IdCardStyleOptions): Promise<IdCardStyle> {
  const { data } = await apiClient.put<IdCardStyle>(`${STYLES}/${encodeURIComponent(id)}`, { name, options })
  return data
}

/**
 * "Use for printing" (2026-12-06): saves the style and makes it print for its kind of card, in one call; if the
 * server refuses either part, neither is kept.
 */
/** "Save as draft": the changes are kept with the style; what prints stays as it is. */
export async function saveIdCardStyleDraft(id: string, name: string, options: IdCardStyleOptions): Promise<IdCardStyle> {
  const { data } = await apiClient.put<IdCardStyle>(`${STYLES}/${encodeURIComponent(id)}/draft`, { name, options })
  return data
}

export async function discardIdCardStyleDraft(id: string): Promise<IdCardStyle> {
  const { data } = await apiClient.delete<IdCardStyle>(`${STYLES}/${encodeURIComponent(id)}/draft`)
  return data
}

export async function saveAndUseIdCardStyle(id: string, name: string, options: IdCardStyleOptions): Promise<IdCardDesignView> {
  const { data } = await apiClient.put<IdCardDesignView>(`${STYLES}/${encodeURIComponent(id)}/use`, { name, options })
  return data
}

export async function deleteIdCardStyle(id: string): Promise<void> {
  await apiClient.delete(`${STYLES}/${encodeURIComponent(id)}`)
}

/** This saved style prints for its kind of card from now on. */
export async function makeIdCardStyleDefault(id: string): Promise<IdCardDesignView> {
  const { data } = await apiClient.post<IdCardDesignView>(`${STYLES}/${encodeURIComponent(id)}/default`)
  return data
}

/** The style editor's live preview: one side of a sample card in these options, as a data: URL. Saves nothing. */
export async function previewIdCardStyle(kind: IdCardKind, options: IdCardStyleOptions, side: 'FRONT' | 'BACK'): Promise<string> {
  const { data } = await apiClient.post<Blob>(`${STYLES}/preview`, { kind, options, side },
    { responseType: 'blob', timeout: 60_000 })
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result))
    reader.onerror = () => reject(reader.error ?? new Error('Could not read the preview'))
    reader.readAsDataURL(data)
  })
}

/** One sample card in a saved style, as a PDF. Saves nothing. */
export async function tryPrintIdCardStyle(id: string): Promise<Blob> {
  const { data } = await apiClient.post<Blob>(`${STYLES}/${encodeURIComponent(id)}/try-print`, undefined,
    { responseType: 'blob', timeout: 60_000 })
  return data
}

/** A ready-made look prints for this kind of card from now on, instead of any saved style. */
export async function makeIdCardLookDefault(kind: IdCardKind, look: IdCardLook): Promise<IdCardDesignView> {
  const { data } = await apiClient.post<IdCardDesignView>('/settings/id-card-design/default', { kind, look })
  return data
}

/**
 * The front of a made-up sample card in a design (2026-12-06), for the Print tab: a ready-made design or
 * "STYLE:<id>". A data: URL for an <img>.
 */
export async function fetchLookPreview(kind: IdCardKind, look: string): Promise<string> {
  const { data } = await apiClient.get<Blob>('/id-cards/looks/preview', { params: { kind, look }, responseType: 'blob' })
  return new Promise<string>((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result))
    reader.onerror = () => reject(reader.error ?? new Error('Could not read the preview'))
    reader.readAsDataURL(data)
  })
}

export async function fetchSavedLooks(): Promise<SavedLooks> {
  const { data } = await apiClient.get<SavedLooks>('/id-cards/looks')
  return data
}

/** The school's own card picture for student or staff cards (2026-12-03): PNG or JPEG, up to 2 MB. */
export async function uploadIdCardPicture(kind: IdCardKind, file: File): Promise<IdCardDesignView> {
  const form = new FormData()
  form.append('file', file)
  // Explicit: the client's JSON default would otherwise serialise the form.
  const { data } = await apiClient.post<IdCardDesignView>(`/settings/id-card-design/picture/${kind}`, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
  return data
}

/** A signature for ID cards only (2026-12-05): PNG or JPEG, up to 2 MB, saved as ink on a see-through background. */
export async function uploadIdCardSignature(file: File): Promise<IdCardDesignView> {
  const form = new FormData()
  form.append('file', file)
  const { data } = await apiClient.post<IdCardDesignView>('/settings/id-card-design/signature', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
  return data
}

/** Removes it; the cards print the principal's signature from the school's profile again. */
export async function removeIdCardSignature(): Promise<IdCardDesignView> {
  const { data } = await apiClient.delete<IdCardDesignView>('/settings/id-card-design/signature')
  return data
}

/** The school's own picture for the back of student or staff cards (2026-12-06): PNG or JPEG, up to 2 MB. */
export async function uploadIdCardBackPicture(kind: IdCardKind, file: File): Promise<IdCardDesignView> {
  const form = new FormData()
  form.append('file', file)
  const { data } = await apiClient.post<IdCardDesignView>(`/settings/id-card-design/back-picture/${kind}`, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
  return data
}

/** Removes it; backs that used it print plain. */
export async function removeIdCardBackPicture(kind: IdCardKind): Promise<IdCardDesignView> {
  const { data } = await apiClient.delete<IdCardDesignView>(`/settings/id-card-design/back-picture/${kind}`)
  return data
}

/** Removes it; cards that used it print in Classic. */
export async function removeIdCardPicture(kind: IdCardKind): Promise<IdCardDesignView> {
  const { data } = await apiClient.delete<IdCardDesignView>(`/settings/id-card-design/picture/${kind}`)
  return data
}

/** How long printed cards are valid (2026-12-03): only the "Valid till" date on the card changes. */
export type ValidFor = 'SESSION' | 'ONE_YEAR' | 'TWO_YEARS'
export const VALID_FOR_LABELS: Record<ValidFor, string> = {
  SESSION: 'This session',
  ONE_YEAR: '1 year',
  TWO_YEARS: '2 years',
}

export const LOOK_LABELS: Record<IdCardLook, string> = {
  CLASSIC: 'Classic',
  MODERN_UPRIGHT: 'Modern upright',
  MODERN_SIDEWAYS: 'Modern sideways',
  OWN_PICTURE: 'My own picture',
}

/** WCAG contrast of white writing on this colour, as the server checks it. */
export function contrastWithWhite(hex: string): number {
  const channel = (v: number) => {
    const c = v / 255
    return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4
  }
  const n = parseInt(hex.slice(1), 16)
  const l = 0.2126 * channel((n >> 16) & 255) + 0.7152 * channel((n >> 8) & 255) + 0.0722 * channel(n & 255)
  return 1.05 / (l + 0.05)
}

/** White writing on the band stays readable from this contrast (the server's rule too). */
export const MIN_CONTRAST = 4.5

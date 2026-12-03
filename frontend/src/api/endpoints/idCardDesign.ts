import { apiClient } from '@/api/client'

/** A detail an ID card may print under the name: a child's, or a member of staff's. */
export type IdCardField =
  | 'CLASS_SECTION' | 'ROLL_NUMBER'
  | 'EMPLOYEE_ID' | 'DEPARTMENT' | 'JOINING_DATE'
  | 'BLOOD_GROUP' | 'VALID_TILL'
export type IdCardLogoPosition = 'HEADER_RIGHT' | 'HEADER_LEFT'
/** How a card looks (2026-11-30): Classic, front only; or a Modern look, which may also print a back. */
export type IdCardLook = 'CLASSIC' | 'MODERN_UPRIGHT' | 'MODERN_SIDEWAYS'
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
}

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

/** The looks that print for student and staff cards unless another is picked on the Print tab. */
export async function fetchSavedLooks(): Promise<{ student: IdCardLook; staff: IdCardLook }> {
  const { data } = await apiClient.get<{ student: IdCardLook; staff: IdCardLook }>('/id-cards/looks')
  return data
}

export const LOOK_LABELS: Record<IdCardLook, string> = {
  CLASSIC: 'Classic',
  MODERN_UPRIGHT: 'Modern upright',
  MODERN_SIDEWAYS: 'Modern sideways',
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

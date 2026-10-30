import { apiClient } from '@/api/client'

/** A detail an ID card may print under the child's name. */
export type IdCardField = 'CLASS_SECTION' | 'ROLL_NUMBER' | 'BLOOD_GROUP' | 'VALID_TILL'
export type IdCardLogoPosition = 'HEADER_RIGHT' | 'HEADER_LEFT'
export type LogoCheck = 'OK' | 'MISSING' | 'LOW_QUALITY'

/** A school's ID card design as chosen on the page. */
export interface IdCardDesignChoice {
  brandColour: string
  logoPosition: IdCardLogoPosition
  fields: IdCardField[]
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

/** A card in a design that is not saved yet, as a data: URL; on this student, or one the school picks. */
export async function previewIdCardDesign(design: IdCardDesignChoice, studentId?: string): Promise<string> {
  const { data } = await apiClient.post<Blob>('/settings/id-card-design/preview', { ...design, studentId },
    { responseType: 'blob', timeout: 60_000 })
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result))
    reader.onerror = () => reject(reader.error ?? new Error('Could not read the preview'))
    reader.readAsDataURL(data)
  })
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

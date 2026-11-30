import { apiClient } from '@/api/client'

/* ID cards › Design (2026-11-30): ready-made designs and the school's own, for student and staff cards. */

export type CardKind = 'STUDENT' | 'STAFF'
export type CardSide = 'FRONT' | 'BACK'

export interface CardDesignSummary {
  id: string
  name: string
  description: string | null
  builtIn: boolean
  /** Classic: the card printed before the designer, changed on its own page. */
  classic: boolean
  isDefault: boolean
  portrait: boolean
  twoSided: boolean
  widthMm: number
  heightMm: number
}

export async function fetchCardDesigns(kind: CardKind): Promise<CardDesignSummary[]> {
  const { data } = await apiClient.get<CardDesignSummary[]>('/id-card-designs', { params: { kind } })
  return data
}

/** One side of a design on a sample card, as an object URL (revoke it when done). */
export async function fetchCardDesignPreview(kind: CardKind, id: string, side: CardSide): Promise<string> {
  const { data } = await apiClient.get<Blob>(`/id-card-designs/${encodeURIComponent(id)}/preview`,
    { params: { kind, side }, responseType: 'blob', timeout: 60_000 })
  return URL.createObjectURL(data)
}

/** One sample card on A4, front and back, as the real cards print. */
export async function fetchTryPrint(kind: CardKind, id: string): Promise<Blob> {
  const { data } = await apiClient.get<Blob>(`/id-card-designs/${encodeURIComponent(id)}/try-print`,
    { params: { kind }, responseType: 'blob', timeout: 60_000 })
  return data
}

export async function copyCardDesign(kind: CardKind, id: string): Promise<CardDesignSummary> {
  const { data } = await apiClient.post<CardDesignSummary>(`/id-card-designs/${encodeURIComponent(id)}/copy`, null,
    { params: { kind } })
  return data
}

export async function blankCardDesign(kind: CardKind, portrait: boolean): Promise<CardDesignSummary> {
  const { data } = await apiClient.post<CardDesignSummary>('/id-card-designs/blank', { kind, portrait })
  return data
}

export async function makeDefaultCardDesign(kind: CardKind, id: string): Promise<CardDesignSummary[]> {
  const { data } = await apiClient.put<CardDesignSummary[]>('/id-card-designs/default', { kind, id })
  return data
}

export async function deleteCardDesign(kind: CardKind, id: string): Promise<CardDesignSummary[]> {
  const { data } = await apiClient.delete<CardDesignSummary[]>(`/id-card-designs/${encodeURIComponent(id)}`,
    { params: { kind } })
  return data
}

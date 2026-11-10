import { apiClient } from '@/api/client'
import type { DemoRequestPayload, DemoRequestResult } from '@/api/types'

/**
 * Ask for a demonstration, from the public landing page.
 *
 * A POST with a body, never a GET with query parameters: a name and a phone
 * number in a URL end up in browser history, server logs and every proxy in
 * between. The reply is a thank-you and repeats none of what was sent.
 */
export async function bookDemo(payload: DemoRequestPayload): Promise<DemoRequestResult> {
  const { data } = await apiClient.post<DemoRequestResult>('/public/demo-requests', payload)
  return data
}

/** One plan as the main page shows it (2026-11-09). A null limit means none is set. No prices yet. */
export interface PublicPlan {
  code: string
  name: string
  maxStudents: number | null
  maxStaff: number | null
  maxCampuses: number
  features: string[]
}

/** The active plans, in order, exactly as the Super Admin set them. */
export async function fetchPublicPlans(): Promise<PublicPlan[]> {
  const { data } = await apiClient.get<PublicPlan[]>('/public/plans')
  return data
}

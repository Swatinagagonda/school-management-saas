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

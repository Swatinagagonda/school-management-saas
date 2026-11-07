import { apiClient } from '../client'
import type { GuideEntry } from '../types'

/** Every how-to entry in the app's own guide. */
export async function fetchGuide(): Promise<GuideEntry[]> {
  const { data } = await apiClient.get<GuideEntry[]>('/help/guide')
  return data
}

import { apiClient } from '../client'
import type { SchoolSubscription } from '../types'

/** This school's plan: when it ends, and whether it is read-only (2026-11-07). */
export async function fetchSubscription(): Promise<SchoolSubscription> {
  const { data } = await apiClient.get<SchoolSubscription>('/subscription')
  return data
}

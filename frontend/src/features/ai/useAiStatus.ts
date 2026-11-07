import { useQuery } from '@tanstack/react-query'
import { fetchAiStatus } from '@/api/endpoints/ai'

/** Whether this school has the AI assistant on, and how many requests are left this month. */
export function useAiStatus(enabled = true) {
  return useQuery({ queryKey: ['ai', 'status'], queryFn: fetchAiStatus, enabled, staleTime: 60_000 })
}

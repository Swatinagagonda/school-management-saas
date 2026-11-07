import { useQuery } from '@tanstack/react-query'
import { fetchSubscription } from '@/api/endpoints/subscription'
import { useAuth } from '@/features/auth/AuthProvider'

/** This school's plan status; nothing for the Super Admin, who belongs to no school. */
export function useSubscription() {
  const { user } = useAuth()
  return useQuery({
    queryKey: ['subscription'],
    queryFn: fetchSubscription,
    enabled: Boolean(user && !user.platformUser),
    staleTime: 5 * 60_000,
  })
}

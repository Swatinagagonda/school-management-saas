import { QueryClient } from '@tanstack/react-query'
import { ApiError } from '@/api/client'

/**
 * Shared TanStack Query configuration.
 *
 * The retry rule is the important part: retrying a 4xx is pointless (the
 * request was wrong and will stay wrong) and actively harmful for 401/403,
 * where it looks like brute force. Only network and 5xx errors are retried.
 */
export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      refetchOnWindowFocus: false,
      retry: (failureCount, error) => {
        if (error instanceof ApiError) {
          if (error.status >= 400 && error.status < 500) return false
          return failureCount < 2
        }
        return failureCount < 2
      },
    },
    mutations: {
      retry: false,
    },
  },
})

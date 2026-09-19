import { QueryClientProvider } from '@tanstack/react-query'
import { RouterProvider } from 'react-router-dom'
import { AuthProvider } from './features/auth/AuthProvider'
import { queryClient } from './app/queryClient'
import { router } from './app/router'

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      {/* AuthProvider sits inside QueryClientProvider so that auth-aware
          queries can be invalidated when the session changes. */}
      <AuthProvider>
        <RouterProvider router={router} />
      </AuthProvider>
    </QueryClientProvider>
  )
}

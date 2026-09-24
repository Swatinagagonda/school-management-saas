import { QueryClientProvider } from '@tanstack/react-query'
import { RouterProvider } from 'react-router-dom'
import { ConfirmProvider } from './components/ui/ConfirmProvider'
import { ToastProvider } from './components/ui/ToastProvider'
import { AuthProvider } from './features/auth/AuthProvider'
import { queryClient } from './app/queryClient'
import { router } from './app/router'

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      {/* AuthProvider sits inside QueryClientProvider so that auth-aware
          queries can be invalidated when the session changes. */}
      <AuthProvider>
        {/* Toasts and confirmations wrap the router rather than living in the
            shell: the login screen and the error boundary are outside the
            shell and still need to report failures. */}
        <ToastProvider>
          <ConfirmProvider>
            <RouterProvider router={router} />
          </ConfirmProvider>
        </ToastProvider>
      </AuthProvider>
    </QueryClientProvider>
  )
}

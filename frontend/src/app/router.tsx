import { createBrowserRouter } from 'react-router-dom'
import { LoginPage } from '@/features/auth/LoginPage'
import { ProtectedRoute } from '@/features/auth/ProtectedRoute'
import { RegisterSchoolPage } from '@/features/auth/RegisterSchoolPage'
import { SystemStatusPage } from '@/features/system/SystemStatusPage'

/**
 * Route tree.
 *
 * Phase 5 adds the authenticated app shell with nested routes. Routes are
 * created by the phase that needs them rather than stubbed in advance.
 */
export const router = createBrowserRouter([
  {
    path: '/login',
    element: <LoginPage />,
  },
  {
    path: '/register',
    element: <RegisterSchoolPage />,
  },
  {
    path: '/',
    element: (
      <ProtectedRoute>
        <SystemStatusPage />
      </ProtectedRoute>
    ),
  },
])

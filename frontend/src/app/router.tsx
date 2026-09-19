import { createBrowserRouter } from 'react-router-dom'
import { AppShell } from '@/components/layout/AppShell'
import { LoginPage } from '@/features/auth/LoginPage'
import { ProtectedRoute } from '@/features/auth/ProtectedRoute'
import { RegisterSchoolPage } from '@/features/auth/RegisterSchoolPage'
import { DashboardPage } from '@/features/dashboard/DashboardPage'
import { CampusesPage } from '@/features/settings/CampusesPage'
import { SchoolProfilePage } from '@/features/settings/SchoolProfilePage'
import { SessionsPage } from '@/features/settings/SessionsPage'

/**
 * Route tree.
 *
 * Authenticated routes are nested inside AppShell, so the sidebar and header
 * are rendered once rather than by every page. ProtectedRoute wraps the shell
 * itself, which means a new child route is guarded by default -- the safe
 * direction to forget something in.
 */
export const router = createBrowserRouter([
  { path: '/login', element: <LoginPage /> },
  { path: '/register', element: <RegisterSchoolPage /> },
  {
    path: '/',
    element: (
      <ProtectedRoute>
        <AppShell />
      </ProtectedRoute>
    ),
    children: [
      { index: true, element: <DashboardPage /> },
      { path: 'settings/school', element: <SchoolProfilePage /> },
      { path: 'settings/campuses', element: <CampusesPage /> },
      { path: 'settings/sessions', element: <SessionsPage /> },
    ],
  },
])

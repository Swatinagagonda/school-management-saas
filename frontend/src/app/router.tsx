import { createBrowserRouter } from 'react-router-dom'
import { AppShell } from '@/components/layout/AppShell'
import { LoginPage } from '@/features/auth/LoginPage'
import { ProtectedRoute } from '@/features/auth/ProtectedRoute'
import { RegisterSchoolPage } from '@/features/auth/RegisterSchoolPage'
import { DashboardPage } from '@/features/dashboard/DashboardPage'
import { CampusesPage } from '@/features/settings/CampusesPage'
import { SchoolProfilePage } from '@/features/settings/SchoolProfilePage'
import { SessionsPage } from '@/features/settings/SessionsPage'
import { AddGuardianPage } from '@/features/students/AddGuardianPage'
import { StudentDetailPage } from '@/features/students/StudentDetailPage'
import { StudentFormPage } from '@/features/students/StudentFormPage'
import { StudentsListPage } from '@/features/students/StudentsListPage'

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

      // Students. ProtectedRoute wraps the shell, so these are guarded;
      // per-permission checks live on the endpoints they call.
      { path: 'students', element: <StudentsListPage /> },
      { path: 'students/new', element: <StudentFormPage /> },
      { path: 'students/:id', element: <StudentDetailPage /> },
      { path: 'students/:id/edit', element: <StudentFormPage /> },
      { path: 'students/:id/guardians/new', element: <AddGuardianPage /> },

      { path: 'settings/school', element: <SchoolProfilePage /> },
      { path: 'settings/campuses', element: <CampusesPage /> },
      { path: 'settings/sessions', element: <SessionsPage /> },
    ],
  },
])

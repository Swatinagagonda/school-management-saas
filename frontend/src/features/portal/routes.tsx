import { lazy, type ComponentType } from 'react'
import { Outlet, type RouteObject } from 'react-router-dom'
import { NotFoundPage } from '@/components/layout/NotFoundPage'
import { FEES_PERMISSION, PARENT_PERMISSION, STUDENT_PERMISSION } from '@/features/auth/access'
import { ProtectedRoute } from '@/features/auth/ProtectedRoute'
import { PortalShell } from './PortalShell'

function page<M extends Record<string, unknown>>(load: () => Promise<M>, name: keyof M & string) {
  return lazy(async () => ({ default: (await load())[name] as ComponentType }))
}

const PortalDashboardPage = page(() => import('./PortalDashboardPage'), 'PortalDashboardPage')
const ChildrenPage = page(() => import('./ChildrenPage'), 'ChildrenPage')
const SubjectLayout = page(() => import('./SubjectLayout'), 'SubjectLayout')
const ProfilePage = page(() => import('./ProfilePage'), 'ProfilePage')
const AttendancePage = page(() => import('./AttendancePage'), 'AttendancePage')
const ResultsListPage = page(() => import('./ResultsPages'), 'ResultsListPage')
const ResultDetailPage = page(() => import('./ResultsPages'), 'ResultDetailPage')
const PortalTimetablePage = page(() => import('./PortalTimetablePage'), 'PortalTimetablePage')
const PortalHomeworkPage = page(() => import('./PortalHomeworkPage'), 'PortalHomeworkPage')
const InvoicesPage = page(() => import('./FeesPages'), 'InvoicesPage')
const PaymentsPage = page(() => import('./FeesPages'), 'PaymentsPage')
const PortalNoticesPage = page(() => import('./PortalNoticesPage'), 'PortalNoticesPage')
const InboxPage = page(() => import('@/features/notifications/InboxPage'), 'InboxPage')
const ChildLeavePage = page(() => import('./ChildLeavePage'), 'ChildLeavePage')
const ChildBusPage = page(() => import('./ChildBusPage'), 'ChildBusPage')
const StudyHelperPage = page(() => import('@/features/ai/StudyHelperPage'), 'StudyHelperPage')
const PortalLeavePage = page(() => import('./PortalLeavePage'), 'PortalLeavePage')
const ProgressPage = page(() => import('./ProgressPage'), 'ProgressPage')

/** The pages every subject has: a parent's child, or the student themselves. */
const subjectPages: RouteObject[] = [
  { index: true, element: <ProfilePage /> },
  { path: 'attendance', element: <AttendancePage /> },
  { path: 'results', element: <ResultsListPage /> },
  { path: 'results/:examId', element: <ResultDetailPage /> },
  // This year's own attendance and marks, exam by exam and subject by subject (owner, 2026-12-16, step P5).
  { path: 'progress', element: <ProgressPage /> },
  { path: 'timetable', element: <PortalTimetablePage /> },
  { path: 'homework', element: <PortalHomeworkPage /> },
]

/**
 * The parent and student portal.
 *
 * Each branch is guarded by the permission its endpoints need -- parent
 * pages by portal:parent, fee pages also by portal:fees, student pages by
 * portal:student -- so a student following a parent link lands back on the
 * portal home instead of on an error. That is a courtesy: the server refuses
 * every one of those calls to the wrong account whatever the router does.
 *
 * Student routes take no id. There is nothing in a /portal/me URL to change.
 */
export const portalRoute: RouteObject = {
  path: '/portal',
  element: (
    <ProtectedRoute anyPermission={[PARENT_PERMISSION, STUDENT_PERMISSION]}>
      <PortalShell />
    </ProtectedRoute>
  ),
  children: [
    { index: true, element: <PortalDashboardPage /> },
    { path: 'notices', element: <PortalNoticesPage /> },
    {
      path: 'leave',
      element: (
        <ProtectedRoute requirePermission={PARENT_PERMISSION} fallback="/portal">
          <PortalLeavePage />
        </ProtectedRoute>
      ),
    },
    { path: 'notifications', element: <InboxPage /> },
    {
      path: 'study-helper',
      element: (
        <ProtectedRoute requirePermission={STUDENT_PERMISSION} fallback="/portal">
          <StudyHelperPage />
        </ProtectedRoute>
      ),
    },
    {
      path: 'children',
      element: (
        <ProtectedRoute requirePermission={PARENT_PERMISSION} fallback="/portal">
          <Outlet />
        </ProtectedRoute>
      ),
      children: [
        { index: true, element: <ChildrenPage /> },
        {
          path: ':childId',
          element: <SubjectLayout />,
          children: [
            ...subjectPages,
            // A parent asks for their child's leave; students do not ask for their own.
            { path: 'leave', element: <ChildLeavePage /> },
            // The child's bus, live during a trip (owner, 2026-12-24, step T3): parents only, never the student.
            { path: 'bus', element: <ChildBusPage /> },
            {
              path: 'invoices',
              element: (
                <ProtectedRoute requirePermission={FEES_PERMISSION} fallback="/portal">
                  <InvoicesPage />
                </ProtectedRoute>
              ),
            },
            {
              path: 'payments',
              element: (
                <ProtectedRoute requirePermission={FEES_PERMISSION} fallback="/portal">
                  <PaymentsPage />
                </ProtectedRoute>
              ),
            },
          ],
        },
      ],
    },
    {
      path: 'me',
      element: (
        <ProtectedRoute requirePermission={STUDENT_PERMISSION} fallback="/portal">
          <SubjectLayout />
        </ProtectedRoute>
      ),
      children: subjectPages,
    },
    { path: '*', element: <NotFoundPage home="/portal" /> },
  ],
}

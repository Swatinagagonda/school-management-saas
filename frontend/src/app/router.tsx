import { createBrowserRouter } from 'react-router-dom'
import { AppShell } from '@/components/layout/AppShell'
import { ClassesPage } from '@/features/academics/ClassesPage'
import { CurriculumPage } from '@/features/academics/CurriculumPage'
import { SectionRosterPage } from '@/features/academics/SectionRosterPage'
import { SubjectsPage } from '@/features/academics/SubjectsPage'
import { AttendanceOverviewPage } from '@/features/attendance/AttendanceOverviewPage'
import { AttendanceRegisterPage } from '@/features/attendance/AttendanceRegisterPage'
import { MarkAttendancePage } from '@/features/attendance/MarkAttendancePage'
import { DefaultersPage } from '@/features/finance/DefaultersPage'
import { FeeCollectionPage } from '@/features/finance/FeeCollectionPage'
import { FinanceOverviewPage } from '@/features/finance/FinanceOverviewPage'
import { InvoicesPage } from '@/features/finance/InvoicesPage'
import { ExamsPage } from '@/features/exams/ExamsPage'
import { MarksEntryPage } from '@/features/exams/MarksEntryPage'
import { ResultsPage } from '@/features/exams/ResultsPage'
import { LoginPage } from '@/features/auth/LoginPage'
import { ProtectedRoute } from '@/features/auth/ProtectedRoute'
import { RegisterSchoolPage } from '@/features/auth/RegisterSchoolPage'
import { DashboardPage } from '@/features/dashboard/DashboardPage'
import { NoticeBoardPage } from '@/features/notices/NoticeBoardPage'
import { NoticesPage } from '@/features/notices/NoticesPage'
import { InboxPage } from '@/features/notifications/InboxPage'
import { ReportsPage } from '@/features/reports/ReportsPage'
import { PeriodSlotsPage } from '@/features/timetable/PeriodSlotsPage'
import { TeacherTimetablePage } from '@/features/timetable/TeacherTimetablePage'
import { TimetablePage } from '@/features/timetable/TimetablePage'
import { CampusesPage } from '@/features/settings/CampusesPage'
import { SchoolProfilePage } from '@/features/settings/SchoolProfilePage'
import { SessionsPage } from '@/features/settings/SessionsPage'
import { StaffDetailPage } from '@/features/staff/StaffDetailPage'
import { StaffFormPage } from '@/features/staff/StaffFormPage'
import { StaffListPage } from '@/features/staff/StaffListPage'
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

      // Teachers and staff.
      { path: 'staff', element: <StaffListPage /> },
      { path: 'staff/new', element: <StaffFormPage /> },
      { path: 'staff/:id', element: <StaffDetailPage /> },
      { path: 'staff/:id/edit', element: <StaffFormPage /> },

      // Academics: classes and their sections, the subject catalogue, each
      // class's curriculum, and the register for one section.
      { path: 'academics/classes', element: <ClassesPage /> },
      { path: 'academics/classes/:id/curriculum', element: <CurriculumPage /> },
      { path: 'academics/sections/:id', element: <SectionRosterPage /> },
      { path: 'academics/subjects', element: <SubjectsPage /> },

      // Attendance: the outstanding-registers overview, the marking screen
      // and the monthly grid.
      { path: 'attendance', element: <AttendanceOverviewPage /> },
      { path: 'attendance/mark', element: <MarkAttendancePage /> },
      { path: 'attendance/register', element: <AttendanceRegisterPage /> },

      // Fees and finance: the counter, the billing run, who owes what, and
      // the simple ledger.
      { path: 'fees', element: <FeeCollectionPage /> },
      { path: 'fees/invoices', element: <InvoicesPage /> },
      { path: 'fees/defaulters', element: <DefaultersPage /> },
      { path: 'finance', element: <FinanceOverviewPage /> },

      // Exams: setup and papers, marks entry, ranked results.
      { path: 'exams', element: <ExamsPage /> },
      { path: 'exams/marks', element: <MarksEntryPage /> },
      { path: 'exams/results', element: <ResultsPage /> },

      // Timetable: one section's week, one teacher's week, and the bell
      // schedule both are built from.
      { path: 'timetable', element: <TimetablePage /> },
      { path: 'timetable/teacher', element: <TeacherTimetablePage /> },
      { path: 'timetable/periods', element: <PeriodSlotsPage /> },

      // Reports: one hub for every report, driven by the server catalogue.
      { path: 'reports', element: <ReportsPage /> },

      // Communication: the board everyone reads, the management screen
      // behind notice:manage, and the caller's own inbox.
      { path: 'notices', element: <NoticeBoardPage /> },
      { path: 'notices/manage', element: <NoticesPage /> },
      { path: 'notifications', element: <InboxPage /> },

      { path: 'settings/school', element: <SchoolProfilePage /> },
      { path: 'settings/campuses', element: <CampusesPage /> },
      { path: 'settings/sessions', element: <SessionsPage /> },
    ],
  },
])

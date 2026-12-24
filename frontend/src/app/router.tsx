import { lazy, Suspense, type ComponentType } from 'react'
import { RoleOnly } from '@/components/layout/RoleOnly'
import { createBrowserRouter, Navigate, Outlet } from 'react-router-dom'
import { AppShell } from '@/components/layout/AppShell'
import { NotFoundPage } from '@/components/layout/NotFoundPage'
import { LoginPage } from '@/features/auth/LoginPage'
import { PortalLoginPage } from '@/features/auth/PortalLoginPage'
import { PlatformLoginPage } from '@/features/auth/PlatformLoginPage'
import { CHANGE_PASSWORD_PATH, ProtectedRoute } from '@/features/auth/ProtectedRoute'
import { portalRoute } from '@/features/portal/routes'
import { SchoolOrPlatformHome } from '@/features/platform/PlatformHome'
import { PageSkeleton } from '@/components/ui/States'
import { StudentFormPage } from './StudentFormRoute'

/**
 * Turns a named export into a lazy default export.
 *
 * Every page in this codebase is a named export, and `React.lazy` wants a
 * module whose default is the component. Without this each route would carry
 * the same six-line `.then(m => ({ default: m.X }))` incantation.
 */
function page<M extends Record<string, unknown>>(
  load: () => Promise<M>,
  name: keyof M & string,
) {
  return lazy(async () => ({ default: (await load())[name] as ComponentType }))
}

/*
 * Authenticated pages are loaded on demand.
 *
 * Eagerly importing all forty put the whole product in one 749 kB chunk, so a
 * teacher signing in to mark attendance downloaded the fee ledger, the exam
 * marksheet and the report hub before seeing anything. Splitting per route
 * means the first paint carries the shell and the page actually asked for.
 *
 * Login and ProtectedRoute stay eager, deliberately: they are on the critical
 * path for every visit, and lazily loading the screen a signed-out user is
 * about to be redirected to would add a network round trip to the first thing
 * they see.
 */
// The public sign-up is closed (owner, 2026-12-07): /register explains how a school joins.
const RegistrationClosedPage = page(() => import('@/features/auth/RegistrationClosedPage'), 'RegistrationClosedPage')
const ChangePasswordPage = page(() => import('@/features/auth/ChangePasswordPage'), 'ChangePasswordPage')
const ForgotPasswordPage = page(() => import('@/features/auth/ForgotPasswordPage'), 'ForgotPasswordPage')
const ResetPasswordPage = page(() => import('@/features/auth/ResetPasswordPage'), 'ResetPasswordPage')
const DashboardPage = page(() => import('@/features/dashboard/DashboardPage'), 'DashboardPage')

const StudentsListPage = page(() => import('@/features/students/StudentsListPage'), 'StudentsListPage')
const JoiningDocumentsStep = page(() => import('@/features/staff/joining/JoiningDocumentsStep'), 'JoiningDocumentsStep')
const JoiningClassesStep = page(() => import('@/features/staff/joining/JoiningClassesStep'), 'JoiningClassesStep')
const JoiningDonePage = page(() => import('@/features/staff/joining/JoiningDonePage'), 'JoiningDonePage')
const AdmissionDocumentsStep = page(() => import('@/features/students/admission/AdmissionDocumentsStep'), 'AdmissionDocumentsStep')
const AdmissionFeesStep = page(() => import('@/features/students/admission/AdmissionFeesStep'), 'AdmissionFeesStep')
const AdmissionDonePage = page(() => import('@/features/students/admission/AdmissionDonePage'), 'AdmissionDonePage')
const FormerStudentsPage = page(() => import('@/features/students/FormerStudentsPage'), 'FormerStudentsPage')
const StudentDetailPage = page(() => import('@/features/students/StudentDetailPage'), 'StudentDetailPage')
const AddGuardianPage = page(() => import('@/features/students/AddGuardianPage'), 'AddGuardianPage')
const BulkAdmissionPage = page(() => import('@/features/students/BulkAdmissionPage'), 'BulkAdmissionPage')
const EnquiriesPage = page(() => import('@/features/enquiries/EnquiriesPage'), 'EnquiriesPage')
const CertificatesIssuePage = page(() => import('@/features/certificates/CertificatesIssuePage'), 'CertificatesIssuePage')
const CertificatesHistoryPage = page(() => import('@/features/certificates/CertificatesHistoryPage'), 'CertificatesHistoryPage')
const HiringPage = page(() => import('@/features/hiring/HiringPage'), 'HiringPage')
const StudentPerformancePage = page(() => import('@/features/performance/StudentPerformancePage'), 'StudentPerformancePage')
const SectionPerformancePage = page(() => import('@/features/performance/SectionPerformancePage'), 'SectionPerformancePage')
const SubjectPerformancePage = page(() => import('@/features/performance/SubjectPerformancePage'), 'SubjectPerformancePage')
const CandidatePage = page(() => import('@/features/hiring/CandidatePage'), 'CandidatePage')
const QuestionBankPage = page(() => import('@/features/hiring/QuestionBankPage'), 'QuestionBankPage')
const ApplyPosterPage = page(() => import('@/features/hiring/ApplyPosterPage'), 'ApplyPosterPage')
const ApplyPage = page(() => import('@/features/hiring/ApplyPage'), 'ApplyPage')
const BusesPage = page(() => import('@/features/transport/BusesPage'), 'BusesPage')
const RoutesPage = page(() => import('@/features/transport/RoutesPage'), 'RoutesPage')
const RouteEditorPage = page(() => import('@/features/transport/RouteEditorPage'), 'RouteEditorPage')
const TransportChildrenPage = page(() => import('@/features/transport/ChildrenPage'), 'ChildrenPage')
const DrivePage = page(() => import('@/features/transport/DrivePage'), 'DrivePage')
const LivePage = page(() => import('@/features/transport/LivePage'), 'LivePage')
const TripsPage = page(() => import('@/features/transport/TripsPage'), 'TripsPage')
const TripDetailPage = page(() => import('@/features/transport/TripDetailPage'), 'TripDetailPage')
const AdmissionFormPrintPage = page(() => import('@/features/students/print/AdmissionFormPrintPage'), 'AdmissionFormPrintPage')

const StaffListPage = page(() => import('@/features/staff/StaffListPage'), 'StaffListPage')
const StaffFormPage = page(() => import('@/features/staff/StaffFormPage'), 'StaffFormPage')
const StaffDetailPage = page(() => import('@/features/staff/StaffDetailPage'), 'StaffDetailPage')

const ClassesPage = page(() => import('@/features/academics/ClassesPage'), 'ClassesPage')
const CurriculumPage = page(() => import('@/features/academics/CurriculumPage'), 'CurriculumPage')
const SectionRosterPage = page(() => import('@/features/academics/SectionRosterPage'), 'SectionRosterPage')
const SubjectsPage = page(() => import('@/features/academics/SubjectsPage'), 'SubjectsPage')

const AttendanceOverviewPage = page(() => import('@/features/attendance/AttendanceOverviewPage'), 'AttendanceOverviewPage')
const MarkAttendancePage = page(() => import('@/features/attendance/MarkAttendancePage'), 'MarkAttendancePage')
const AttendanceRegisterPage = page(() => import('@/features/attendance/AttendanceRegisterPage'), 'AttendanceRegisterPage')

const FeeCollectionPage = page(() => import('@/features/finance/FeeCollectionPage'), 'FeeCollectionPage')
const InvoicesPage = page(() => import('@/features/finance/InvoicesPage'), 'InvoicesPage')
const ReceiptsPage = page(() => import('@/features/finance/ReceiptsPage'), 'ReceiptsPage')
const FeeSetupPage = page(() => import('@/features/finance/FeeSetupPage'), 'FeeSetupPage')
const DefaultersPage = page(() => import('@/features/finance/DefaultersPage'), 'DefaultersPage')
const StaffAttendancePage = page(() => import('@/features/staffAttendance/StaffAttendancePage'), 'StaffAttendancePage')
const StaffMonthlyPage = page(() => import('@/features/staffAttendance/StaffMonthlyPage'), 'StaffMonthlyPage')
const SalaryPage = page(() => import('@/features/payroll/SalaryPage'), 'SalaryPage')
const MyLeavePage = page(() => import('@/features/leave/MyLeavePage'), 'MyLeavePage')
const MySalarySlipsPage = page(() => import('@/features/payroll/MySalarySlipsPage'), 'MySalarySlipsPage')
const LeaveRequestsPage = page(() => import('@/features/leave/LeaveRequestsPage'), 'LeaveRequestsPage')
const SalarySlipPrintPage = page(() => import('@/features/payroll/print/SalarySlipPrintPage'), 'SalarySlipPrintPage')
const MySalarySlipPrintPage = page(() => import('@/features/payroll/print/SalarySlipPrintPage'), 'MySalarySlipPrintPage')
const ScanAttendancePage = page(() => import('@/features/staffAttendance/ScanAttendancePage'), 'ScanAttendancePage')
const VerifyStaffCardPage = page(() => import('@/features/staff/VerifyStaffCardPage'), 'VerifyStaffCardPage')
const DailyCollectionsPage = page(() => import('@/features/finance/DailyCollectionsPage'), 'DailyCollectionsPage')
const ReceiptPrintPage = page(() => import('@/features/finance/print/ReceiptPrintPage'), 'ReceiptPrintPage')
const VoucherPrintPage = page(() => import('@/features/finance/print/VoucherPrintPage'), 'VoucherPrintPage')
const DailySheetPrintPage = page(() => import('@/features/finance/print/DailySheetPrintPage'), 'DailySheetPrintPage')
const ExamTimetablePrintPage = page(() => import('@/features/exams/print/ExamPrintPages'), 'ExamTimetablePrintPage')
const TimetablePrintPage = page(() => import('@/features/timetable/TimetablePrintPage'), 'TimetablePrintPage')
const AdmitCardsPrintPage = page(() => import('@/features/exams/print/ExamPrintPages'), 'AdmitCardsPrintPage')
const MarksheetsPrintPage = page(() => import('@/features/exams/print/ExamPrintPages'), 'MarksheetsPrintPage')
const TabulationPrintPage = page(() => import('@/features/exams/print/ExamPrintPages'), 'TabulationPrintPage')
const CombinedResultPrintPage = page(() => import('@/features/exams/print/ExamPrintPages'), 'CombinedResultPrintPage')
const FinanceOverviewPage = page(() => import('@/features/finance/FinanceOverviewPage'), 'FinanceOverviewPage')

const ExamsPage = page(() => import('@/features/exams/ExamsPage'), 'ExamsPage')
const MarksEntryPage = page(() => import('@/features/exams/MarksEntryPage'), 'MarksEntryPage')
const ResultsPage = page(() => import('@/features/exams/ResultsPage'), 'ResultsPage')
const GradingScalePage = page(() => import('@/features/exams/GradingScalePage'), 'GradingScalePage')

const TimetablePage = page(() => import('@/features/timetable/TimetablePage'), 'TimetablePage')
const TeacherTimetablePage = page(() => import('@/features/timetable/TeacherTimetablePage'), 'TeacherTimetablePage')
const PeriodSlotsPage = page(() => import('@/features/timetable/PeriodSlotsPage'), 'PeriodSlotsPage')
const HomeworkPage = page(() => import('@/features/homework/HomeworkPage'), 'HomeworkPage')

const ReportsPage = page(() => import('@/features/reports/ReportsPage'), 'ReportsPage')

const NoticeBoardPage = page(() => import('@/features/notices/NoticeBoardPage'), 'NoticeBoardPage')
const NoticesPage = page(() => import('@/features/notices/NoticesPage'), 'NoticesPage')
const InboxPage = page(() => import('@/features/notifications/InboxPage'), 'InboxPage')

const SchoolProfilePage = page(() => import('@/features/settings/SchoolProfilePage'), 'SchoolProfilePage')
const CampusesPage = page(() => import('@/features/settings/CampusesPage'), 'CampusesPage')
const SessionsPage = page(() => import('@/features/settings/SessionsPage'), 'SessionsPage')
const IdCardsPrintPage = page(() => import('@/features/idcards/IdCardsPrintPage'), 'IdCardsPrintPage')
const IdCardDesignPage = page(() => import('@/features/settings/IdCardDesignPage'), 'IdCardDesignPage')
const ChooseDesignPage = page(() => import('@/features/idcards/ChooseDesignPage'), 'ChooseDesignPage')
const SchoolPicturesPage = page(() => import('@/features/idcards/SchoolPicturesPage'), 'SchoolPicturesPage')
const IdCardStyleEditorPage = page(() => import('@/features/idcards/IdCardStyleEditorPage'), 'IdCardStyleEditorPage')
const DocumentsSettingsPage = page(() => import('@/features/settings/DocumentsSettingsPage'), 'DocumentsSettingsPage')
const AdminAccessPage = page(() => import('@/features/adminaccess/AdminAccessPage'), 'AdminAccessPage')
const AiSettingsPage = page(() => import('@/features/settings/AiSettingsPage'), 'AiSettingsPage')
const QuestionPaperPrintPage = page(() => import('@/features/ai/QuestionPaperPrintPage'), 'QuestionPaperPrintPage')
const HelpPage = page(() => import('@/features/help/HelpPage'), 'HelpPage')
const PlatformSchoolsPage = page(() => import('@/features/platform/PlatformSchoolsPage'), 'PlatformSchoolsPage')
const PlatformSchoolPage = page(() => import('@/features/platform/PlatformSchoolPage'), 'PlatformSchoolPage')
const PlatformPaymentsPage = page(() => import('@/features/platform/PlatformPaymentsPage'), 'PlatformPaymentsPage')
const RecordPaymentPage = page(() => import('@/features/platform/RecordPaymentPage'), 'RecordPaymentPage')
const PlatformPlansPage = page(() => import('@/features/platform/PlatformPlansPage'), 'PlatformPlansPage')
const PlatformSettingsPage = page(() => import('@/features/platform/PlatformPlansPage'), 'PlatformSettingsPage')
const PlatformEndingSoonPage = page(() => import('@/features/platform/PlatformPlansPage'), 'PlatformEndingSoonPage')
const PlatformDemoPage = page(() => import('@/features/platform/PlatformDemoPage'), 'PlatformDemoPage')
const ParentAlertsSettingsPage = page(() => import('@/features/messaging/ParentAlertsSettingsPage'), 'ParentAlertsSettingsPage')
const MessagesPage = page(() => import('@/features/messaging/MessagesPage'), 'MessagesPage')
const OnlinePaymentsPage = page(() => import('@/features/payments/OnlinePaymentsPage'), 'OnlinePaymentsPage')
const PayPage = page(() => import('@/features/payments/PayPage'), 'PayPage')
const SimulatedCheckoutPage = page(() => import('@/features/payments/PayPage'), 'SimulatedCheckoutPage')
const PrivacyPage = page(() => import('@/features/legal/LegalPages'), 'PrivacyPage')
const TermsPage = page(() => import('@/features/legal/LegalPages'), 'TermsPage')

/**
 * Route tree.
 *
 * Authenticated routes are nested inside AppShell, so the sidebar and header
 * are rendered once rather than by every page. ProtectedRoute wraps the shell
 * itself, which means a new child route is guarded by default -- the safe
 * direction to forget something in.
 *
 * The shell also supplies the one Suspense boundary and the one error
 * boundary these lazy children need, so neither is repeated per route.
 */
export const router = createBrowserRouter([
  // Two sign-in doors, one check behind them: the office and a family are
  // met in their own words. See SignInForm for why neither refuses the
  // other's accounts.
  { path: '/login', element: <LoginPage /> },
  { path: '/portal/login', element: <PortalLoginPage /> },
  // The Super Admin's own door, from the lock on the main portal page (2026-11-07).
  { path: '/platform/sign-in', element: <PlatformLoginPage /> },
  // The privacy notice and terms (drafts): public, plain background, outside the shell.
  { path: '/privacy', element: <Suspense fallback={<PageSkeleton />}><PrivacyPage /></Suspense> },
  { path: '/terms', element: <Suspense fallback={<PageSkeleton />}><TermsPage /></Suspense> },
  {
    // Its own Suspense: this route sits outside the shell, which is where the
    // shared boundary lives.
    path: '/register',
    element: (
      <Suspense fallback={<PageSkeleton />}>
        <RegistrationClosedPage />
      </Suspense>
    ),
  },
  {
    // Public: a candidate applying through a school's apply link (2026-12-16).
    // No sign-in; the link's code is the key, and the page shows only the
    // school, its open posts and its notice.
    path: '/apply/:code',
    element: (
      <Suspense fallback={<PageSkeleton />}>
        <ApplyPage />
      </Suspense>
    ),
  },
  {
    // Public: a parent paying a fee from a reminder's link. No sign-in; the
    // link itself is the key, and the server shows no more than paying needs.
    path: '/pay/:token',
    element: (
      <Suspense fallback={<PageSkeleton />}>
        <PayPage />
      </Suspense>
    ),
  },
  {
    // Public, test mode only: the simulated gateway's UPI page.
    path: '/pay/:token/simulated/:linkId',
    element: (
      <Suspense fallback={<PageSkeleton />}>
        <SimulatedCheckoutPage />
      </Suspense>
    ),
  },
  {
    // Public: getting back in without the password.
    path: '/forgot-password',
    element: (
      <Suspense fallback={<PageSkeleton />}>
        <ForgotPasswordPage />
      </Suspense>
    ),
  },
  {
    // Public: the landing page of an emailed reset link.
    path: '/reset-password',
    element: (
      <Suspense fallback={<PageSkeleton />}>
        <ResetPasswordPage />
      </Suspense>
    ),
  },
  {
    // Outside both shells: the one screen a temporary password may reach.
    path: CHANGE_PASSWORD_PATH,
    element: (
      <ProtectedRoute>
        <Suspense fallback={<PageSkeleton />}>
          <ChangePasswordPage />
        </Suspense>
      </ProtectedRoute>
    ),
  },

  // Parents and students: their own shell and routes (P5).
  portalRoute,

  {
    // Printouts: staff only, and outside the shell so the paper carries no
    // menu. Each opens in its own tab from the screen that offers it.
    path: '/print',
    element: (
      <ProtectedRoute staffArea>
        <Suspense fallback={<PageSkeleton />}>
          {/* Printed pages keep the light colours on screen too: they show the paper. */}
          <div data-fixed-colors><Outlet /></div>
        </Suspense>
      </ProtectedRoute>
    ),
    children: [
      { path: 'receipt/:id', element: <ReceiptPrintPage /> },
      { path: 'admission-form/:id', element: <AdmissionFormPrintPage /> },
      { path: 'voucher/:id', element: <VoucherPrintPage /> },
      { path: 'vouchers', element: <VoucherPrintPage /> },
      { path: 'daily', element: <DailySheetPrintPage /> },
      { path: 'salary-slip/:id', element: <SalarySlipPrintPage /> },
      { path: 'my-salary-slip/:id', element: <MySalarySlipPrintPage /> },
      { path: 'salary-slips/:period', element: <SalarySlipPrintPage /> },
      { path: 'exam-timetable/:examId', element: <ExamTimetablePrintPage /> },
      { path: 'timetable', element: <RoleOnly permission="timetable:read"><TimetablePrintPage /></RoleOnly> },
      { path: 'admit-cards/:examId', element: <AdmitCardsPrintPage /> },
      { path: 'marksheets/:examId', element: <MarksheetsPrintPage /> },
      { path: 'tabulation/:examId', element: <TabulationPrintPage /> },
      { path: 'combined-result', element: <CombinedResultPrintPage /> },
      { path: 'question-paper', element: <QuestionPaperPrintPage /> },
    ],
  },

  {
    // Staff check-in: full screen and straight to the camera, outside the
    // shell so nothing sits between the person scanning and the next card.
    path: '/scan',
    element: (
      <ProtectedRoute staffArea requirePermission="staff_attendance:mark">
        <Suspense fallback={<PageSkeleton />}>
          <ScanAttendancePage />
        </Suspense>
      </ProtectedRoute>
    ),
  },

  {
    path: '/',
    // staffArea: a parent or student signing in lands in the portal, not on
    // an empty staff menu. Staff, including teacher-parents, are unaffected.
    element: (
      <ProtectedRoute staffArea>
        <AppShell />
      </ProtectedRoute>
    ),
    children: [
      { index: true, element: <SchoolOrPlatformHome><DashboardPage /></SchoolOrPlatformHome> },

      // Students. ProtectedRoute wraps the shell, so these are guarded;
      // per-permission checks live on the endpoints they call.
      { path: 'students', element: <RoleOnly permission="student:read"><StudentsListPage /></RoleOnly> },
      { path: 'students/former', element: <RoleOnly permission="student:read"><FormerStudentsPage /></RoleOnly> },
      { path: 'students/new', element: <RoleOnly permission="student:create"><StudentFormPage /></RoleOnly> },
      // Admission steps 2 and 3 (owner, 2026-11-06): documents, then the papers for the family.
      { path: 'students/admit/:id/profile', element: <RoleOnly permission="student:update"><StudentFormPage admission /></RoleOnly> },
      { path: 'students/admit/:id/documents', element: <RoleOnly permission="student:create"><AdmissionDocumentsStep /></RoleOnly> },
      // Admission step Fees (owner, 2026-12-07): for whoever makes fee bills or collects fees.
      { path: 'students/admit/:id/fees', element: <RoleOnly anyPermission={['fee:generate', 'fee:collect']}><AdmissionFeesStep /></RoleOnly> },
      { path: 'students/admit/:id/done', element: <RoleOnly permission="student:create"><AdmissionDonePage /></RoleOnly> },
      { path: 'students/bulk', element: <RoleOnly permission="student:create"><BulkAdmissionPage /></RoleOnly> },
      { path: 'students/:id', element: <RoleOnly permission="student:read"><StudentDetailPage /></RoleOnly> },
      { path: 'students/:id/edit', element: <RoleOnly permission="student:update"><StudentFormPage /></RoleOnly> },
      { path: 'students/:id/guardians/new', element: <RoleOnly permission="student:update"><AddGuardianPage /></RoleOnly> },
      { path: 'enquiries', element: <RoleOnly permission="enquiry:read"><EnquiriesPage /></RoleOnly> },
      { path: 'performance', element: <RoleOnly permission="performance:read"><StudentPerformancePage /></RoleOnly> },
      { path: 'performance/sections/:id', element: <RoleOnly permission="performance:read"><SectionPerformancePage /></RoleOnly> },
      { path: 'performance/sections/:sectionId/subjects/:subjectId', element: <RoleOnly permission="performance:read"><SubjectPerformancePage /></RoleOnly> },
      { path: 'certificates', element: <RoleOnly permission="certificate:issue"><CertificatesIssuePage /></RoleOnly> },
      { path: 'certificates/history', element: <RoleOnly permission="certificate:read"><CertificatesHistoryPage /></RoleOnly> },
      // Staff hiring (owner, 2026-12-15, step H1).
      { path: 'hiring', element: <RoleOnly permission="hiring:manage"><HiringPage /></RoleOnly> },
      // The interview question bank (owner, 2026-12-16, V87, step Q1).
      // The apply link's poster (owner, 2026-12-16, step A2).
      { path: 'hiring/apply-poster', element: <RoleOnly permission="hiring:manage"><ApplyPosterPage /></RoleOnly> },
      { path: 'hiring/questions', element: <RoleOnly permission="hiring:manage"><QuestionBankPage /></RoleOnly> },
      { path: 'hiring/:id', element: <RoleOnly permission="hiring:manage"><CandidatePage /></RoleOnly> },
      // Bus tracking, step T1 (owner, 2026-12-24).
      { path: 'transport', element: <RoleOnly permission="transport:manage"><BusesPage /></RoleOnly> },
      { path: 'transport/routes', element: <RoleOnly permission="transport:manage"><RoutesPage /></RoleOnly> },
      { path: 'transport/routes/:id', element: <RoleOnly permission="transport:manage"><RouteEditorPage /></RoleOnly> },
      { path: 'transport/students', element: <RoleOnly permission="transport:manage"><TransportChildrenPage /></RoleOnly> },
      // Step T5 (owner, 2026-12-24): the live view, the trips and one trip's replay.
      { path: 'transport/live', element: <RoleOnly permission="transport:manage"><LivePage /></RoleOnly> },
      { path: 'transport/trips', element: <RoleOnly permission="transport:manage"><TripsPage /></RoleOnly> },
      { path: 'transport/trips/:id', element: <RoleOnly permission="transport:manage"><TripDetailPage /></RoleOnly> },
      // The driver's own trips (owner, 2026-12-24, step T2).
      { path: 'drive', element: <RoleOnly permission="transport:drive"><DrivePage /></RoleOnly> },

      // Teachers and staff.
      { path: 'staff', element: <RoleOnly permission="staff:read"><StaffListPage /></RoleOnly> },
      { path: 'staff/new', element: <RoleOnly permission="staff:create"><StaffFormPage /></RoleOnly> },
      // Adding a staff member in four steps (owner, 2026-11-07).
      { path: 'staff/join/:id/documents', element: <RoleOnly permission="staff:create"><JoiningDocumentsStep /></RoleOnly> },
      { path: 'staff/join/:id/classes', element: <RoleOnly permission="staff:create"><JoiningClassesStep /></RoleOnly> },
      { path: 'staff/join/:id/done', element: <RoleOnly permission="staff:create"><JoiningDonePage /></RoleOnly> },
      { path: 'staff/attendance', element: <RoleOnly permission="staff_attendance:read"><StaffAttendancePage /></RoleOnly> },
      // Staff attendance across a month, like the students' (owner, 2026-11-06).
      { path: 'staff/attendance/monthly', element: <RoleOnly permission="staff_attendance:read"><StaffMonthlyPage /></RoleOnly> },
      { path: 'staff/:id', element: <RoleOnly permission="staff:read"><StaffDetailPage /></RoleOnly> },
      { path: 'staff/:id/edit', element: <RoleOnly permission="staff:update"><StaffFormPage /></RoleOnly> },
      // Where a staff ID card's QR code leads (printed in capitals: routes ignore case).
      { path: 'v', element: <RoleOnly permission="staff_card:verify"><VerifyStaffCardPage /></RoleOnly> },
      { path: 'v/:code', element: <RoleOnly permission="staff_card:verify"><VerifyStaffCardPage /></RoleOnly> },

      // Academics: classes and their sections, the subject catalogue, each
      // class's curriculum, and the register for one section.
      { path: 'academics/classes', element: <RoleOnly permission="academics:read"><ClassesPage /></RoleOnly> },
      { path: 'academics/classes/:id/curriculum', element: <RoleOnly permission="academics:read"><CurriculumPage /></RoleOnly> },
      { path: 'academics/sections/:id', element: <RoleOnly permission="academics:read"><SectionRosterPage /></RoleOnly> },
      { path: 'academics/subjects', element: <RoleOnly permission="academics:read"><SubjectsPage /></RoleOnly> },

      // Attendance: the outstanding-registers overview, the marking screen
      // and the monthly grid.
      { path: 'attendance', element: <RoleOnly permission="attendance:read"><AttendanceOverviewPage /></RoleOnly> },
      { path: 'attendance/mark', element: <RoleOnly permission="attendance:mark"><MarkAttendancePage /></RoleOnly> },
      { path: 'attendance/register', element: <RoleOnly permission="attendance:read"><AttendanceRegisterPage /></RoleOnly> },

      // Fees and finance: the counter, the billing run, who owes what, and
      // the simple ledger.
      { path: 'fees', element: <RoleOnly permission="fee:collect"><FeeCollectionPage /></RoleOnly> },
      { path: 'fees/invoices', element: <RoleOnly permission="invoice:read"><InvoicesPage /></RoleOnly> },
      { path: 'fees/setup', element: <RoleOnly permission="invoice:read"><FeeSetupPage /></RoleOnly> },
      { path: 'fees/receipts', element: <RoleOnly permission="invoice:read"><ReceiptsPage /></RoleOnly> },
      { path: 'fees/daily', element: <RoleOnly permission="invoice:read"><DailyCollectionsPage /></RoleOnly> },
      { path: 'payroll', element: <RoleOnly permission="payroll:read"><SalaryPage /></RoleOnly> },
      // Leave: your own, and the requests whoever decides works through.
      { path: 'leave/mine', element: <RoleOnly permission="leave:request" notForRole="PRINCIPAL"><MyLeavePage /></RoleOnly> },
      { path: 'my/salary-slips', element: <RoleOnly notForRole="PRINCIPAL"><MySalarySlipsPage /></RoleOnly> },
      { path: 'leave/requests', element: <RoleOnly anyPermission={['leave:approve', 'attendance:mark']}><LeaveRequestsPage /></RoleOnly> },
      { path: 'fees/defaulters', element: <RoleOnly permission="report:financial"><DefaultersPage /></RoleOnly> },
      { path: 'finance', element: <RoleOnly permission="report:financial"><FinanceOverviewPage /></RoleOnly> },

      // Exams: setup and papers, marks entry, ranked results.
      { path: 'exams', element: <RoleOnly permission="result:read"><ExamsPage /></RoleOnly> },
      { path: 'exams/marks', element: <RoleOnly permission="marks:enter"><MarksEntryPage /></RoleOnly> },
      { path: 'exams/results', element: <RoleOnly permission="result:read"><ResultsPage /></RoleOnly> },
      { path: 'exams/grading', element: <RoleOnly permission="result:read"><GradingScalePage /></RoleOnly> },

      // Timetable: one section's week, one teacher's week, and the bell
      // schedule both are built from.
      { path: 'timetable', element: <TimetablePage /> },
      { path: 'timetable/teacher', element: <RoleOnly permission="timetable:read"><TeacherTimetablePage /></RoleOnly> },
      { path: 'timetable/periods', element: <RoleOnly permission="timetable:manage"><PeriodSlotsPage /></RoleOnly> },

      // Homework: teachers post for their own class and subject; families read it in the portal.
      { path: 'homework', element: <RoleOnly anyPermission={['homework:read', 'homework:post']}><HomeworkPage /></RoleOnly> },

      // Reports: one hub for every report, driven by the server catalogue.
      { path: 'reports', element: <RoleOnly anyPermission={['report:academic', 'report:financial', 'staff_attendance:read']}><ReportsPage /></RoleOnly> },

      // Communication: the board everyone reads, the management screen
      // behind notice:manage, and the caller's own inbox.
      { path: 'notices', element: <RoleOnly permission="notice:read"><NoticeBoardPage /></RoleOnly> },
      { path: 'notices/manage', element: <RoleOnly permission="notice:manage"><NoticesPage /></RoleOnly> },
      { path: 'notifications', element: <InboxPage /> },

      { path: 'settings/school', element: <RoleOnly permission="school:read"><SchoolProfilePage /></RoleOnly> },
      { path: 'id-cards', element: <RoleOnly permission="id_card:bulk"><IdCardsPrintPage /></RoleOnly> },
      // Arranged around what a school does (owner, 2026-12-11): Print, Choose design (a gallery), School pictures;
      // a ready-made design's options are behind its Edit.
      { path: 'id-cards/design', element: <RoleOnly permission="id_card:design"><ChooseDesignPage /></RoleOnly> },
      { path: 'id-cards/design/edit', element: <RoleOnly permission="id_card:design"><IdCardDesignPage /></RoleOnly> },
      { path: 'id-cards/pictures', element: <RoleOnly permission="id_card:design"><SchoolPicturesPage /></RoleOnly> },
      // A saved card style's editor (2026-12-03): the Design page's own permission.
      { path: 'id-cards/design/styles/:id', element: <RoleOnly permission="id_card:design"><IdCardStyleEditorPage /></RoleOnly> },
      // The design was Settings › ID card design until 2026-11-30: old links still arrive.
      { path: 'settings/id-card-design', element: <Navigate to="/id-cards/design" replace /> },
      { path: 'settings/documents', element: <RoleOnly permission="school:configure"><DocumentsSettingsPage /></RoleOnly> },
      { path: 'help', element: <HelpPage /> },
      // Super Admin (2026-11-07): a platform account only; the server checks platform:manage on every call.
      { path: 'platform/schools', element: <RoleOnly permission="platform:manage"><PlatformSchoolsPage /></RoleOnly> },
      { path: 'platform/schools/:id', element: <RoleOnly permission="platform:manage"><PlatformSchoolPage /></RoleOnly> },
      { path: 'platform/ending-soon', element: <RoleOnly permission="platform:manage"><PlatformEndingSoonPage /></RoleOnly> },
      { path: 'platform/payments', element: <RoleOnly permission="platform:manage"><PlatformPaymentsPage /></RoleOnly> },
      { path: 'platform/payments/record', element: <RoleOnly permission="platform:manage"><RecordPaymentPage /></RoleOnly> },
      { path: 'platform/plans', element: <RoleOnly permission="platform:manage"><PlatformPlansPage /></RoleOnly> },
      { path: 'platform/settings', element: <RoleOnly permission="platform:manage"><PlatformSettingsPage /></RoleOnly> },
      { path: 'platform/demo', element: <RoleOnly permission="platform:manage"><PlatformDemoPage /></RoleOnly> },
      { path: 'settings/campuses', element: <RoleOnly permission="school:read"><CampusesPage /></RoleOnly> },
      { path: 'settings/sessions', element: <RoleOnly permission="academics:manage"><SessionsPage /></RoleOnly> },
      { path: 'settings/parent-alerts', element: <RoleOnly permission="messaging:manage"><ParentAlertsSettingsPage /></RoleOnly> },
      { path: 'messages', element: <RoleOnly permission="messaging:manage"><MessagesPage /></RoleOnly> },
      // The principal chooses what each school admin may use (2026-11-30).
      { path: 'admin-access', element: <RoleOnly permission="role:manage"><AdminAccessPage /></RoleOnly> },
      { path: 'ai', element: <RoleOnly permission="ai:configure"><AiSettingsPage /></RoleOnly> },
      { path: 'settings/online-payments', element: <RoleOnly permission="payment_gateway:manage"><OnlinePaymentsPage /></RoleOnly> },

      { path: '*', element: <NotFoundPage /> },
    ],
  },
])

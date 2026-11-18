import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as portalApi from '@/api/endpoints/portal'
import type {
  AttendanceSummaryResponse,
  AuthenticatedUser,
  PortalDashboard,
  PortalProfile,
  StudentResultResponse,
  TimetableGridResponse,
} from '@/api/types'
import { apiError, feelessParentUser, parentUser, renderPortal } from './testing'

/* ------------------------------------------------------------------ mocks */

const auth = vi.hoisted(() => ({ current: null as AuthenticatedUser | null }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: auth.current,
    isInitialising: false,
    isAuthenticated: auth.current !== null,
    signIn: async () => {},
    signOut: async () => {},
    can: (permission: string) => auth.current?.permissions.includes(permission) ?? false,
    hasRole: (role: string) => auth.current?.roles.includes(role) ?? false,
  }),
}))

vi.mock('@/api/endpoints/portal', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/api/endpoints/portal')>()),
  fetchPortalDashboard: vi.fn(),
  fetchPortalNotices: vi.fn(),
  fetchChildren: vi.fn(),
  fetchProfile: vi.fn(),
  fetchAttendance: vi.fn(),
  fetchResults: vi.fn(),
  fetchResult: vi.fn(),
  fetchTimetable: vi.fn(),
  fetchChildInvoices: vi.fn(),
  fetchChildPayments: vi.fn(),
}))

vi.mock('@/api/endpoints/notifications', () => ({
  fetchUnreadCount: vi.fn().mockResolvedValue({ unread: 0 }),
}))

const api = vi.mocked(portalApi)

/* --------------------------------------------------------------- fixtures */

const CHILD = 'child-ayesha'

const profile: PortalProfile = {
  id: CHILD,
  admissionNumber: 'ADM-001',
  firstName: 'Ayesha',
  lastName: 'Khan',
  fullName: 'Ayesha Khan',
  dateOfBirth: '2015-01-01',
  gender: 'FEMALE',
  status: 'ACTIVE',
  sessionName: '2026-2027',
  className: 'Grade 5',
  sectionName: 'A',
  rollNumber: '7',
  relationship: 'MOTHER',
}

const dashboard: PortalDashboard = {
  viewer: 'PARENT',
  notices: 3,
  children: [
    {
      id: CHILD,
      fullName: 'Ayesha Khan',
      className: 'Grade 5',
      sectionName: 'A',
      attendancePercentage: '92.50',
      belowMinimum: false,
      publishedResults: 1,
      balanceDue: '3000.00',
    },
  ],
}

const attendance: AttendanceSummaryResponse = {
  studentId: CHILD,
  studentName: 'Ayesha Khan',
  admissionNumber: 'ADM-001',
  from: '2026-04-01',
  to: '2026-09-24',
  presentDays: 37,
  absentDays: 3,
  lateDays: 0,
  halfDays: 0,
  excusedDays: 0,
  countedDays: 40,
  percentage: '92.50',
  minimumPercentage: '75.00',
  belowMinimum: false,
}

const result: StudentResultResponse = {
  studentId: CHILD,
  studentName: 'Ayesha Khan',
  admissionNumber: 'ADM-001',
  className: 'Grade 5',
  sectionName: 'A',
  examName: 'Midterm',
  subjects: [
    {
      subjectId: 'maths',
      subjectName: 'Mathematics',
      subjectCode: 'MATH',
      maxMarks: '100',
      passingMarks: '40',
      marksObtained: '72',
      absent: false,
      passed: true,
      percentage: '72.00',
      grade: 'B',
      remarks: 'Steady work this term',
    },
  ],
  totalMarks: '72',
  totalMaxMarks: '100',
  percentage: '72.00',
  grade: 'B',
  passed: true,
  outcome: 'PASS',
  subjectsPassed: 1,
  subjectsFailed: 0,
  subjectsAbsent: 0,
  sectionRank: 2,
  classRank: 3,
  sectionSize: 30,
  published: true,
}

function signInAs(current: AuthenticatedUser) {
  auth.current = current
}

beforeEach(() => {
  vi.clearAllMocks()
  signInAs(parentUser())
  api.fetchProfile.mockResolvedValue(profile)
  // The shell picks the child from the dashboard: every test starts from the normal one, so none
  // inherits another test's "no children" (2026-11-13).
  api.fetchPortalDashboard.mockResolvedValue(dashboard)
})

/* ------------------------------------------------------------------ tests */

describe('Parent dashboard', () => {
  it('shows a loading state, then one card per child with the balance due', async () => {
    let resolve: (value: PortalDashboard) => void = () => {}
    api.fetchPortalDashboard.mockReturnValue(new Promise((r) => (resolve = r)))

    renderPortal('/portal')

    expect(await screen.findAllByRole('status', { name: 'Loading' })).not.toHaveLength(0)
    resolve(dashboard)

    expect(await screen.findByRole('heading', { name: 'Ayesha Khan' })).toBeInTheDocument()
    expect(screen.getByText('92.50%')).toBeInTheDocument()
    expect(screen.getByText('₹3,000.00')).toBeInTheDocument()
    expect(screen.getByText('3 notices on the board')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Open Ayesha's records/ })).toHaveAttribute(
      'href',
      `/portal/children/${CHILD}`,
    )
  })

  it('explains an empty account instead of showing a blank page', async () => {
    api.fetchPortalDashboard.mockResolvedValue({ ...dashboard, children: [] })

    renderPortal('/portal')

    expect(await screen.findByText('No children are shared with you yet')).toBeInTheDocument()
  })

  it('offers a retry when the school cannot be reached', async () => {
    api.fetchPortalDashboard.mockRejectedValueOnce(apiError(0, 'INTERNAL_ERROR', 'Could not reach the server.'))
    api.fetchPortalDashboard.mockResolvedValueOnce(dashboard)

    renderPortal('/portal')

    await userEvent.click(await screen.findByRole('button', { name: 'Try again' }))
    expect(await screen.findByRole('heading', { name: 'Ayesha Khan' })).toBeInTheDocument()
  })
})

describe('Children list', () => {
  it('lists exactly the children the server returned', async () => {
    api.fetchChildren.mockResolvedValue([
      { id: CHILD, fullName: 'Ayesha Khan', className: 'Grade 5', sectionName: 'A', status: 'ACTIVE', relationship: 'MOTHER' },
      { id: 'child-ella', fullName: 'Ella Khan', className: null, sectionName: null, status: 'GRADUATED', relationship: 'MOTHER' },
    ])

    renderPortal('/portal/children')

    const links = await screen.findAllByRole('link', { name: /Khan/ })
    expect(links.map((link) => link.getAttribute('href'))).toEqual([
      `/portal/children/${CHILD}`,
      '/portal/children/child-ella',
    ])
    expect(screen.getByText('Graduated')).toBeInTheDocument()
  })

  it('shows an empty state when no child is shared', async () => {
    api.fetchChildren.mockResolvedValue([])
    renderPortal('/portal/children')
    expect(await screen.findByText('No children are shared with you yet')).toBeInTheDocument()
  })
})

describe('A child', () => {
  it('shows the profile with the tabs a fee-holding parent may use', async () => {
    renderPortal(`/portal/children/${CHILD}`)

    expect(await screen.findByRole('heading', { name: 'Ayesha Khan' })).toBeInTheDocument()
    expect(screen.getByText('ADM-001')).toBeInTheDocument()
    expect(screen.getByText('Mother')).toBeInTheDocument()

    // One menu row since 2026-11-06: the child's pages sit in the portal's own navigation.
    const tabs = within(screen.getAllByRole('navigation', { name: 'Portal' })[0]!)
    expect(await tabs.findByRole('link', { name: 'Fees' })).toBeInTheDocument()
    expect(tabs.getByRole('link', { name: 'Payments' })).toBeInTheDocument()
    expect(api.fetchProfile).toHaveBeenCalledWith({ kind: 'child', childId: CHILD })
  })

  it('lets the tabs wrap from a tablet up, so none runs past a laptop’s edge; a phone scrolls sideways', async () => {
    renderPortal(`/portal/children/${CHILD}`)
    const tabs = (await screen.findAllByTestId('portal-tabs'))[0]!
    expect(tabs).toHaveClass('overflow-x-auto', 'sm:flex-wrap', 'sm:overflow-x-visible')
    expect(await within(tabs).findByRole('link', { name: 'My alerts' })).toBeInTheDocument()
  })

  it('says "not available" for a 404, and asks the server for nothing else', async () => {
    api.fetchProfile.mockRejectedValue(apiError(404, 'RESOURCE_NOT_FOUND', `Child not found: ${CHILD}`))

    renderPortal(`/portal/children/${CHILD}/attendance`)

    expect(await screen.findByText('Not available')).toBeInTheDocument()
    expect(screen.getByText(/not shared with your account/)).toBeInTheDocument()
    // The server's wording is not repeated, and a 404 is not worth retrying.
    expect(screen.queryByText(/Child not found/)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
    expect(api.fetchAttendance).not.toHaveBeenCalled()
  })

  it('explains a 403 as an account without access', async () => {
    api.fetchProfile.mockRejectedValue(apiError(403, 'ACCESS_DENIED'))
    renderPortal(`/portal/children/${CHILD}`)
    expect(await screen.findByText('Not available to your account')).toBeInTheDocument()
  })

  it('explains a 401 as a session that has ended', async () => {
    api.fetchProfile.mockRejectedValue(apiError(401, 'TOKEN_EXPIRED'))
    renderPortal(`/portal/children/${CHILD}`)
    expect(await screen.findByText('Your session has ended')).toBeInTheDocument()
  })

  it('shows attendance, and opens the day an absence alert linked to', async () => {
    api.fetchAttendance.mockResolvedValue(attendance)

    renderPortal(`/portal/children/${CHILD}/attendance?date=2026-04-06`)

    expect(await screen.findByText('92.50%')).toBeInTheDocument()
    expect(screen.getByText('37')).toBeInTheDocument()
    expect(api.fetchAttendance).toHaveBeenCalledWith({ kind: 'child', childId: CHILD }, '2026-04-06', '2026-04-06')
  })

  it('lists published results and opens one', async () => {
    api.fetchResults.mockResolvedValue([
      { id: 'exam-mid', name: 'Midterm', examType: 'MIDTERM', startDate: '2026-09-01', endDate: '2026-09-10', publishedAt: null },
    ])
    api.fetchResult.mockResolvedValue(result)

    renderPortal(`/portal/children/${CHILD}/results`)
    await userEvent.click(await screen.findByRole('link', { name: /Midterm/ }))

    // The total, the desktop table and the phone list each show it.
    expect(await screen.findAllByText('72 / 100')).not.toHaveLength(0)
    // The teacher's remark reaches the parent.
    expect(screen.getAllByText('Teacher: Steady work this term')).not.toHaveLength(0)
    expect(screen.getByText('2 of 30')).toBeInTheDocument()
    expect(api.fetchResult).toHaveBeenCalledWith({ kind: 'child', childId: CHILD }, 'exam-mid')
  })

  it('shows no results before any are published', async () => {
    api.fetchResults.mockResolvedValue([])
    renderPortal(`/portal/children/${CHILD}/results`)
    expect(await screen.findByText('No results published yet')).toBeInTheDocument()
  })

  it('treats an unpublished exam as not available', async () => {
    api.fetchResult.mockRejectedValue(apiError(404, 'RESOURCE_NOT_FOUND', 'No published results found for this exam'))
    renderPortal(`/portal/children/${CHILD}/results/exam-final`)
    expect(await screen.findByText(/could not find this result/)).toBeInTheDocument()
  })

  it('shows an empty timetable when the school has not published one', async () => {
    const empty: TimetableGridResponse = {
      scope: 'SECTION', scopeId: 's', scopeName: 'Grade 5 - A', sessionName: '2026-2027',
      workingDays: [1, 2, 3, 4, 5], slots: [], entries: [], unstaffed: 0,
    }
    api.fetchTimetable.mockResolvedValue(empty)
    renderPortal(`/portal/children/${CHILD}/timetable`)
    expect(await screen.findByText('No timetable yet')).toBeInTheDocument()
  })
})

describe('Fees (portal:fees)', () => {
  it('shows invoices and payments to a parent holding portal:fees', async () => {
    api.fetchChildInvoices.mockResolvedValue([
      {
        id: 'inv-1', invoiceNumber: 'INV-2026-000001', studentId: CHILD, studentName: 'Ayesha Khan',
        admissionNumber: 'ADM-001', billingPeriod: '2026-09', dueDate: '2026-09-10', discountAmount: '0.00', fineAmount: '0.00', netAmount: '5000.00',
        paidAmount: '2000.00', balanceAmount: '3000.00', status: 'PARTIALLY_PAID', fineWaived: false,
      },
    ])
    api.fetchChildPayments.mockResolvedValue([
      {
        id: 'pay-1', receiptNumber: 'RCP-2026-000001', amount: '2000.00', method: 'CASH',
        referenceNumber: 'REF-1', paymentDate: '2026-09-12', status: 'COMPLETED', reversal: false,
      },
    ])

    renderPortal(`/portal/children/${CHILD}/invoices`)
    expect(await screen.findByText('Partially paid')).toBeInTheDocument()
    expect(screen.getByText('₹3,000.00')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('link', { name: 'Payments' }))
    expect(await screen.findByText('RCP-2026-000001')).toBeInTheDocument()
    expect(api.fetchChildInvoices).toHaveBeenCalledWith(CHILD)
  })

  it('shows an empty state before any invoice is issued', async () => {
    api.fetchChildInvoices.mockResolvedValue([])
    renderPortal(`/portal/children/${CHILD}/invoices`)
    expect(await screen.findByText('No fee bills yet')).toBeInTheDocument()
  })

  it('hides the fee tabs and sends a parent without portal:fees away from fee pages', async () => {
    signInAs(feelessParentUser())
    const [card] = dashboard.children
    if (!card) throw new Error('fixture has a child')
    api.fetchPortalDashboard.mockResolvedValue({ ...dashboard, children: [{ ...card, balanceDue: null }] })

    const router = renderPortal(`/portal/children/${CHILD}/invoices`)

    await waitFor(() => expect(router.state.location.pathname).toBe('/portal'))
    expect(api.fetchChildInvoices).not.toHaveBeenCalled()
    expect(screen.queryByText('Balance due')).not.toBeInTheDocument()

    // Wait for the child page itself: the dashboard card also has the
    // child's name as a heading, so that alone would not prove we arrived.
    await router.navigate(`/portal/children/${CHILD}`)
    await screen.findByRole('heading', { name: 'Ayesha Khan' })
    const tabs = within(screen.getAllByRole('navigation', { name: 'Portal' })[0]!)
    expect(await tabs.findByRole('link', { name: 'Leave' })).toBeInTheDocument()
    expect(tabs.queryByRole('link', { name: 'Fees' })).not.toBeInTheDocument()
    expect(tabs.queryByRole('link', { name: 'Payments' })).not.toBeInTheDocument()
  })

  it('shows the server refusal if a fee call is ever denied', async () => {
    api.fetchChildPayments.mockRejectedValue(apiError(403, 'ACCESS_DENIED'))
    renderPortal(`/portal/children/${CHILD}/payments`)
    expect(await screen.findByText('Not available to your account')).toBeInTheDocument()
  })
})

describe('Notices', () => {
  it('renders the board the server returns', async () => {
    api.fetchPortalNotices.mockResolvedValue([
      { id: 'n1', title: 'Sports day', content: 'Friday at 9', pinned: true, publishFrom: '2026-09-20T09:00:00Z' },
    ])
    renderPortal('/portal/notices')
    expect(await screen.findByRole('heading', { name: 'Sports day' })).toBeInTheDocument()
    expect(screen.getByLabelText('Pinned')).toBeInTheDocument()
  })

  it('shows an empty board', async () => {
    api.fetchPortalNotices.mockResolvedValue([])
    renderPortal('/portal/notices')
    expect(await screen.findByText('No notices right now')).toBeInTheDocument()
  })
})

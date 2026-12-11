import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as dashboardApi from '@/api/endpoints/dashboard'
import * as enquiriesApi from '@/api/endpoints/enquiries'
import * as financeApi from '@/api/endpoints/finance'
import * as leaveApi from '@/api/endpoints/leave'
import * as noticesApi from '@/api/endpoints/notices'
import * as schoolApi from '@/api/endpoints/schoolAdmin'
import * as staffAttendanceApi from '@/api/endpoints/staffAttendance'
import type { ClassBoard, ClassFees, Dashboard, MoneyFigures, StaffDayBoard } from '@/api/types'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { DashboardPage } from './DashboardPage'

const auth = vi.hoisted(() => ({ permissions: [] as string[], campusId: null as string | null }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { firstName: 'Nadia', schoolName: 'Green Valley', roles: [], permissions: auth.permissions, campusId: auth.campusId },
    can: (permission: string) => auth.permissions.includes(permission),
    refreshUser: vi.fn(),
  }),
}))

vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchDashboard: vi.fn() }))
vi.mock('@/features/scope/useCampusScope', () => ({
  useCampusScope: () => ({ campusId: auth.campusId ?? '', setCampusId: () => {}, campuses: [{ id: 'c-north', name: 'North', code: 'N', primary: false, active: true }], hasChoice: false }),
}))
vi.mock('@/api/endpoints/dashboard', () => ({
  fetchMoneyFigures: vi.fn(),
  fetchStudentFigures: vi.fn(),
  fetchStaffFigures: vi.fn(),
  fetchClassBoard: vi.fn(),
  fetchClassFees: vi.fn(),
  fetchMyCollection: vi.fn(),
}))
vi.mock('@/api/endpoints/staffAttendance', () => ({ fetchStaffDay: vi.fn() }))
vi.mock('@/api/endpoints/finance', () => ({ fetchCollectionSummary: vi.fn(), fetchPayments: vi.fn() }))
vi.mock('@/api/endpoints/notices', () => ({ fetchNoticeBoard: vi.fn() }))
vi.mock('@/api/endpoints/enquiries', () => ({ fetchEnquiries: vi.fn(), fetchEnquiryCounts: vi.fn() }))
// A teacher's dashboard asks for student leave: no class of their own here, so no card.
vi.mock('@/api/endpoints/leave', () => ({
  fetchStudentLeaveBoard: vi.fn().mockResolvedValue({ classTeacherOf: [], requests: [] }),
  fetchLeaveRequests: vi.fn().mockResolvedValue([]),
  // "Principal away" (2026-12-07): not away, and this reader may not change it, unless a test says so.
  fetchPrincipalAway: vi.fn().mockResolvedValue({ away: false, until: null, canChange: false, principalHasStaffRecord: true }),
  markPrincipalAway: vi.fn(),
  principalBack: vi.fn(),
}))

const page = (content: unknown[], totalElements: number) => ({
  content, totalElements, page: 0, size: 1, totalPages: 1, first: true, last: true,
})

const adminDashboard: Dashboard = {
  school: { name: 'Green Valley', code: 'GV', status: 'ACTIVE', currency: 'INR', timezone: 'Asia/Kolkata', profileComplete: true },
  subscription: { planCode: 'FREE', planName: 'Free Forever', maxCampuses: 1 },
  usage: { campuses: 1, maxCampuses: 1, activeUsers: 4, academicSessions: 1 },
  setupTasks: [
    { key: 'profile', label: 'Complete your school profile', description: 'Contact details', done: false, available: true, actionPath: '/settings/school' },
    { key: 'classes', label: 'Create classes', description: 'Soon', done: false, available: false, actionPath: '/academics/classes' },
  ],
} as unknown as Dashboard

const board: ClassBoard = {
  date: '2026-10-02',
  rows: [
    { sectionId: 's1', className: 'Grade 5', sectionName: 'A', strength: 3, present: 2, absent: 0, leave: 1, notMarked: 0 },
    { sectionId: 's2', className: 'Grade 6', sectionName: 'B', strength: 2, present: 0, absent: 0, leave: 0, notMarked: 2 },
  ],
  totals: { strength: 5, present: 2, absent: 0, leave: 1, notMarked: 2 },
}

const fees: ClassFees = {
  month: '2026-10',
  rows: [
    { sectionId: 's1', className: 'Grade 5', sectionName: 'A', billed: '15000.00', paid: '3000.00', balance: '12000.00' },
    { sectionId: 's2', className: 'Grade 6', sectionName: 'B', billed: '0.00', paid: '0.00', balance: '0.00' },
  ],
  totals: { billed: '15000.00', paid: '3000.00', balance: '12000.00' },
}

// November 2025 to October 2026.
const months = Array.from({ length: 12 }, (_, i) => {
  const month = i < 2 ? `2025-${11 + i}` : `2026-${String(i - 1).padStart(2, '0')}`
  return { month, income: '0.00', expenses: '0.00', billed: '0.00', paid: '0.00', unpaid: '0.00' }
})
months[10] = { ...months[10]!, expenses: '700.00' }
months[11] = { month: '2026-10', income: '3000.00', expenses: '1200.00', billed: '15000.00', paid: '3000.00', unpaid: '12000.00' }

const money: MoneyFigures = {
  today: '2026-10-02',
  yearStart: '2026-04-01',
  income: { today: '3000.00', month: '3000.00', year: '41000.00' },
  expenses: { today: '1200.00', month: '1200.00', year: '1900.00' },
  netThisMonth: '1800.00',
  unpaidInvoices: 4,
  outstanding: '12000.00',
  months,
}

const staffDay = {
  date: '2026-10-02',
  lateAfter: '09:15:00',
  atSchool: 2,
  notMarked: 1,
  staff: [
    { staffId: 'a', name: 'Priya', status: 'PRESENT' },
    { staffId: 'b', name: 'Ravi', status: 'LATE' },
    { staffId: 'c', name: 'Meena' },
  ],
} as unknown as StaffDayBoard

function renderDashboard() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <MemoryRouter>
          <DashboardPage />
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

/** Opens "School figures", where the long figures fold (Step D), as a person would. */
async function openFigures() {
  await userEvent.click(await screen.findByRole('button', { name: /School figures/ }))
}

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  vi.mocked(dashboardApi).fetchClassBoard.mockResolvedValue(board)
  vi.mocked(dashboardApi).fetchClassFees.mockResolvedValue(fees)
  vi.mocked(dashboardApi).fetchMoneyFigures.mockResolvedValue(money)
  vi.mocked(dashboardApi).fetchStudentFigures.mockResolvedValue({
    total: 12, boys: 7, girls: 5, other: 0, parents: 9, parentsWithLogin: 4,
  })
  vi.mocked(dashboardApi).fetchStaffFigures.mockResolvedValue({ total: 3, male: 1, female: 2, other: 0 })
  vi.mocked(staffAttendanceApi).fetchStaffDay.mockResolvedValue(staffDay)
  vi.mocked(noticesApi).fetchNoticeBoard.mockResolvedValue([])
  vi.mocked(schoolApi).fetchDashboard.mockResolvedValue(adminDashboard)
  vi.mocked(financeApi).fetchCollectionSummary.mockResolvedValue({
    from: '2026-10-01', to: '2026-10-02', billed: '15000.00', collected: '3000.00', outstanding: '12000.00',
    expenses: '1200.00', netPosition: '1800.00', collectedByMethod: { CASH: '3000.00' }, expensesByCategory: [],
  })
  vi.mocked(financeApi).fetchPayments.mockResolvedValue(page([], 0) as never)
})

describe('Dashboard', () => {
  it("gives a teacher the registers class by class, and nothing about money", async () => {
    auth.permissions = ['student:read', 'attendance:read', 'attendance:mark', 'notice:read']

    renderDashboard()

    expect(await screen.findByRole('heading', { name: /Nadia/ })).toBeInTheDocument()
    expect(await screen.findByText('2/5')).toBeInTheDocument()
    expect(screen.getByText('40% · 1 not taken')).toBeInTheDocument()

    const table = screen.getByRole('table')
    expect(within(table).getByRole('columnheader', { name: 'Not marked' })).toBeInTheDocument()
    expect(within(table).queryByRole('columnheader', { name: 'Billed' })).not.toBeInTheDocument()
    const grade6 = within(table).getByRole('row', { name: /Grade 6 B/ })
    expect(within(grade6).getByText('Not taken')).toBeInTheDocument()
    expect(within(table).getByRole('rowheader', { name: 'Total' })).toBeInTheDocument()

    expect(screen.getByText('7 boys · 5 girls')).toBeInTheDocument()
    // Offered once, under Quick links. The strip used to repeat the same
    // icons; that made three copies of one list on screen at once, counting
    // "+ New" in the top bar.
    expect(screen.getByRole('link', { name: /Mark attendance/ })).toHaveAttribute('href', '/attendance/mark')

    // The banner greets, then states live figures -- and only the ones this
    // reader may see. A teacher has no staff:read, so the staff count is
    // absent rather than zero. "1 class still to mark" is Grade 6 B, the one
    // section whose register is entirely unmarked.
    const facts = await screen.findByText('12 students · 1 class still to mark')
    const banner = facts.closest('section')!
    expect(banner).toHaveTextContent(/Good (morning|afternoon|evening), Nadia/)
    expect(banner).not.toHaveTextContent(/staff/i)
    // The school names the mark for a screen reader; the sidebar prints it.
    expect(within(banner).getByRole('img', { name: 'Green Valley' })).toBeInTheDocument()
    // No shortcut row: that list lives in the top bar and Quick links.
    expect(within(banner).queryAllByRole('link')).toHaveLength(0)

    // The register is one click from the figure that reports it.
    const studentCard = screen.getByRole('figure', { name: 'Student attendance today' }).closest('[class*="rounded"]') as HTMLElement
    expect(within(studentCard).getByRole('link', { name: /Take attendance/ })).toHaveAttribute('href', '/attendance/mark')

    expect(schoolApi.fetchDashboard).not.toHaveBeenCalled()
    expect(dashboardApi.fetchMoneyFigures).not.toHaveBeenCalled()
    expect(dashboardApi.fetchClassFees).not.toHaveBeenCalled()
    expect(dashboardApi.fetchStaffFigures).not.toHaveBeenCalled()
    expect(staffAttendanceApi.fetchStaffDay).not.toHaveBeenCalled()
    expect(financeApi.fetchCollectionSummary).not.toHaveBeenCalled()
    expect(screen.queryByText('Income and expenses')).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Collect fees/ })).not.toBeInTheDocument()
    // Enquiries are the office's: no card, and nothing asked for.
    expect(screen.queryByTestId('enquiries-card')).not.toBeInTheDocument()
    expect(enquiriesApi.fetchEnquiries).not.toHaveBeenCalled()
  })

  it('gives an administrator people, money, charts, class fees and the staff ring', async () => {
    auth.permissions = [
      'dashboard:admin', 'student:read', 'staff:read', 'attendance:read', 'report:financial', 'dashboard:finance', 'invoice:read',
      'notice:read', 'fee:collect', 'staff_attendance:read', 'staff_attendance:mark',
    ]

    renderDashboard()

    // People, split.
    expect(await screen.findByText('7 boys · 5 girls')).toBeInTheDocument()
    expect(screen.getByText('4 with a login')).toBeInTheDocument()
    expect(await screen.findByText('1 male · 2 female')).toBeInTheDocument()

    // The same banner for an administrator, who may also see staff.
    expect(await screen.findByText('12 students · 3 staff · 1 class still to mark')).toBeInTheDocument()

    // Quick links is a chosen six, not everything this reader may reach.
    // They hold staff_attendance:read and invoice:read, yet neither Staff
    // attendance nor Daily collection is in the panel -- both stay in the
    // "+ New" menu and the navigation.
    const quick = screen.getByRole('heading', { name: 'Quick links' }).closest('[class*="rounded"]') as HTMLElement
    expect(within(quick).getByRole('link', { name: 'Reports' })).toBeInTheDocument()
    expect(within(quick).getByRole('link', { name: 'Collect fee' })).toBeInTheDocument()
    expect(within(quick).queryByRole('link', { name: /Staff attendance/ })).not.toBeInTheDocument()
    expect(within(quick).queryByRole('link', { name: /Daily collection/ })).not.toBeInTheDocument()

    // The staff ring carries its own action, because this reader may mark.
    const staffCard = screen.getByRole('figure', { name: 'Staff attendance today' }).closest('[class*="rounded"]') as HTMLElement
    expect(within(staffCard).getByRole('link', { name: /Mark staff attendance/ })).toHaveAttribute('href', '/staff/attendance')
    expect(within(staffCard).queryByRole('link', { name: /Open staff register/ })).not.toBeInTheDocument()

    // Needs your attention does not restate what those two rings already say.
    const attention = screen.getByRole('heading', { name: 'Needs your attention' }).closest('[class*="rounded"]') as HTMLElement
    expect(attention).not.toHaveTextContent(/no register today/i)
    expect(attention).not.toHaveTextContent(/staff not marked/i)

    // Money: today, month and year; net and dues. Under School figures for an administrator.
    await openFigures()
    const collected = await screen.findByRole('row', { name: /^Collected/ })
    expect(within(collected).getAllByText('₹3,000.00')).toHaveLength(2)
    expect(within(collected).getByText('₹41,000.00')).toBeInTheDocument()
    expect(within(screen.getByRole('row', { name: /^Spent/ })).getByText('₹1,900.00')).toBeInTheDocument()
    expect(screen.getByText('₹1,800.00')).toBeInTheDocument()
    expect(screen.getByText('4 unpaid fee bills')).toBeInTheDocument()

    // Class by class with fees, totalled by the server.
    const classes = screen.getByRole('row', { name: /^Grade 5 A/ })
    expect(within(classes).getByText('₹15,000.00')).toBeInTheDocument()
    expect(within(classes).getByText('₹12,000.00')).toBeInTheDocument()
    const total = screen.getByRole('rowheader', { name: 'Total' }).closest('tr')!
    expect(within(total).getByText('5')).toBeInTheDocument()
    expect(within(total).getByText('₹15,000.00')).toBeInTheDocument()

    // The charts carry their figures as tables for screen readers.
    const income = screen.getByRole('table', { name: 'Income and expenses by month' })
    expect(within(income).getByRole('row', { name: /October 2026/ })).toHaveTextContent('₹3,000.00₹1,200.00')
    expect(within(income).getByRole('row', { name: /September 2026/ })).toHaveTextContent('₹700.00')
    const feesChart = screen.getByRole('table', { name: "Each month's fees, paid and unpaid" })
    expect(within(feesChart).getByRole('row', { name: /October 2026/ })).toHaveTextContent('₹3,000.00₹12,000.00')

    // Two rings now, so each assertion names the one it means.
    // Students today: the ring says what a single present-out-of-strength
    // figure cannot -- an absence and an untaken register are not the same.
    // totals: 5 children -- 2 present, 1 on leave, 2 in registers nobody took.
    const studentRing = await screen.findByRole('figure', { name: 'Student attendance today' })
    expect(within(studentRing).getByText('Present').closest('li')).toHaveTextContent('40%')
    expect(within(studentRing).getByText('On leave').closest('li')).toHaveTextContent('20%')
    // Only 40% present, yet nobody is absent: two registers are simply untaken.
    // The old present-out-of-strength bar could not tell those apart.
    expect(within(studentRing).getByText('Absent').closest('li')).toHaveTextContent('0')
    expect(within(studentRing).getByText('Not marked').closest('li')).toHaveTextContent('40%')

    // Staff today.
    expect(await screen.findByText('2/3')).toBeInTheDocument()
    const staffRing = screen.getByRole('figure', { name: 'Staff attendance today' })
    expect(within(staffRing).getByText('Not marked').closest('li')).toHaveTextContent('1')

    expect(screen.getByText('Finish setting up')).toBeInTheDocument()
    expect(screen.queryByText('Create classes')).not.toBeInTheDocument()
  })

  it('gives an accountant the fees class by class without asking for registers', async () => {
    auth.permissions = ['student:read', 'staff:read', 'report:financial', 'dashboard:finance', 'invoice:read', 'notice:read']

    renderDashboard()

    // Money leads for an accountant, open; class by class is under School figures.
    expect(await screen.findByRole('row', { name: /^Collected/ })).toBeInTheDocument()
    await openFigures()
    const row = await screen.findByRole('row', { name: /^Grade 5 A/ })
    expect(within(row).getByText('₹3,000.00')).toBeInTheDocument()
    expect(screen.queryByRole('columnheader', { name: 'Present' })).not.toBeInTheDocument()
    expect(dashboardApi.fetchClassBoard).not.toHaveBeenCalled()
    expect(screen.queryByText('Present today')).not.toBeInTheDocument()
  })

  it('shows a panel error without taking down the rest of the page', async () => {
    auth.permissions = ['attendance:read', 'notice:read']
    vi.mocked(noticesApi).fetchNoticeBoard.mockRejectedValue(new Error('offline'))

    renderDashboard()

    expect(await screen.findByRole('row', { name: /^Grade 5 A/ })).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Try again' })).toBeInTheDocument()
  })

  it("a branch admin's money card says it is their campus only (2026-12-01)", async () => {
    auth.permissions = ['report:financial', 'dashboard:finance']
    auth.campusId = 'c-north'
    renderDashboard()
    await openFigures()
    expect(await screen.findByText(/North campus only/)).toBeInTheDocument()
    auth.campusId = null
  })

  it("Self collection (Admin access, 2026-12-01): only the admin's own takings, and no school money", async () => {
    auth.permissions = ['dashboard:own_collection', 'report:financial']
    vi.mocked(dashboardApi).fetchMyCollection.mockResolvedValue({
      today: '2026-12-01', yearStart: '2026-04-01', collected: { today: '1000.50', month: '2500.00', year: '12000.00' },
    })

    renderDashboard()

    expect(await screen.findByRole('heading', { name: 'My collection' })).toBeInTheDocument()
    expect(await screen.findByText('Only the fees you collected. A reversed receipt is taken off.')).toBeInTheDocument()
    expect(vi.mocked(dashboardApi).fetchMoneyFigures).not.toHaveBeenCalled()
    expect(vi.mocked(dashboardApi).fetchClassFees).not.toHaveBeenCalled()
  })

  it('says so when nothing was recorded in twelve months, rather than drawing empty bars', async () => {
    auth.permissions = ['report:financial', 'dashboard:finance']
    vi.mocked(dashboardApi).fetchMoneyFigures.mockResolvedValue({
      ...money,
      months: months.map((m) => ({ ...m, income: '0.00', expenses: '0.00', billed: '0.00', paid: '0.00', unpaid: '0.00' })),
    })

    renderDashboard()

    await openFigures()
    expect(await screen.findAllByText('Nothing recorded in these twelve months yet.')).toHaveLength(2)
  })

  it('folds the long figures under "School figures", says what is inside, and remembers it open', async () => {
    auth.permissions = [
      'dashboard:admin', 'student:read', 'staff:read', 'attendance:read', 'report:financial', 'dashboard:finance', 'invoice:read', 'notice:read',
    ]
    renderDashboard()
    const toggle = await screen.findByRole('button', { name: /School figures/ })
    expect(toggle).toHaveAttribute('aria-expanded', 'false')
    expect(toggle).toHaveTextContent('Class by class, income and expenses, twelve months, recent payments, school and plan')
    expect(screen.queryByRole('heading', { name: 'Class by class' })).not.toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Twelve months' })).not.toBeInTheDocument()

    await userEvent.click(toggle)
    expect(toggle).toHaveAttribute('aria-expanded', 'true')
    for (const name of ['Class by class', 'Income and expenses', 'Twelve months', 'Recent payments']) {
      expect(await screen.findByRole('heading', { name }), name).toBeInTheDocument()
    }
    expect(localStorage.getItem('dashboard.figuresOpen')).toBe('1')
  })

  it('every card a role saw before is still on its dashboard, open or under School figures', async () => {
    const roles: Record<string, [permissions: string[], cards: string[]]> = {
      admin: [['dashboard:admin', 'student:read', 'staff:read', 'attendance:read', 'attendance:mark', 'report:financial', 'dashboard:finance',
        'invoice:read', 'notice:read', 'staff_attendance:read', 'staff_attendance:mark', 'fee:collect'],
        ['Students today', 'Staff today', 'Quick links', 'Needs your attention', 'Notice board', 'Class by class',
          'Income and expenses', 'Twelve months', 'Recent payments']],
      accountant: [['student:read', 'staff:read', 'report:financial', 'dashboard:finance', 'invoice:read', 'notice:read', 'fee:collect'],
        ['Quick links', 'Needs your attention', 'Notice board', 'Class by class', 'Income and expenses', 'Twelve months', 'Recent payments']],
      teacher: [['student:read', 'attendance:read', 'attendance:mark', 'notice:read'],
        ['Students today', 'Needs your attention', 'Notice board', 'Class by class']],
    }
    for (const [role, [permissions, cards]] of Object.entries(roles)) {
      auth.permissions = permissions
      localStorage.clear()
      const { unmount } = render(
        <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
          <ToastProvider><MemoryRouter><DashboardPage /></MemoryRouter></ToastProvider>
        </QueryClientProvider>,
      )
      await screen.findByRole('heading', { name: 'Needs your attention' })
      const figures = screen.queryByRole('button', { name: /School figures/ })
      if (figures) await userEvent.click(figures)
      for (const name of cards) expect(await screen.findByRole('heading', { name }), `${role}: ${name}`).toBeInTheDocument()
      unmount()
    }
  })

  it("a teacher's Class by class stays open, and with nothing else to fold there is no School figures", async () => {
    auth.permissions = ['student:read', 'attendance:read', 'attendance:mark', 'notice:read']
    renderDashboard()
    expect(await screen.findByRole('row', { name: /^Grade 5 A/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /School figures/ })).not.toBeInTheDocument()
  })
})

/* "Principal away" (owner, 2026-12-07): one quiet line, not a banner. */
describe('Principal away', () => {
  it('everyone on the staff reads one quiet line while the principal is away', async () => {
    auth.permissions = ['leave:request']
    vi.mocked(leaveApi.fetchPrincipalAway).mockResolvedValue({ away: true, until: '2026-12-12', canChange: false, principalHasStaffRecord: true })
    renderDashboard()
    expect(await screen.findByText(/Principal away until 12/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Back now' })).not.toBeInTheDocument()
  })

  it('the principal or an admin marks it with a date, and ends it with Back now', async () => {
    auth.permissions = ['leave:approve']
    vi.mocked(leaveApi.fetchPrincipalAway).mockResolvedValue({ away: false, until: null, canChange: true, principalHasStaffRecord: true })
    vi.mocked(leaveApi.markPrincipalAway).mockResolvedValue({ away: true, until: '2026-12-12', canChange: true, principalHasStaffRecord: true })
    const user = userEvent.setup()
    renderDashboard()
    await user.click(await screen.findByRole('button', { name: 'Principal away?' }))
    const date = screen.getByLabelText('Away until')
    await user.clear(date)
    await user.type(date, '2026-12-12')
    await user.click(screen.getByRole('button', { name: 'Mark' }))
    await waitFor(() => expect(leaveApi.markPrincipalAway).toHaveBeenCalledWith('2026-12-12'))
  })

  it('nothing shows when the principal is here and the reader cannot change it', async () => {
    auth.permissions = ['leave:request']
    renderDashboard()
    await waitFor(() => expect(leaveApi.fetchPrincipalAway).toHaveBeenCalled())
    expect(screen.queryByText(/Principal away/)).not.toBeInTheDocument()
  })
})

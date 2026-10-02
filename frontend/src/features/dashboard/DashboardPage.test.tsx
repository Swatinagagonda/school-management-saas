import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as dashboardApi from '@/api/endpoints/dashboard'
import * as financeApi from '@/api/endpoints/finance'
import * as noticesApi from '@/api/endpoints/notices'
import * as schoolApi from '@/api/endpoints/schoolAdmin'
import * as staffAttendanceApi from '@/api/endpoints/staffAttendance'
import type { ClassBoard, ClassFees, Dashboard, MoneyFigures, StaffDayBoard } from '@/api/types'
import { DashboardPage } from './DashboardPage'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { firstName: 'Nadia', schoolName: 'Green Valley', roles: [], permissions: auth.permissions },
    can: (permission: string) => auth.permissions.includes(permission),
  }),
}))

vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchDashboard: vi.fn() }))
vi.mock('@/api/endpoints/dashboard', () => ({
  fetchMoneyFigures: vi.fn(),
  fetchStudentFigures: vi.fn(),
  fetchStaffFigures: vi.fn(),
  fetchClassBoard: vi.fn(),
  fetchClassFees: vi.fn(),
}))
vi.mock('@/api/endpoints/staffAttendance', () => ({ fetchStaffDay: vi.fn() }))
vi.mock('@/api/endpoints/finance', () => ({ fetchCollectionSummary: vi.fn(), fetchPayments: vi.fn() }))
vi.mock('@/api/endpoints/notices', () => ({ fetchNoticeBoard: vi.fn() }))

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
      <MemoryRouter>
        <DashboardPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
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
    expect(await screen.findByText('2 / 5')).toBeInTheDocument()
    expect(screen.getByText('40% · 1 class not taken')).toBeInTheDocument()

    const table = screen.getByRole('table')
    expect(within(table).getByRole('columnheader', { name: 'Not marked' })).toBeInTheDocument()
    expect(within(table).queryByRole('columnheader', { name: 'Billed' })).not.toBeInTheDocument()
    const grade6 = within(table).getByRole('row', { name: /Grade 6 B/ })
    expect(within(grade6).getByText('Not taken')).toBeInTheDocument()
    expect(within(table).getByRole('rowheader', { name: 'Total' })).toBeInTheDocument()

    expect(screen.getByText('7 boys · 5 girls')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Mark attendance/ })).toHaveAttribute('href', '/attendance/mark')

    expect(schoolApi.fetchDashboard).not.toHaveBeenCalled()
    expect(dashboardApi.fetchMoneyFigures).not.toHaveBeenCalled()
    expect(dashboardApi.fetchClassFees).not.toHaveBeenCalled()
    expect(dashboardApi.fetchStaffFigures).not.toHaveBeenCalled()
    expect(staffAttendanceApi.fetchStaffDay).not.toHaveBeenCalled()
    expect(financeApi.fetchCollectionSummary).not.toHaveBeenCalled()
    expect(screen.queryByText('Income and expenses')).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Collect fees/ })).not.toBeInTheDocument()
  })

  it('gives an administrator people, money, charts, class fees and the staff ring', async () => {
    auth.permissions = [
      'dashboard:admin', 'student:read', 'staff:read', 'attendance:read', 'report:financial', 'invoice:read',
      'notice:read', 'fee:collect', 'staff_attendance:read',
    ]

    renderDashboard()

    // People, split.
    expect(await screen.findByText('7 boys · 5 girls')).toBeInTheDocument()
    expect(screen.getByText('4 with a portal login')).toBeInTheDocument()
    expect(await screen.findByText('1 male · 2 female')).toBeInTheDocument()

    // Money: today, month and year; net and dues.
    const collected = await screen.findByRole('row', { name: /^Collected/ })
    expect(within(collected).getAllByText('₹3,000.00')).toHaveLength(2)
    expect(within(collected).getByText('₹41,000.00')).toBeInTheDocument()
    expect(within(screen.getByRole('row', { name: /^Spent/ })).getByText('₹1,900.00')).toBeInTheDocument()
    expect(screen.getByText('₹1,800.00')).toBeInTheDocument()
    expect(screen.getByText('4 unpaid invoices')).toBeInTheDocument()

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

    // Staff today.
    expect(await screen.findByText('2/3')).toBeInTheDocument()
    const notMarked = screen.getByText('Not marked', { selector: 'li span' }).closest('li')!
    expect(notMarked).toHaveTextContent('1')

    expect(screen.getByText('Finish setting up')).toBeInTheDocument()
    expect(screen.queryByText('Create classes')).not.toBeInTheDocument()
  })

  it('gives an accountant the fees class by class without asking for registers', async () => {
    auth.permissions = ['student:read', 'staff:read', 'report:financial', 'invoice:read', 'notice:read']

    renderDashboard()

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

  it('says so when nothing was recorded in twelve months, rather than drawing empty bars', async () => {
    auth.permissions = ['report:financial']
    vi.mocked(dashboardApi).fetchMoneyFigures.mockResolvedValue({
      ...money,
      months: months.map((m) => ({ ...m, income: '0.00', expenses: '0.00', billed: '0.00', paid: '0.00', unpaid: '0.00' })),
    })

    renderDashboard()

    expect(await screen.findAllByText('Nothing recorded in these twelve months yet.')).toHaveLength(2)
  })
})

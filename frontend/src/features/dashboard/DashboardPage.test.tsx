import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as attendanceApi from '@/api/endpoints/attendance'
import * as financeApi from '@/api/endpoints/finance'
import * as noticesApi from '@/api/endpoints/notices'
import * as schoolApi from '@/api/endpoints/schoolAdmin'
import * as staffApi from '@/api/endpoints/staff'
import * as studentsApi from '@/api/endpoints/students'
import type { Dashboard } from '@/api/types'
import { DashboardPage } from './DashboardPage'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { firstName: 'Nadia', schoolName: 'Green Valley', roles: [], permissions: auth.permissions },
    can: (permission: string) => auth.permissions.includes(permission),
  }),
}))

vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchDashboard: vi.fn() }))
vi.mock('@/api/endpoints/students', () => ({ fetchStudents: vi.fn() }))
vi.mock('@/api/endpoints/staff', () => ({ fetchStaff: vi.fn() }))
vi.mock('@/api/endpoints/attendance', () => ({ fetchSectionStatus: vi.fn() }))
vi.mock('@/api/endpoints/finance', () => ({ fetchCollectionSummary: vi.fn(), fetchPayments: vi.fn() }))
vi.mock('@/api/endpoints/notices', () => ({ fetchNoticeBoard: vi.fn() }))

const page = (content: unknown[], totalElements: number) => ({
  content, totalElements, page: 0, size: 1, totalPages: 1, first: true, last: true,
})

const adminDashboard: Dashboard = {
  school: { name: 'Green Valley', code: 'GV', status: 'ACTIVE', currency: 'PKR', timezone: 'Asia/Karachi', profileComplete: true },
  subscription: { planCode: 'FREE', planName: 'Free Forever', maxCampuses: 1 },
  usage: { campuses: 1, maxCampuses: 1, activeUsers: 4, academicSessions: 1 },
  setupTasks: [
    { key: 'profile', label: 'Complete your school profile', description: 'Contact details', done: false, available: true, actionPath: '/settings/school' },
    { key: 'classes', label: 'Create classes', description: 'Soon', done: false, available: false, actionPath: '/academics/classes' },
  ],
} as unknown as Dashboard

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
  vi.mocked(attendanceApi).fetchSectionStatus.mockResolvedValue([
    { sectionId: 's1', sectionName: 'Grade 5 - A', classTeacherName: null, enrolledStudents: 5, marked: true, markedCount: 5 },
    { sectionId: 's2', sectionName: 'Grade 5 - B', classTeacherName: 'Imran', enrolledStudents: 4, marked: false, markedCount: 0 },
  ])
  vi.mocked(noticesApi).fetchNoticeBoard.mockResolvedValue([])
  vi.mocked(studentsApi).fetchStudents.mockResolvedValue(page([], 12) as never)
  vi.mocked(staffApi).fetchStaff.mockResolvedValue(page([], 3) as never)
  vi.mocked(schoolApi).fetchDashboard.mockResolvedValue(adminDashboard)
  vi.mocked(financeApi).fetchCollectionSummary.mockResolvedValue({
    from: '2026-09-01', to: '2026-09-25', billed: '45000.00', collected: '25000.00', outstanding: '65000.00',
    expenses: '0.00', netPosition: '25000.00', collectedByMethod: { CASH: '25000.00' }, expensesByCategory: [],
  })
  vi.mocked(financeApi).fetchPayments.mockResolvedValue(page([], 0) as never)
})

describe('Dashboard', () => {
  it("gives a teacher a working home page, asking only for what a teacher may see", async () => {
    auth.permissions = ['student:read', 'attendance:read', 'attendance:mark', 'notice:read']

    renderDashboard()

    expect(await screen.findByRole('heading', { name: /Nadia/ })).toBeInTheDocument()
    expect(await screen.findByText('1 / 2')).toBeInTheDocument()
    expect(screen.getByText('Grade 5 - B')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Mark attendance/ })).toHaveAttribute('href', '/attendance/mark')

    expect(schoolApi.fetchDashboard).not.toHaveBeenCalled()
    expect(financeApi.fetchCollectionSummary).not.toHaveBeenCalled()
    expect(financeApi.fetchPayments).not.toHaveBeenCalled()
    expect(staffApi.fetchStaff).not.toHaveBeenCalled()
    expect(screen.queryByText(/Collected in/)).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Collect fees/ })).not.toBeInTheDocument()
  })

  it('gives an administrator the school figures, money and setup', async () => {
    auth.permissions = [
      'dashboard:admin', 'student:read', 'staff:read', 'attendance:read', 'report:financial', 'invoice:read',
      'notice:read', 'fee:collect',
    ]

    renderDashboard()

    expect(await screen.findAllByText('₹25,000.00')).not.toHaveLength(0)
    expect(await screen.findByText('12')).toBeInTheDocument()
    expect(screen.getByText('Finish setting up')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Complete your school profile/ })).toHaveAttribute('href', '/settings/school')
    // A step the server marks unavailable is not offered as a to-do.
    expect(screen.queryByText('Create classes')).not.toBeInTheDocument()
  })

  it('shows a panel error without taking down the rest of the page', async () => {
    auth.permissions = ['attendance:read', 'notice:read']
    vi.mocked(noticesApi).fetchNoticeBoard.mockRejectedValue(new Error('offline'))

    renderDashboard()

    expect(await screen.findByText('Grade 5 - A')).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Try again' })).toBeInTheDocument()
  })
})

import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as portalApi from '@/api/endpoints/portal'
import type { AuthenticatedUser, PortalProfile, StudentResultResponse } from '@/api/types'
import { apiError, renderPortal, studentUser } from './testing'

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
const ME = { kind: 'me' }

const me: PortalProfile = {
  id: 'student-ayesha',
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
  relationship: null,
}

beforeEach(() => {
  vi.clearAllMocks()
  auth.current = studentUser()
  api.fetchProfile.mockResolvedValue(me)
})

describe('Student dashboard', () => {
  it("shows the student's own card, with no fees", async () => {
    api.fetchPortalDashboard.mockResolvedValue({
      viewer: 'STUDENT',
      notices: 1,
      children: [
        {
          id: 'student-ayesha', fullName: 'Ayesha Khan', className: 'Grade 5', sectionName: 'A',
          attendancePercentage: '88.00', belowMinimum: false, publishedResults: 2, balanceDue: null,
        },
      ],
    })

    renderPortal('/portal')

    expect(await screen.findByRole('heading', { name: 'Ayesha Khan' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Open my records/ })).toHaveAttribute('href', '/portal/me')
    expect(screen.queryByText('Balance due')).not.toBeInTheDocument()
  })

  it('puts the student\'s own pages in the one row, and never "Children"', async () => {
    renderPortal('/portal')

    const [nav] = await screen.findAllByRole('navigation', { name: 'Portal' })
    if (!nav) throw new Error('portal navigation rendered')
    // One row since 2026-11-06: "My records" is no longer a level of its own; its pages are here.
    expect(await within(nav).findByRole('link', { name: /Profile/ })).toHaveAttribute('href', '/portal/me')
    expect(within(nav).getByRole('link', { name: /Homework/ })).toHaveAttribute('href', '/portal/me/homework')
    expect(within(nav).queryByRole('link', { name: /Children/ })).not.toBeInTheDocument()
    // Parents ask for leave; a student does not ask for their own.
    expect(within(nav).queryByRole('link', { name: /Leave/ })).not.toBeInTheDocument()
    // The bus is for parents only (owner, 2026-12-24): students don't carry phones to school.
    expect(within(nav).queryByRole('link', { name: /Bus/ })).not.toBeInTheDocument()
  })
})

describe('My records', () => {
  it('asks for "me", never for a student id', async () => {
    renderPortal('/portal/me')

    expect(await screen.findByRole('heading', { name: 'Ayesha Khan' })).toBeInTheDocument()
    expect(api.fetchProfile).toHaveBeenCalledWith(ME)
    expect(api.fetchProfile.mock.calls.every(([scope]) => scope.kind === 'me')).toBe(true)
    expect(screen.queryByText('Your relationship')).not.toBeInTheDocument()
  })

  it('has no fee tabs', async () => {
    renderPortal('/portal/me')

    await screen.findByRole('heading', { name: 'Ayesha Khan' })
    const tabs = within(screen.getAllByRole('navigation', { name: 'Portal' })[0]!)
    expect(await tabs.findByRole('link', { name: 'Attendance' })).toHaveAttribute('href', '/portal/me/attendance')
    expect(tabs.queryByRole('link', { name: 'Fees' })).not.toBeInTheDocument()
    expect(tabs.queryByRole('link', { name: 'Payments' })).not.toBeInTheDocument()
  })

  it('shows attendance for "this session" by default', async () => {
    api.fetchAttendance.mockResolvedValue({
      studentId: 'student-ayesha', studentName: 'Ayesha Khan', admissionNumber: 'ADM-001',
      from: '2026-04-01', to: '2026-09-24', presentDays: 44, absentDays: 6, lateDays: 0, halfDays: 0,
      excusedDays: 0, countedDays: 50, percentage: '88.00', minimumPercentage: '90.00', belowMinimum: true,
    })

    renderPortal('/portal/me/attendance')

    expect(await screen.findByText('88.00%')).toBeInTheDocument()
    expect(screen.getByText('Below the 90.00% minimum')).toBeInTheDocument()
    expect(api.fetchAttendance).toHaveBeenCalledWith(ME, '', '')
  })

  it('lists and opens my results', async () => {
    api.fetchResults.mockResolvedValue([
      { id: 'exam-mid', name: 'Midterm', examType: 'MIDTERM', startDate: '2026-09-01', endDate: '2026-09-10', publishedAt: null },
    ])
    api.fetchResult.mockResolvedValue({
      studentId: 'student-ayesha', studentName: 'Ayesha Khan', admissionNumber: 'ADM-001', className: 'Grade 5',
      sectionName: 'A', examName: 'Midterm', subjects: [], totalMarks: '72', totalMaxMarks: '100', percentage: '72.00',
      grade: 'B', passed: true, outcome: 'PASS', subjectsPassed: 1, subjectsFailed: 0, subjectsAbsent: 0, sectionRank: null,
      classRank: null, sectionSize: 30, published: true,
    } satisfies StudentResultResponse)

    renderPortal('/portal/me/results')
    await userEvent.click(await screen.findByRole('link', { name: /Midterm/ }))

    expect(await screen.findByText('Passed')).toBeInTheDocument()
    expect(api.fetchResult).toHaveBeenCalledWith(ME, 'exam-mid')
  })

  it('treats an unpublished result as not available', async () => {
    api.fetchResult.mockRejectedValue(apiError(404, 'RESOURCE_NOT_FOUND'))
    renderPortal('/portal/me/results/exam-final')
    expect(await screen.findByText(/could not find this result/)).toBeInTheDocument()
  })

  it('explains a missing student record without a retry loop', async () => {
    api.fetchProfile.mockRejectedValue(apiError(404, 'RESOURCE_NOT_FOUND', 'Student profile not found'))
    renderPortal('/portal/me')
    expect(await screen.findByText(/could not find your student record/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
  })

  it('shows my notices', async () => {
    api.fetchPortalNotices.mockResolvedValue([{ id: 'n1', title: 'Exam week', content: 'Revise', pinned: false }])
    renderPortal('/portal/notices')
    expect(await screen.findByRole('heading', { name: 'Exam week' })).toBeInTheDocument()
  })
})

describe('Parent-only pages', () => {
  it.each([
    '/portal/children',
    '/portal/children/student-ayesha',
    '/portal/children/some-other-child/attendance',
    '/portal/children/student-ayesha/invoices',
    '/portal/children/student-ayesha/payments',
  ])('send a student from %s back to the portal home without asking the server', async (path) => {
    api.fetchPortalDashboard.mockResolvedValue({ viewer: 'STUDENT', notices: 0, children: [] })

    const router = renderPortal(path)

    await waitFor(() => expect(router.state.location.pathname).toBe('/portal'))
    expect(api.fetchChildren).not.toHaveBeenCalled()
    expect(api.fetchChildInvoices).not.toHaveBeenCalled()
    expect(api.fetchChildPayments).not.toHaveBeenCalled()
    expect(api.fetchProfile).not.toHaveBeenCalled()
  })
})

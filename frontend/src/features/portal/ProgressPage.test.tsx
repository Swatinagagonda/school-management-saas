import { screen, within } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as portalApi from '@/api/endpoints/portal'
import type { AuthenticatedUser, PortalDashboard, PortalProfile } from '@/api/types'
import { parentUser, renderPortal } from './testing'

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
  fetchProfile: vi.fn(),
  fetchProgress: vi.fn(),
}))

vi.mock('@/api/endpoints/notifications', () => ({ fetchUnreadCount: vi.fn().mockResolvedValue({ unread: 0 }) }))

const api = vi.mocked(portalApi)
const CHILD = 'child-ayesha'

const dashboard: PortalDashboard = {
  viewer: 'PARENT',
  notices: 0,
  children: [{ id: CHILD, fullName: 'Ayesha Khan', className: 'Grade 5', sectionName: 'A', attendancePercentage: '70.00',
    belowMinimum: true, publishedResults: 1, balanceDue: '0.00' }],
}
const profile: PortalProfile = {
  id: CHILD, admissionNumber: 'ADM-001', firstName: 'Ayesha', lastName: 'Khan', fullName: 'Ayesha Khan',
  dateOfBirth: '2015-01-01', gender: 'FEMALE', status: 'ACTIVE',
}

beforeEach(() => {
  vi.clearAllMocks()
  auth.current = parentUser()
  api.fetchPortalDashboard.mockResolvedValue(dashboard)
  api.fetchProfile.mockResolvedValue(profile)
  api.fetchProgress.mockResolvedValue({
    attendance: '70.00', minimum: '75.00', belowMinimum: true,
    exams: [{ examId: 'hy', examName: 'Half-Yearly', startDate: '2026-09-01', percentage: '90.00', subjects: [
      { subjectName: 'Mathematics', marks: '90.00', maxMarks: '100.00', absent: false, passed: true },
      { subjectName: 'Science', absent: true, maxMarks: '100.00', passed: null },
    ] }],
  })
})

/* Owner, 2026-12-16, step P5: only their own child's progress; no rank, no class average. */
describe('Portal progress', () => {
  it('shows the child’s attendance and marks subject by subject, and nothing about other students', async () => {
    renderPortal(`/portal/children/${CHILD}/progress`)
    expect(await screen.findByText('70.00%')).toBeInTheDocument()
    expect(screen.getByText(/Below the school's minimum of 75%/)).toBeInTheDocument()
    const subjects = screen.getByRole('list', { name: 'Half-Yearly by subject' })
    expect(within(subjects).getByText('90.00 / 100.00')).toBeInTheDocument()
    expect(within(subjects).getByText('Absent')).toBeInTheDocument()
    expect(api.fetchProgress).toHaveBeenCalledWith({ kind: 'child', childId: CHILD })
    expect(screen.queryByText(/rank|class average/i)).toBeNull()
  })
})

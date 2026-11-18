import { cleanup, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as portalApi from '@/api/endpoints/portal'
import type { AuthenticatedUser, Homework, PortalDashboard } from '@/api/types'
import { localToday } from '@/lib/dates'
import { parentUser, renderPortal, studentUser } from './testing'

/* The portal home rebuilt around daily use (owner, 2026-11-06). Written, not run, as asked. */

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
  fetchHomework: vi.fn(),
  fetchTimetable: vi.fn(),
  fetchResults: vi.fn(),
  fetchResult: vi.fn(),
}))

vi.mock('@/api/endpoints/notifications', () => ({ fetchUnreadCount: vi.fn().mockResolvedValue({ unread: 0 }) }))

const api = vi.mocked(portalApi)

function day(offset: number): string {
  const d = new Date(`${localToday()}T00:00:00`)
  d.setDate(d.getDate() + offset)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

function homework(overrides: Partial<Homework>): Homework {
  return {
    id: 'h', classId: 'c', className: 'Grade 5', subjectId: 's', subjectName: 'Mathematics',
    sections: [{ id: 'a', name: 'Grade 5 - A' }], body: 'Page 12\nquestions 1 to 5', dueOn: day(1), postedBy: 'Sana',
    mine: false, files: [], postedAt: '2026-11-06T08:00:00Z', sentNowAt: null, ...overrides,
  }
}

const card = (id: string, fullName: string, placed = true) => ({
  id, fullName, className: placed ? 'Grade 5' : null, sectionName: placed ? 'A' : null,
  attendancePercentage: '92.50', belowMinimum: false, publishedResults: 0, balanceDue: '3000.00',
})

const twoChildren: PortalDashboard = { viewer: 'PARENT', notices: 3, children: [card('c-asha', 'Asha Khan'), card('c-bilal', 'Bilal Khan')] }

beforeEach(() => {
  vi.resetAllMocks()
  localStorage.clear()
  auth.current = parentUser()
  api.fetchPortalDashboard.mockResolvedValue(twoChildren)
  api.fetchPortalNotices.mockResolvedValue([
    { id: 'n1', title: 'Sports day on Saturday', content: 'Come in house colours.', pinned: true },
    { id: 'n2', title: 'Library week', content: 'Return books by Friday.', pinned: false },
  ])
  api.fetchHomework.mockResolvedValue([
    homework({ id: 'old', subjectName: 'Hindi', dueOn: day(-2) }),
    homework({ id: 'h1', subjectName: 'English', dueOn: day(3) }),
    homework({ id: 'h2', subjectName: 'Mathematics', dueOn: day(1) }),
  ])
  api.fetchTimetable.mockResolvedValue({
    scope: 'SECTION', scopeId: 'a', scopeName: 'Grade 5 - A', sessionName: '2026-2027', workingDays: [1, 2, 3, 4, 5, 6, 7],
    slots: [], unstaffed: 0,
    entries: [{ id: 'e1', sectionId: 'a', sectionName: 'A', dayOfWeek: ((new Date().getDay() + 6) % 7) + 1, periodSlotId: 'p1',
      periodName: 'Period 1', startTime: '00:00', endTime: '23:59', subjectId: 's', subjectName: 'Science' }],
  } as never)
  api.fetchResults.mockResolvedValue([])
})

describe('Portal home', () => {
  it('shows homework first, soonest due, leaving out what is past; then today, notices and the figures', async () => {
    renderPortal('/portal')
    const homeworkBlock = (await screen.findByRole('heading', { name: 'Homework' })).closest('div')!.parentElement!
    // The heading shows before the list loads: wait for the list (2026-11-13).
    const subjects = (await within(homeworkBlock).findAllByText(/Mathematics|English|Hindi/)).map((el) => el.textContent)
    expect(subjects).toEqual(['Mathematics', 'English'])
    expect(within(homeworkBlock).getByText('Due tomorrow')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /All homework/ })).toHaveAttribute('href', '/portal/children/c-asha/homework')

    expect(await screen.findByText('Science')).toBeInTheDocument()
    expect(screen.getByText('Now')).toBeInTheDocument()
    expect(screen.getByText('Sports day on Saturday')).toBeInTheDocument()
    expect(screen.queryByText('Library week')).not.toBeInTheDocument()
    expect(screen.getByText('92.50%')).toBeInTheDocument()
    expect(screen.getByText('₹3,000.00')).toBeInTheDocument()
  })

  it('a parent sees one child at a time; the chips switch, and the last child chosen comes back', async () => {
    const user = userEvent.setup()
    renderPortal('/portal')
    const chips = await screen.findByRole('tablist', { name: 'Choose a child' })
    expect(screen.getAllByRole('heading', { level: 2, name: /Khan/ })).toHaveLength(1)

    await user.click(within(chips).getByRole('tab', { name: /Bilal/ }))
    expect(await screen.findByRole('heading', { name: 'Bilal Khan' })).toBeInTheDocument()
    expect(api.fetchHomework).toHaveBeenLastCalledWith({ kind: 'child', childId: 'c-bilal' })
    cleanup()

    renderPortal('/portal')
    expect(await screen.findByRole('heading', { name: 'Bilal Khan' })).toBeInTheDocument()
  })

  it('a student not placed in a class sees one clear line instead of empty boxes', async () => {
    auth.current = studentUser()
    api.fetchPortalDashboard.mockResolvedValue({ viewer: 'STUDENT', notices: 0, children: [card('me', 'Aarav Sharma', false)] })
    renderPortal('/portal')

    // More than one status region can be on the page (loading, the demo bar): look for the sentence itself.
    expect(await screen.findByText(/You are not placed in a class for this school year yet/)).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Homework' })).not.toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: "Today's timetable" })).not.toBeInTheDocument()
    expect(screen.queryByText('No records yet')).not.toBeInTheDocument()
  })

  it('names personal alerts "My alerts" in the menu, beside Notices', async () => {
    renderPortal('/portal')
    const nav = (await screen.findAllByRole('navigation', { name: 'Portal' }))[0]!
    expect(within(nav).getByRole('link', { name: /My alerts/ })).toHaveAttribute('href', '/portal/notifications')
    expect(within(nav).getByRole('link', { name: /Notices/ })).toBeInTheDocument()
    expect(within(nav).queryByRole('link', { name: /^Inbox$/ })).not.toBeInTheDocument()
  })
})

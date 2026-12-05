import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as aiApi from '@/api/endpoints/ai'
import * as portalApi from '@/api/endpoints/portal'
import type { AiStatus, AuthenticatedUser } from '@/api/types'
import { parentUser, renderPortal, studentUser } from '@/features/portal/testing'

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
}))
vi.mock('@/api/endpoints/notifications', () => ({ fetchUnreadCount: vi.fn().mockResolvedValue({ unread: 0 }) }))
vi.mock('@/api/endpoints/ai', () => ({ fetchAiStatus: vi.fn(), askStudyHelper: vi.fn() }))
// The portal's pages load on first use, slowly on a busy machine (the full suite with one worker): a roomier limit
// than the default 5 seconds for each test, and for the first thing each test waits to see.
vi.setConfig({ testTimeout: 30_000 })
const FIRST_LOAD = { timeout: 10_000 }

const ai = vi.mocked(aiApi)
const ON: AiStatus = { inPlan: true, staffOn: false, studentHelperOn: true, simulated: false, remaining: 50 }

beforeEach(() => {
  vi.clearAllMocks()
  auth.current = studentUser()
  vi.mocked(portalApi.fetchPortalDashboard).mockResolvedValue({ viewer: 'STUDENT', notices: 0, children: [] })
})

describe('The student study helper', () => {
  it('is not in the menu, and its page says so, while the school has it off', async () => {
    ai.fetchAiStatus.mockResolvedValue({ ...ON, studentHelperOn: false })
    renderPortal('/portal/study-helper')

    expect(await screen.findByText('The study helper is switched off', {}, FIRST_LOAD)).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Study helper' })).not.toBeInTheDocument()
  })

  it('is never offered to a parent', async () => {
    auth.current = parentUser()
    ai.fetchAiStatus.mockResolvedValue(ON)
    vi.mocked(portalApi.fetchPortalDashboard).mockResolvedValue({ viewer: 'PARENT', notices: 0, children: [] })
    renderPortal('/portal')

    expect(await screen.findAllByRole('link', { name: 'Notices' }, FIRST_LOAD)).not.toHaveLength(0)
    expect(screen.queryByRole('link', { name: 'Study helper' })).not.toBeInTheDocument()
  })

  it('sends only the typed question, shows the answer and the check line, and keeps no history', async () => {
    ai.fetchAiStatus.mockResolvedValue(ON)
    ai.askStudyHelper.mockResolvedValueOnce({ text: 'Plants make food from sunlight.' })
      .mockResolvedValueOnce({ text: 'Day 1: Read chapter 3.' })
    const user = userEvent.setup()
    renderPortal('/portal/study-helper')

    expect((await screen.findAllByRole('link', { name: 'Study helper' }, FIRST_LOAD)).length).toBeGreaterThan(0)
    expect(await screen.findByText('AI can make mistakes. Check with your teacher.', {}, FIRST_LOAD)).toBeInTheDocument()
    await user.type(screen.getByLabelText('Your question'), 'What is photosynthesis?')
    await user.click(screen.getByRole('button', { name: 'Ask' }))

    await vi.waitFor(() => expect(ai.askStudyHelper).toHaveBeenCalledWith('EXPLAIN', 'What is photosynthesis?'), FIRST_LOAD)
    expect(await screen.findByText('Plants make food from sunlight.', {}, FIRST_LOAD)).toBeInTheDocument()

    await user.click(screen.getByRole('radio', { name: 'Revision plan' }))
    await user.clear(screen.getByLabelText('Your question'))
    await user.type(screen.getByLabelText('Your question'), 'Science test on Friday')
    await user.click(screen.getByRole('button', { name: 'Ask' }))

    await vi.waitFor(() => expect(ai.askStudyHelper).toHaveBeenLastCalledWith('REVISION_PLAN', 'Science test on Friday'), FIRST_LOAD)
    expect(await screen.findByText('Day 1: Read chapter 3.', {}, FIRST_LOAD)).toBeInTheDocument()
    // One answer at a time: the earlier one is gone, and nothing is kept.
    expect(screen.queryByText('Plants make food from sunlight.')).not.toBeInTheDocument()
  })
})

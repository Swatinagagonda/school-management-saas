import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as leaveApi from '@/api/endpoints/leave'
import * as portalApi from '@/api/endpoints/portal'
import type { LeaveDetail, PortalChild } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { PortalLeavePage } from './PortalLeavePage'

vi.mock('@/api/endpoints/leave', () => ({
  fetchChildLeave: vi.fn(),
  previewChildLeave: vi.fn(),
  askChildLeave: vi.fn(),
  cancelChildLeave: vi.fn(),
}))
vi.mock('@/api/endpoints/portal', () => ({ fetchChildren: vi.fn() }))

const leave = vi.mocked(leaveApi)
const portal = vi.mocked(portalApi)

const AARAV: PortalChild = { id: 'c-1', fullName: 'Aarav Sharma', className: 'Class 8', sectionName: 'A', status: 'ACTIVE', relationship: 'MOTHER' }
const DIYA: PortalChild = { id: 'c-2', fullName: 'Diya Sharma', className: 'Class 3', sectionName: 'B', status: 'ACTIVE', relationship: 'MOTHER' }
const LEFT: PortalChild = { id: 'c-3', fullName: 'Kabir Sharma', className: null, sectionName: null, status: 'GRADUATED', relationship: 'MOTHER' }

function request(id: string, name: string, fromDate: string): LeaveDetail {
  return {
    summary: {
      id, kind: 'STUDENT', status: 'REQUESTED', studentId: 'x', name, designation: null, leaveType: 'SICK',
      fromDate, toDate: fromDate, halfDay: false, days: '1', requestedAt: '2026-10-27T10:00:00Z', yours: true, rerouted: false,
    },
    reason: 'Fever',
  }
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter>
            <PortalLeavePage />
          </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  leave.previewChildLeave.mockResolvedValue({ days: '1', skipped: [], problem: null })
})

describe('Leave, from the portal menu', () => {
  it('one child: the form for them straight away, no choice to make', async () => {
    portal.fetchChildren.mockResolvedValue([AARAV, LEFT])
    leave.fetchChildLeave.mockResolvedValue([])
    renderPage()

    // Generous: the first load is two requests deep, and a busy machine is slow.
    expect(await screen.findByRole('heading', { name: 'Ask for leave' }, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.queryByRole('group', { name: 'For' })).not.toBeInTheDocument()
    // Only a child at school is asked for; the one who graduated is not.
    await waitFor(() => expect(leave.fetchChildLeave).toHaveBeenCalledWith('c-1'))
    expect(leave.fetchChildLeave).not.toHaveBeenCalledWith('c-3')
    expect(await screen.findByText('No leave asked for yet')).toBeInTheDocument()
  })

  it('two children: choose who it is for; every child\'s requests in one list, with their names', async () => {
    const user = userEvent.setup()
    portal.fetchChildren.mockResolvedValue([AARAV, DIYA])
    leave.fetchChildLeave.mockImplementation(async (id) =>
      id === 'c-1' ? [request('l-1', 'Aarav Sharma', '2026-11-03')] : [request('l-2', 'Diya Sharma', '2026-11-09')])
    leave.askChildLeave.mockResolvedValue(request('l-3', 'Diya Sharma', '2026-11-10'))
    renderPage()

    const choice = await screen.findByRole('group', { name: 'For' }, { timeout: 5000 })
    expect(within(choice).getByRole('button', { name: 'Aarav Sharma' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('heading', { name: 'Ask for leave for Aarav Sharma' })).toBeInTheDocument()

    const items = await screen.findAllByText(/· 1 day · Sick/)
    // Newest first, each with the child's name.
    expect(items.map((el) => el.closest('p')?.textContent)).toEqual([
      'Diya Sharma · 9 Nov · 1 day · Sick',
      'Aarav Sharma · 3 Nov · 1 day · Sick',
    ])

    await user.click(within(choice).getByRole('button', { name: 'Diya Sharma' }))
    expect(screen.getByRole('heading', { name: 'Ask for leave for Diya Sharma' })).toBeInTheDocument()
    await user.type(screen.getByLabelText(/^Reason/), 'Fever')
    await waitFor(() => expect(screen.getByRole('button', { name: 'Ask for leave' })).toBeEnabled())
    await user.click(screen.getByRole('button', { name: 'Ask for leave' }))
    await waitFor(() => expect(leave.askChildLeave).toHaveBeenCalled())
    expect(leave.askChildLeave.mock.calls[0]![0]).toBe('c-2')
  }, 20_000)

  it('no child at school: says so', async () => {
    portal.fetchChildren.mockResolvedValue([LEFT])
    renderPage()
    expect(await screen.findByText('No child at school to ask for', {}, { timeout: 5000 })).toBeInTheDocument()
  })
})

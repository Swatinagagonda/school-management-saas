import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as schoolApi from '@/api/endpoints/schoolAdmin'
import type { AcademicSession } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { SessionsPage } from './SessionsPage'

vi.mock('@/api/endpoints/schoolAdmin', () => ({
  fetchSessions: vi.fn(),
  createSession: vi.fn(),
  updateSession: vi.fn(),
  setCurrentSession: vi.fn(),
}))

const api = vi.mocked(schoolApi)

const CURRENT: AcademicSession = { id: 's-1', name: '2026-2027', startDate: '2026-04-01', endDate: '2027-03-31', current: true }
const NEXT: AcademicSession = { id: 's-2', name: '2027-2028', startDate: '2027-04-01', endDate: '2028-03-31', current: false }

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter>
            <SessionsPage />
          </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  api.fetchSessions.mockResolvedValue([CURRENT, NEXT])
})

describe('Academic sessions', () => {
  it('each session has Edit, which opens the form filled in, and saves the new dates', async () => {
    const user = userEvent.setup()
    api.updateSession.mockResolvedValue({ ...CURRENT, endDate: '2027-04-15' })
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Edit 2026-2027' }))
    expect(screen.getByRole('heading', { name: 'Edit 2026-2027' })).toBeInTheDocument()
    expect(screen.getByLabelText(/^Name/)).toHaveValue('2026-2027')
    expect(screen.getByLabelText(/^Start date/)).toHaveValue('2026-04-01')
    const end = screen.getByLabelText(/^End date/)
    expect(end).toHaveValue('2027-03-31')

    await user.clear(end)
    await user.type(end, '2027-04-15')
    await user.click(screen.getByRole('button', { name: 'Save changes' }))

    await waitFor(() => expect(api.updateSession).toHaveBeenCalledWith('s-1',
      { name: '2026-2027', startDate: '2026-04-01', endDate: '2027-04-15' }))
    expect(api.createSession).not.toHaveBeenCalled()
    // The button says Saved for a moment, then the form closes.
    expect(await screen.findByRole('button', { name: 'Saved' })).toBeDisabled()
    await waitFor(() => expect(screen.queryByRole('heading', { name: 'Edit 2026-2027' })).not.toBeInTheDocument())
  }, 20_000)

  it('shows the server\'s reason when the dates would cut off marked registers, and keeps the form open', async () => {
    const user = userEvent.setup()
    api.updateSession.mockRejectedValue(new ApiError(422, 'BUSINESS_RULE_VIOLATION',
      'Attendance is already marked on 6 Apr 2026, before the new start date. Keep the start on or before 6 Apr 2026.'))
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Edit 2026-2027' }))
    const start = screen.getByLabelText(/^Start date/)
    await user.clear(start)
    await user.type(start, '2026-04-10')
    await user.click(screen.getByRole('button', { name: 'Save changes' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Attendance is already marked on 6 Apr 2026')
    expect(screen.queryByRole('button', { name: 'Saved' })).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Edit 2026-2027' })).toBeInTheDocument()
  }, 20_000)

  it('Add session still adds a new one', async () => {
    const user = userEvent.setup()
    api.createSession.mockResolvedValue(NEXT)
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Add session' }))
    const form = screen.getByRole('heading', { name: 'New academic session' }).closest('div[id="session-form"]') as HTMLElement
    await user.type(within(form).getByLabelText(/^Name/), '2028-2029')
    await user.type(within(form).getByLabelText(/^Start date/), '2028-04-01')
    await user.type(within(form).getByLabelText(/^End date/), '2029-03-31')
    await user.click(within(form).getByRole('button', { name: 'Add session' }))

    await waitFor(() => expect(api.createSession).toHaveBeenCalled())
    expect(api.createSession.mock.calls[0]![0]).toEqual({ name: '2028-2029', startDate: '2028-04-01', endDate: '2029-03-31' })
    expect(api.updateSession).not.toHaveBeenCalled()
  }, 20_000)
  it('opening Edit on another session while the button says Saved keeps that form open', async () => {
    const user = userEvent.setup()
    api.updateSession.mockResolvedValue(CURRENT)
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Edit 2026-2027' }))
    await user.click(screen.getByRole('button', { name: 'Save changes' }))
    await screen.findByRole('button', { name: 'Saved' })
    await user.click(screen.getByRole('button', { name: 'Edit 2027-2028' }))

    expect(screen.getByRole('heading', { name: 'Edit 2027-2028' })).toBeInTheDocument()
    await new Promise((r) => setTimeout(r, 1000))
    expect(screen.getByRole('heading', { name: 'Edit 2027-2028' })).toBeInTheDocument()
    expect(screen.getByLabelText(/^Name/)).toHaveValue('2027-2028')
  }, 20_000)
})

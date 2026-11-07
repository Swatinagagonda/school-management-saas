import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as aiApi from '@/api/endpoints/ai'
import type { AiStatus } from '@/api/types'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { AiSettingsPage } from './AiSettingsPage'

vi.mock('@/api/endpoints/ai', () => ({
  fetchAiStatus: vi.fn(),
  fetchAiSettings: vi.fn(),
  updateAiSettings: vi.fn(),
  fetchAiUsage: vi.fn(),
}))

const api = vi.mocked(aiApi)

const OFF: AiStatus = {
  enabled: false, inPlan: true, usedThisMonth: 4, monthlyLimit: 300, provider: 'gemini', providerLabel: 'Google Gemini', external: true,
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <MemoryRouter>
          <AiSettingsPage />
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  api.fetchAiSettings.mockResolvedValue(OFF)
  api.fetchAiUsage.mockResolvedValue({
    content: [{
      id: 1, usedOn: '2026-11-07', userName: 'Meena Rao', feature: 'NOTICE', provider: 'gemini',
      model: 'gemini-2.5-flash', charsSent: 120, charsReceived: 340, outcome: 'OK',
    }],
    page: 0, size: 20, totalElements: 1, totalPages: 1, first: true, last: true,
  } as never)
})

describe('Settings, AI assistant', () => {
  it('shows the use this month, the service, and that names never leave', async () => {
    renderPage()
    expect(await screen.findByText(/Uses this month/)).toHaveTextContent('Uses this month: 4 of 300')
    expect(screen.getByText(/Service: Google Gemini/)).toHaveTextContent(/Names, phone numbers, emails and addresses never leave/)
    expect(screen.getByRole('checkbox', { name: /Use the AI assistant in this school/ })).not.toBeChecked()
  })

  it('switches it on with a new limit', async () => {
    const user = userEvent.setup()
    api.updateAiSettings.mockResolvedValue({ ...OFF, enabled: true, monthlyLimit: 500 })
    renderPage()

    await user.click(await screen.findByRole('checkbox', { name: /Use the AI assistant in this school/ }))
    const limit = screen.getByLabelText('Requests a month')
    await user.clear(limit)
    await user.type(limit, '500')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(api.updateAiSettings).toHaveBeenCalledWith({ enabled: true, monthlyLimit: 500 }))
  })

  it('does not save a limit that is not a whole number', async () => {
    const user = userEvent.setup()
    renderPage()
    const limit = await screen.findByLabelText('Requests a month')
    await user.clear(limit)
    await user.type(limit, 'ten')
    expect(screen.getByText('A whole number from 0 to 100000.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()
  })

  it('lists the log without any of the text', async () => {
    renderPage()
    expect(await screen.findAllByText('Notice writer')).not.toHaveLength(0)
    expect(screen.getAllByText('Answered')).not.toHaveLength(0)
  })
})

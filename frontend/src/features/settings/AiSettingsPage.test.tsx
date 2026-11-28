import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/ai'
import type { AiSettings } from '@/api/types'
import { AiSettingsPage } from './AiSettingsPage'

vi.mock('@/api/endpoints/ai', () => ({
  fetchAiStatus: vi.fn(),
  fetchAiSettings: vi.fn(),
  updateAiSettings: vi.fn(),
}))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ success: vi.fn(), error: vi.fn() }) }))

const OFF: AiSettings = {
  inPlan: true, enabled: false, mode: 'SIMULATED', keySaved: false, keyLast4: null, keyStorageReady: true,
  model: 'simulated', studentHelperOn: false, monthlyLimit: 300, usedThisMonth: 4,
  usage: [
    { portal: 'TEACHER', ok: 3, failed: 0, blocked: 1, refused: 0 },
    { portal: 'PRINCIPAL', ok: 1, failed: 0, blocked: 0, refused: 0 },
    { portal: 'STUDENT', ok: 0, failed: 0, blocked: 0, refused: 0 },
  ],
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(<QueryClientProvider client={client}><MemoryRouter><AiSettingsPage /></MemoryRouter></QueryClientProvider>)
}

beforeEach(() => vi.resetAllMocks())

describe('Settings › AI', () => {
  it('starts off, on sample answers, with the student helper off and counts per portal', async () => {
    vi.mocked(api.fetchAiSettings).mockResolvedValue(OFF)
    renderPage()

    expect(await screen.findByRole('checkbox', { name: /Teachers and principal/ })).not.toBeChecked()
    expect(screen.getByRole('checkbox', { name: /Student study helper/ })).not.toBeChecked()
    expect(screen.getByRole('radio', { name: /Sample answers/ })).toBeChecked()
    expect(screen.getByRole('radio', { name: /school's own key/ })).toBeDisabled()
    const table = screen.getByRole('table', { name: 'Requests this month by portal' })
    expect(within(table).getByRole('row', { name: 'Teachers 3 0 1' })).toBeInTheDocument()
    expect(within(table).getByRole('row', { name: 'Students 0 0 0' })).toBeInTheDocument()
  })

  it('sends a typed key once and then shows only its last 4 characters', async () => {
    vi.mocked(api.fetchAiSettings).mockResolvedValue(OFF)
    vi.mocked(api.updateAiSettings).mockResolvedValue({ ...OFF, enabled: true, mode: 'ANTHROPIC', keySaved: true, keyLast4: 'abcd' })
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('checkbox', { name: /Teachers and principal/ }))
    await user.type(screen.getByLabelText('Anthropic key'), 'sk-ant-test-0000abcd')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(api.updateAiSettings).toHaveBeenCalledWith({
      enabled: true, studentHelperOn: false, mode: 'ANTHROPIC', monthlyLimit: 300,
      apiKey: 'sk-ant-test-0000abcd', removeKey: undefined,
    })
    const key = await screen.findByLabelText('Anthropic key')
    expect(key).toHaveValue('')
    expect(key).toHaveAttribute('placeholder', 'Saved, ending abcd')
    expect(document.body.textContent).not.toContain('sk-ant-test-0000abcd')
  })

  it('tells a school whose plan has no AI, and keeps the switches off', async () => {
    vi.mocked(api.fetchAiSettings).mockResolvedValue({ ...OFF, inPlan: false })
    renderPage()

    expect(await screen.findByText(/comes with the Standard and Premium plans/)).toBeInTheDocument()
    expect(screen.getByRole('checkbox', { name: /Teachers and principal/ })).toBeDisabled()
    expect(screen.getByRole('checkbox', { name: /Student study helper/ })).toBeDisabled()
  })
})

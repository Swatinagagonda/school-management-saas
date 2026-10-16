import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as examsApi from '@/api/endpoints/exams'
import type { GradeBandResponse, GradingPreset } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { GradingScalePage } from './GradingScalePage'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { roles: [], permissions: auth.permissions },
    can: (permission: string) => auth.permissions.includes(permission),
    hasRole: () => false,
  }),
}))

vi.mock('@/api/endpoints/exams', () => ({
  fetchGradeBands: vi.fn(),
  fetchGradingPresets: vi.fn(),
  applyGradingPreset: vi.fn(),
  createGradeBand: vi.fn(),
  updateGradeBand: vi.fn(),
  deleteGradeBand: vi.fn(),
}))

const api = vi.mocked(examsApi)

function band(grade: string, min: string, max: string, passing = true): GradeBandResponse {
  return { id: `band-${grade}`, grade, minPercentage: min, maxPercentage: max, gradePoint: null, remarks: null, passing }
}

const CBSE: GradingPreset = {
  code: 'CBSE',
  name: 'CBSE (9-point)',
  description: 'Nine grades with grade points.',
  bands: [{ grade: 'A1', minPercentage: '91.00', maxPercentage: '100.00', gradePoint: '10.00', remarks: null, passing: true }],
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter>
            <GradingScalePage />
          </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

describe('GradingScalePage', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    api.fetchGradingPresets.mockResolvedValue([CBSE])
  })

  it('shows the scale read-only to someone without exam:manage', async () => {
    auth.permissions = ['result:read']
    api.fetchGradeBands.mockResolvedValue([band('A', '80.00', '100.00'), band('F', '0.00', '39.99', false)])

    renderPage()

    expect((await screen.findAllByText('Not passed')).length).toBeGreaterThan(0)
    expect(screen.queryByText("Start from a board's scale")).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /edit grade/i })).not.toBeInTheDocument()
    expect(api.fetchGradingPresets).not.toHaveBeenCalled()
  })

  it('applies a board preset after the user confirms the replacement', async () => {
    auth.permissions = ['result:read', 'exam:manage']
    api.fetchGradeBands.mockResolvedValue([band('A', '80.00', '100.00')])
    api.applyGradingPreset.mockResolvedValue([])

    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: 'Use this scale' }))
    // It says what will be lost before doing it.
    expect(await screen.findByText(/replaces all 1 grades/)).toBeInTheDocument()
    await userEvent.click(screen.getAllByRole('button', { name: 'Use this scale' }).at(-1)!)

    await waitFor(() => expect(api.applyGradingPreset).toHaveBeenCalledWith('CBSE', expect.anything()))
  })

  it('warns when low percentages would get no grade', async () => {
    auth.permissions = ['result:read', 'exam:manage']
    api.fetchGradeBands.mockResolvedValue([band('A', '50.00', '100.00')])

    renderPage()

    expect(await screen.findByText(/Percentages below 50% get no grade/)).toBeInTheDocument()
  })

  it('shows a server refusal inside the form, and keeps it open', async () => {
    auth.permissions = ['result:read', 'exam:manage']
    api.fetchGradeBands.mockResolvedValue([band('A', '80.00', '100.00')])
    api.createGradeBand.mockRejectedValue(
      new ApiError(422, 'BUSINESS_RULE_VIOLATION' as never, 'This range overlaps grade A (80.00-100.00%)'),
    )

    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: 'Add grade' }))
    await userEvent.type(screen.getByRole('textbox', { name: /^Grade\b(?! point)/ }), 'B')
    await userEvent.type(screen.getByLabelText(/^From %/), '85')
    await userEvent.type(screen.getByLabelText(/^To %/), '90')
    await userEvent.click(screen.getByRole('button', { name: 'Save grade' }))

    expect(await screen.findByText(/overlaps grade A/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save grade' })).toBeInTheDocument()
  })
})

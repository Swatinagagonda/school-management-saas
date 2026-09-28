import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as studentsApi from '@/api/endpoints/students'
import type { GuardianMatch } from '@/api/types'
import { GuardianMatchPrompt } from './GuardianMatchPrompt'

vi.mock('@/api/endpoints/students', () => ({ findGuardianMatches: vi.fn() }))
const api = vi.mocked(studentsApi)

const RAVI: GuardianMatch = {
  id: 'g-1',
  firstName: 'Ravi',
  lastName: 'Rao',
  fullName: 'Ravi Rao',
  phone: '+91 98765 43210',
  matchedOn: ['PHONE'],
  children: [{ id: 's-1', fullName: 'Asha Rao', admissionNumber: 'ADM-0007' }],
}

function renderPrompt(props: Partial<Parameters<typeof GuardianMatchPrompt>[0]> = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const onLink = vi.fn()
  const onUnlink = vi.fn()
  render(
    <QueryClientProvider client={client}>
      <GuardianMatchPrompt phone="" nationalId="" linked={null} onLink={onLink} onUnlink={onUnlink} {...props} />
    </QueryClientProvider>,
  )
  return { onLink, onUnlink }
}

describe('GuardianMatchPrompt', () => {
  beforeEach(() => vi.resetAllMocks())

  it('asks nothing until there are enough digits to mean something', async () => {
    renderPrompt({ phone: '98' })
    await new Promise((r) => setTimeout(r, 450))
    expect(api.findGuardianMatches).not.toHaveBeenCalled()
  })

  it('shows the parent on file with their children, and links only when the clerk says so', async () => {
    api.findGuardianMatches.mockResolvedValue([RAVI])
    const { onLink } = renderPrompt({ phone: '09876543210' })

    expect(await screen.findByText('Already on file: Ravi Rao', {}, { timeout: 2000 })).toBeInTheDocument()
    expect(screen.getByText(/Asha Rao \(ADM-0007\)/)).toBeInTheDocument()
    expect(onLink).not.toHaveBeenCalled()

    await userEvent.click(screen.getByRole('button', { name: 'Same person' }))
    expect(onLink).toHaveBeenCalledWith(RAVI)
  })

  it('once linked, says so and offers an undo', async () => {
    const { onUnlink } = renderPrompt({ linked: RAVI, phone: RAVI.phone })

    expect(screen.getByText('Linked to Ravi Rao, already on file')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Undo' }))
    expect(onUnlink).toHaveBeenCalled()
    expect(api.findGuardianMatches).not.toHaveBeenCalled()
  })
})

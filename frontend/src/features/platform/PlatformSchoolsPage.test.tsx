import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/platform'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { PlatformSchoolsPage } from './PlatformSchoolsPage'

vi.mock('@/api/endpoints/platform', () => ({ fetchPlatformSchools: vi.fn(), fetchEndingSoon: vi.fn(), addSchool: vi.fn() }))

const mocked = vi.mocked(api)

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><ToastProvider><MemoryRouter><PlatformSchoolsPage /></MemoryRouter></ToastProvider></QueryClientProvider>)
}

beforeEach(() => {
  vi.resetAllMocks()
  mocked.fetchEndingSoon.mockResolvedValue([])
  mocked.fetchPlatformSchools.mockResolvedValue({
    content: [{
      id: 'u7', schoolId: 'SCH007', name: 'Sunrise School', adminEmail: 'head@sunrise.in', planCode: 'FREE', planName: 'Free Forever',
      phase: 'TRIAL', trialEndsOn: '2026-11-20', paidUntil: null, daysLeft: 13, students: 120, lastLogin: null, test: false,
    }],
    page: 0, size: 20, totalElements: 1, totalPages: 1, first: true, last: true,
  })
})

describe('Super Admin, Schools', () => {
  it('hides test schools at first, and shows them when the box is unticked', async () => {
    const user = userEvent.setup()
    renderPage()
    expect((await screen.findAllByText('Sunrise School')).length).toBeGreaterThan(0)
    expect(mocked.fetchPlatformSchools).toHaveBeenLastCalledWith({ search: '', status: '', hideTest: true }, 0, 20)

    await user.click(screen.getByRole('checkbox', { name: 'Hide test schools' }))
    await waitFor(() => expect(mocked.fetchPlatformSchools).toHaveBeenLastCalledWith({ search: '', status: '', hideTest: false }, 0, 20))
  })

  it('searches by school ID and filters by status', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.type(await screen.findByLabelText('Search schools'), 'SCH007')
    await user.selectOptions(screen.getByLabelText('Status'), 'EXPIRED')
    await waitFor(() => expect(mocked.fetchPlatformSchools).toHaveBeenLastCalledWith({ search: 'SCH007', status: 'EXPIRED', hideTest: true }, 0, 20))
  })
})

/* Add school with its principal (owner, 2026-12-07). */
describe('Super Admin, Add school', () => {
  it('adds a school with its principal, and asks for what is missing first', async () => {
    mocked.addSchool.mockResolvedValue({ schoolId: 's-9', schoolName: 'Green Valley', schoolCode: 'GREENVAL',
      principal: { id: 'p-1', name: 'Usha Krishnan', email: 'usha@school.in', canSignIn: true, mustChangePassword: true } })
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Add school' }))
    await user.click(screen.getAllByRole('button', { name: 'Add school' }).at(-1)!)
    expect(await screen.findByText('Enter the school name.')).toBeInTheDocument()
    await user.type(screen.getByRole('textbox', { name: /School name/ }), 'Green Valley')
    await user.type(screen.getByRole('textbox', { name: /Principal's first name/ }), 'Usha')
    await user.type(screen.getByRole('textbox', { name: /Last name/ }), 'Krishnan')
    await user.type(screen.getByRole('textbox', { name: /Phone/ }), '+919845000111')
    await user.type(screen.getByRole('textbox', { name: /Sign-in email/ }), 'usha@school.in')
    await user.type(screen.getByLabelText(/^Password/), 'StartPass12345')
    await user.click(screen.getAllByRole('button', { name: 'Add school' }).at(-1)!)
    await waitFor(() => expect(mocked.addSchool).toHaveBeenCalledWith('Green Valley', {
      firstName: 'Usha', lastName: 'Krishnan', gender: 'FEMALE', phone: '+919845000111', email: 'usha@school.in', password: 'StartPass12345',
    }))
  })
})

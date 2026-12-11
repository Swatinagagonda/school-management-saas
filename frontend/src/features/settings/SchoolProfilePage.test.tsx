import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as schoolApi from '@/api/endpoints/schoolAdmin'
import { SchoolProfilePage } from './SchoolProfilePage'

vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: () => true }) }))
vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchSchool: vi.fn(), updateSchool: vi.fn() }))
// The logo and signature cards load their own pictures; not what this test is about.
vi.mock('./SchoolLogoCard', () => ({ SchoolLogoCard: () => null }))
vi.mock('./SchoolSignatureCard', () => ({ SchoolSignatureCard: () => null }))

const SCHOOL = {
  id: 's-1', schoolId: 'SCH030', code: 'MADHOUSE', subdomain: 'madhouse', name: 'MadHouse Public School',
  email: null, phone: null, address: null, city: null, country: null,
  timezone: 'Asia/Kolkata', currency: 'INR', locale: 'en-IN',
  settings: { workingDays: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY'], weekStartsOn: 'MONDAY',
    admissionNumberPrefix: 'SAI', affiliationNumber: null, udiseCode: null, printWatermark: true },
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(<QueryClientProvider client={client}><MemoryRouter><SchoolProfilePage /></MemoryRouter></QueryClientProvider>)
}

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(schoolApi.fetchSchool).mockResolvedValue(SCHOOL as never)
})

/* Plain words beside Save (owner, 2026-12-07): the "saved" message at the top is out of sight at the bottom. */
describe('School profile: words beside Save', () => {
  it('nothing changed, then not saved yet, then saved, all beside the button', async () => {
    vi.mocked(schoolApi.updateSchool).mockImplementation(async () => ({ ...SCHOOL, settings: { ...SCHOOL.settings, admissionNumberPrefix: 'SPS' } }) as never)
    const user = userEvent.setup()
    renderPage()
    expect(await screen.findByText(/Nothing changed yet/)).toBeInTheDocument()
    const prefix = screen.getByRole('textbox', { name: /Admission number prefix/ })
    await user.clear(prefix)
    await user.type(prefix, 'SPS')
    expect(screen.getByText('Not saved yet')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /Save changes/ }))
    // Beside the button, and briefly on the button itself.
    expect((await screen.findAllByText('Saved')).length).toBeGreaterThan(0)
    expect(screen.getByText('Your changes have been saved.')).toBeInTheDocument()
    expect(schoolApi.updateSchool).toHaveBeenCalled()
  })
})

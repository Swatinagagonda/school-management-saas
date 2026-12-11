import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academicsApi from '@/api/endpoints/academics'
import * as schoolApi from '@/api/endpoints/schoolAdmin'
import * as studentsApi from '@/api/endpoints/students'
import type { StudentDetail } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { StudentFormPage } from './StudentFormPage'

vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: () => true, refreshUser: vi.fn() }) }))
vi.mock('@/api/endpoints/enquiries', () => ({ fetchEnquiry: vi.fn() }))
vi.mock('@/api/endpoints/academics', () => ({ fetchClasses: vi.fn() }))
vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchCampuses: vi.fn() }))
vi.mock('@/api/endpoints/students', () => ({
  admitStudent: vi.fn(), fetchStudent: vi.fn(), updateStudent: vi.fn(), findGuardianMatches: vi.fn(), uploadStudentPhoto: vi.fn(),
}))

// A big form typed into field by field: a roomier limit than the default 5 seconds.
vi.setConfig({ testTimeout: 30_000 })

function renderForm() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter initialEntries={['/students/new']}>
            <Routes>
              <Route path="/students/new" element={<StudentFormPage />} />
              <Route path="*" element={<p>Next step</p>} />
            </Routes>
          </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

async function fillChild(user: ReturnType<typeof userEvent.setup>) {
  await user.type(await screen.findByLabelText(/^First name/, { selector: 'input[name="firstName"]' }), 'Asha')
  await user.type(screen.getByLabelText(/^Last name/, { selector: 'input[name="lastName"]' }), 'Rao')
  await user.type(screen.getByLabelText(/Date of birth/), '2018-01-15')
  await user.selectOptions(screen.getByLabelText(/^Gender/), 'FEMALE')
  await user.type(screen.getByLabelText(/Admission date/), '2026-06-01')
}

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(academicsApi.fetchClasses).mockResolvedValue([])
  vi.mocked(schoolApi.fetchCampuses).mockResolvedValue([])
  vi.mocked(studentsApi.findGuardianMatches).mockResolvedValue([])
  vi.mocked(studentsApi.admitStudent).mockResolvedValue({ id: 'st-1' } as StudentDetail)
})

/* Guardians on the admission form, with fewer clicks (owner, 2026-12-07). */
describe('Admission: guardians', () => {
  it('the Father row is open from the start, phone first; Add guardian brings the Mother row', async () => {
    const user = userEvent.setup()
    renderForm()
    expect(await screen.findByRole('heading', { name: 'Guardians' })).toBeInTheDocument()
    expect(document.querySelector('input[name="guardians.0.phone"]')).not.toBeNull()
    expect(screen.getByText('Father', { selector: 'p' })).toBeInTheDocument()
    // Email and occupation wait behind "More".
    expect(document.querySelector('input[name="guardians.0.email"]')).toBeNull()
    await user.click(screen.getByRole('button', { name: 'Add guardian' }))
    expect(document.querySelector('select[name="guardians.1.relationship"]')).toHaveValue('MOTHER')
    expect(screen.getByRole('button', { name: 'Add guardian' })).toBeInTheDocument()
  })

  it('a parent row left empty is not sent, and the admission still goes through', async () => {
    const user = userEvent.setup()
    renderForm()
    await fillChild(user)
    await user.click(screen.getByRole('button', { name: 'Save and continue' }))
    await waitFor(() => expect(studentsApi.admitStudent).toHaveBeenCalled())
    expect(vi.mocked(studentsApi.admitStudent).mock.calls[0]![0].guardians).toEqual([])
  })

  it('a parent half typed is held back with a plain reason; filled in, it is sent as the main contact', async () => {
    const user = userEvent.setup()
    renderForm()
    await fillChild(user)
    const phone = document.querySelector('input[name="guardians.0.phone"]') as HTMLInputElement
    await user.type(phone, '+919845011111')
    await user.click(screen.getByRole('button', { name: 'Save and continue' }))
    expect(await screen.findAllByText('First name is required')).not.toHaveLength(0)
    expect(studentsApi.admitStudent).not.toHaveBeenCalled()

    await user.type(document.querySelector('input[name="guardians.0.firstName"]') as HTMLInputElement, 'Ravi')
    await user.type(document.querySelector('input[name="guardians.0.lastName"]') as HTMLInputElement, 'Rao')
    await user.click(screen.getByRole('button', { name: 'Save and continue' }))
    await waitFor(() => expect(studentsApi.admitStudent).toHaveBeenCalled())
    expect(vi.mocked(studentsApi.admitStudent).mock.calls[0]![0].guardians).toEqual([expect.objectContaining({
      firstName: 'Ravi', lastName: 'Rao', phone: '+919845011111', relationship: 'FATHER', primary: true, emergencyContact: true,
    })])
  })
})

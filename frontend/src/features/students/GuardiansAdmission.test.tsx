import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { StrictMode } from 'react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academicsApi from '@/api/endpoints/academics'
import * as financeApi from '@/api/endpoints/finance'
import * as schoolApi from '@/api/endpoints/schoolAdmin'
import * as studentsApi from '@/api/endpoints/students'
import type { StudentDetail } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { StudentFormPage } from './StudentFormPage'

vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: () => true, refreshUser: vi.fn() }) }))
vi.mock('@/api/endpoints/enquiries', () => ({ fetchEnquiry: vi.fn() }))
vi.mock('@/api/endpoints/academics', () => ({ fetchClasses: vi.fn(), fetchEnrollmentHistory: vi.fn(), enrolStudent: vi.fn(), transferEnrollment: vi.fn() }))
vi.mock('@/api/endpoints/finance', () => ({ fetchFirstBill: vi.fn() }))
vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchCampuses: vi.fn() }))
vi.mock('@/api/endpoints/students', () => ({
  admitStudent: vi.fn(), fetchStudent: vi.fn(), updateStudent: vi.fn(), findGuardianMatches: vi.fn(), uploadStudentPhoto: vi.fn(),
  addGuardian: vi.fn(), removeGuardian: vi.fn(), removeStudentPhoto: vi.fn(),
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

/* Back to step 1 from Fees (owner, 2026-12-11): the saved profile in the admission form with the steps, the class,
   the parents and the photo; "ok a": a class change after the first bill is allowed and the bill stays. */
describe('Admission: back to the student profile step', () => {
  const SAVED = {
    id: 'st-9', admissionNumber: 'SAI-0009', firstName: 'Asha', lastName: 'Rao', fullName: 'Asha Rao', dateOfBirth: '2018-01-15', age: 8,
    gender: 'FEMALE', admissionDate: '2026-06-01', status: 'ACTIVE', createdAt: '', updatedAt: '',
    guardians: [{ id: 'g-1', firstName: 'Ravi', lastName: 'Rao', fullName: 'Ravi Rao', phone: '+919845000111', relationship: 'FATHER',
      primary: true, emergencyContact: true, canPickup: true }],
  } as unknown as StudentDetail
  const CLASSES = [
    { id: 'c-1', name: 'Grade 1', numericLevel: 1, sections: [{ id: 's-1a', name: 'A' }, { id: 's-1b', name: 'B' }] },
    { id: 'c-2', name: 'Grade 2', numericLevel: 2, sections: [{ id: 's-2a', name: 'A' }] },
  ]
  const ENROLLED = { id: 'e-1', studentId: 'st-9', classId: 'c-1', className: 'Grade 1', sectionId: 's-1a', sectionName: 'A', rollNumber: '4', status: 'ENROLLED' }

  function renderStep() {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <ToastProvider>
          <ConfirmProvider>
            <MemoryRouter initialEntries={['/students/admit/st-9/profile']}>
              <Routes>
                <Route path="/students/admit/:id/profile" element={<StudentFormPage admission />} />
                <Route path="/students/admit/:id/fees" element={<p>Fees step</p>} />
                <Route path="*" element={<p>Somewhere else</p>} />
              </Routes>
            </MemoryRouter>
          </ConfirmProvider>
        </ToastProvider>
      </QueryClientProvider>,
    )
  }

  beforeEach(() => {
    vi.mocked(studentsApi.fetchStudent).mockResolvedValue(SAVED)
    vi.mocked(studentsApi.updateStudent).mockResolvedValue(SAVED)
    vi.mocked(studentsApi.addGuardian).mockResolvedValue(SAVED)
    vi.mocked(studentsApi.removeGuardian).mockResolvedValue({ ...SAVED, guardians: [] } as StudentDetail)
    vi.mocked(academicsApi.fetchClasses).mockResolvedValue(CLASSES as never)
    vi.mocked(academicsApi.fetchEnrollmentHistory).mockResolvedValue([ENROLLED] as never)
    vi.mocked(academicsApi.transferEnrollment).mockResolvedValue(ENROLLED as never)
    vi.mocked(financeApi.fetchFirstBill).mockResolvedValue({ existing: null } as never)
  })

  it('opens the admission form with the steps, the class and the saved parent; saving goes on to Fees', async () => {
    const user = userEvent.setup()
    renderStep()
    expect(await screen.findByRole('heading', { name: 'Admit student' })).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Admission steps' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Fees/ })).toHaveAttribute('href', '/students/admit/st-9/fees')
    await waitFor(() => expect(screen.getByLabelText('Section')).toHaveValue('s-1a'))
    expect(screen.getByLabelText('Class')).toHaveValue('c-1')
    expect(screen.getByText('Ravi Rao')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Photo' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /Save and continue/ }))
    await waitFor(() => expect(studentsApi.updateStudent).toHaveBeenCalled())
    expect(vi.mocked(studentsApi.updateStudent).mock.calls[0]![0]).toBe('st-9')
    expect(await screen.findByText('Fees step')).toBeInTheDocument()
    // Nothing moved, nobody added.
    expect(academicsApi.transferEnrollment).not.toHaveBeenCalled()
    expect(academicsApi.enrolStudent).not.toHaveBeenCalled()
    expect(studentsApi.addGuardian).not.toHaveBeenCalled()
  })

  it('a new section moves the student; a new parent is added', async () => {
    const user = userEvent.setup()
    renderStep()
    await waitFor(() => expect(screen.getByLabelText('Section')).toHaveValue('s-1a'))
    await user.selectOptions(screen.getByLabelText('Section'), 's-1b')
    await user.click(screen.getByRole('button', { name: 'Add guardian' }))
    await user.type(document.querySelector('input[name="guardians.0.phone"]')!, '+919845000222')
    await user.type(document.querySelector('input[name="guardians.0.firstName"]')!, 'Meena')
    await user.type(document.querySelector('input[name="guardians.0.lastName"]')!, 'Rao')
    await user.click(screen.getByRole('button', { name: /Save and continue/ }))
    expect(await screen.findByText('Fees step')).toBeInTheDocument()
    expect(vi.mocked(academicsApi.transferEnrollment).mock.calls[0]).toEqual(['e-1', { sectionId: 's-1b', rollNumber: undefined }])
    const added = vi.mocked(studentsApi.addGuardian).mock.calls[0]!
    expect(added[0]).toBe('st-9')
    expect(added[1]).toMatchObject({ firstName: 'Meena', lastName: 'Rao', phone: '+919845000222', primary: false })
  })

  // Owner, 2026-12-11: "save button not working". Coming from Fees the student is already loaded, so the form used to
  // draw its empty Father row first; the half-made row it left behind blocked Save without a word.
  it('coming from Fees with the student already loaded, a student in no class yet: Save works', async () => {
    vi.mocked(academicsApi.fetchEnrollmentHistory).mockResolvedValue([])
    const user = userEvent.setup()
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    client.setQueryData(['students', 'st-9'], { ...SAVED, guardians: [] })
    // StrictMode, as the app runs in development: the bug only showed there.
    render(
      <StrictMode>
      <QueryClientProvider client={client}>
        <ToastProvider>
          <ConfirmProvider>
            <MemoryRouter initialEntries={['/students/admit/st-9/profile']}>
              <Routes>
                <Route path="/students/admit/:id/profile" element={<StudentFormPage admission />} />
                <Route path="/students/admit/:id/fees" element={<p>Fees step</p>} />
              </Routes>
            </MemoryRouter>
          </ConfirmProvider>
        </ToastProvider>
      </QueryClientProvider>
      </StrictMode>,
    )
    await waitFor(() => expect(screen.getByDisplayValue('Asha')).toBeInTheDocument())
    await user.click(screen.getByRole('button', { name: /Save and continue/ }))
    expect(await screen.findByText('Fees step')).toBeInTheDocument()
    expect(studentsApi.updateStudent).toHaveBeenCalled()
    expect(studentsApi.addGuardian).not.toHaveBeenCalled()
  })

  it('a saved parent is removed with one tap', async () => {
    const user = userEvent.setup()
    renderStep()
    await user.click(await screen.findByRole('button', { name: 'Remove Ravi Rao' }))
    await waitFor(() => expect(studentsApi.removeGuardian).toHaveBeenCalledWith('st-9', 'g-1'))
    await waitFor(() => expect(screen.queryByText('Ravi Rao')).not.toBeInTheDocument())
  })

  it('"ok a": after the first bill, a class change is allowed and says the bill stays', async () => {
    vi.mocked(financeApi.fetchFirstBill).mockResolvedValue({ existing: { id: 'inv-1' } } as never)
    const user = userEvent.setup()
    renderStep()
    await waitFor(() => expect(screen.getByLabelText('Class')).toHaveValue('c-1'))
    expect(screen.queryByText(/stays as it is/)).not.toBeInTheDocument()
    await user.selectOptions(screen.getByLabelText('Class'), 'c-2')
    expect(screen.getByText('The fee bill made for Grade 1 stays as it is; change it from Fee bills.')).toBeInTheDocument()
  })
})

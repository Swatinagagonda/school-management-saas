import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academicsApi from '@/api/endpoints/academics'
import * as api from '@/api/endpoints/enquiries'
import * as schoolApi from '@/api/endpoints/schoolAdmin'
import * as studentsApi from '@/api/endpoints/students'
import type { Enquiry, EnquiryCounts, PageResponse, SchoolClassResponse, StudentDetail } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { StudentFormPage } from '@/features/students/StudentFormPage'
import { EnquiriesPage } from './EnquiriesPage'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }),
}))
vi.mock('@/api/endpoints/enquiries', () => ({
  fetchEnquiries: vi.fn(),
  fetchEnquiryCounts: vi.fn(),
  fetchEnquiry: vi.fn(),
  createEnquiry: vi.fn(),
  updateEnquiry: vi.fn(),
  changeEnquiryStatus: vi.fn(),
}))
vi.mock('@/api/endpoints/academics', () => ({ fetchClasses: vi.fn() }))
vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchCampuses: vi.fn() }))
vi.mock('@/api/endpoints/students', () => ({
  admitStudent: vi.fn(),
  fetchStudent: vi.fn(),
  updateStudent: vi.fn(),
  findGuardianMatches: vi.fn(),
}))

const mocked = vi.mocked(api)

const GRADE_5: SchoolClassResponse = {
  id: 'c5', name: 'Grade 5', numericLevel: 5, displayOrder: 5, campusId: null, campusName: null, totalStudents: 1,
  sections: [{ id: 's5a', name: 'A', displayName: 'Grade 5 - A', classId: 'c5', className: 'Grade 5', capacity: 40, occupied: 1 } as never],
}

const MEERA: Enquiry = {
  id: 'e1', enquiryNumber: 'ENQ-2026-000001', status: 'NEW', source: 'WALK_IN',
  childFirstName: 'Meera', childLastName: 'Iyer', dateOfBirth: '2015-06-15', gender: 'FEMALE',
  classId: 'c5', className: 'Grade 5',
  parentFirstName: 'Lata', parentLastName: 'Iyer', relationship: 'MOTHER', phone: '+91 98450 11111', email: 'lata@example.com',
  notes: 'Elder sister in Grade 7', visitOn: null, visitTime: null, closedReason: null,
  studentId: null, studentAdmissionNumber: null, createdAt: '2026-10-20T04:30:00Z', statusChangedAt: '2026-10-20T04:30:00Z',
}

const COUNTS: EnquiryCounts = { byStatus: { NEW: 1, CONTACTED: 2, VISIT_BOOKED: 0, ADMITTED: 3, CLOSED: 1 }, open: 3 }

function page(content: Enquiry[]): PageResponse<Enquiry> {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages: 1, first: true, last: true }
}

function Where() {
  const location = useLocation()
  return <p data-testid="where" data-state={JSON.stringify(location.state)}>{location.pathname + location.search}</p>
}

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        {/* The admission form asks before leaving with unsaved changes. */}
        <ConfirmProvider>
        <MemoryRouter initialEntries={[path]}>
          <Routes>
            <Route path="/enquiries" element={<EnquiriesPage />} />
            <Route path="/students/new" element={<><StudentFormPage /><Where /></>} />
            <Route path="/students/:id" element={<Where />} />
            <Route path="/students/admit/:id/documents" element={<Where />} />
          </Routes>
        </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

const MANAGER = ['enquiry:read', 'enquiry:manage', 'student:create', 'student:read']

beforeEach(() => {
  vi.resetAllMocks()
  mocked.fetchEnquiries.mockResolvedValue(page([MEERA]))
  mocked.fetchEnquiryCounts.mockResolvedValue(COUNTS)
  mocked.fetchEnquiry.mockResolvedValue(MEERA)
  vi.mocked(academicsApi.fetchClasses).mockResolvedValue([GRADE_5])
  vi.mocked(schoolApi.fetchCampuses).mockResolvedValue([])
  vi.mocked(studentsApi.findGuardianMatches).mockResolvedValue([])
})

describe('Enquiries list', () => {
  it('shows each enquiry with its status, counts each status, and filters by status, search and class', async () => {
    auth.permissions = MANAGER
    renderAt('/enquiries')

    expect(await screen.findByRole('button', { name: 'Meera Iyer, ENQ-2026-000001, New' })).toBeInTheDocument()
    expect(screen.getByText(/Lata Iyer · \+91 98450 11111 · Walk-in/)).toBeInTheDocument()
    expect(await screen.findByText('3 still being followed up. Admit from an enquiry and nothing is typed twice.')).toBeInTheDocument()
    const chips = screen.getByRole('group', { name: 'Show' })
    expect(within(chips).getByRole('button', { name: 'All (7)' })).toHaveAttribute('aria-pressed', 'true')

    await userEvent.click(within(chips).getByRole('button', { name: 'Contacted (2)' }))
    await waitFor(() => expect(mocked.fetchEnquiries).toHaveBeenLastCalledWith(expect.objectContaining({ status: 'CONTACTED', page: 0 })))

    await userEvent.type(screen.getByRole('searchbox', { name: 'Search enquiries' }), '98450')
    await waitFor(() => expect(mocked.fetchEnquiries).toHaveBeenLastCalledWith(expect.objectContaining({ search: '98450' })))

    await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Class wanted' }), 'Grade 5')
    await waitFor(() => expect(mocked.fetchEnquiries).toHaveBeenLastCalledWith(expect.objectContaining({ classId: 'c5' })))
  })

  it('the principal reads enquiries but has no New, Edit or next-step buttons', async () => {
    auth.permissions = ['enquiry:read']
    renderAt('/enquiries')

    await userEvent.click(await screen.findByRole('button', { name: /Meera Iyer, ENQ/ }))
    const dialog = await screen.findByRole('dialog')
    expect(await within(dialog).findByText('Elder sister in Grade 7')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'New enquiry' })).not.toBeInTheDocument()
    expect(within(dialog).queryByRole('button', { name: 'Edit details' })).not.toBeInTheDocument()
    expect(within(dialog).queryByRole('button', { name: 'Mark contacted' })).not.toBeInTheDocument()
    expect(within(dialog).queryByRole('link', { name: 'Admit' })).not.toBeInTheDocument()
  })
})

describe('Recording an enquiry', () => {
  it('asks only for the child, a parent and a phone, checks the phone, and sends what was typed, trimmed', async () => {
    auth.permissions = MANAGER
    mocked.createEnquiry.mockResolvedValue({ ...MEERA, id: 'e2', enquiryNumber: 'ENQ-2026-000002' })
    renderAt('/enquiries?new=1')

    const dialog = await screen.findByRole('dialog', { name: 'New enquiry' })
    await userEvent.click(within(dialog).getByRole('button', { name: 'Record enquiry' }))
    expect(within(dialog).getByText("The child's first name is required")).toBeInTheDocument()
    expect(within(dialog).getByText('A phone number is required')).toBeInTheDocument()
    expect(mocked.createEnquiry).not.toHaveBeenCalled()

    const child = within(dialog).getByRole('group', { name: 'The child' })
    const parent = within(dialog).getByRole('group', { name: 'The parent' })
    await userEvent.type(within(child).getByLabelText(/First name/), ' Arjun ')
    await userEvent.type(within(child).getByLabelText(/Last name/), 'Shah')
    await userEvent.selectOptions(within(child).getByLabelText('Class wanted'), 'Grade 5')
    await userEvent.type(within(parent).getByLabelText(/First name/), 'Raj')
    await userEvent.type(within(parent).getByLabelText(/Last name/), 'Shah')
    await userEvent.selectOptions(within(parent).getByLabelText('Relationship'), 'Father')
    await userEvent.type(within(parent).getByLabelText(/Phone/), '98450 1234x')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Record enquiry' }))
    expect(within(dialog).getByText(/valid phone number/)).toBeInTheDocument()

    await userEvent.clear(within(parent).getByLabelText(/Phone/))
    await userEvent.type(within(parent).getByLabelText(/Phone/), '98450 22222')
    await userEvent.selectOptions(within(dialog).getByLabelText('How they heard of us'), 'Referral')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Record enquiry' }))

    await waitFor(() => expect(mocked.createEnquiry).toHaveBeenCalledWith({
      childFirstName: 'Arjun', childLastName: 'Shah', dateOfBirth: undefined, gender: undefined, classId: 'c5',
      parentFirstName: 'Raj', parentLastName: 'Shah', relationship: 'FATHER', phone: '98450 22222',
      email: undefined, source: 'REFERRAL', notes: undefined,
    }))
  })
})

describe('Following an enquiry up', () => {
  it('marks it contacted, books a visit with a day and a time, and closes it only with a reason', async () => {
    auth.permissions = MANAGER
    mocked.changeEnquiryStatus.mockImplementation(async (_id, request) => ({ ...MEERA, status: request.status }))
    renderAt('/enquiries')
    await userEvent.click(await screen.findByRole('button', { name: /Meera Iyer, ENQ/ }))
    const dialog = await screen.findByRole('dialog')

    await userEvent.click(await within(dialog).findByRole('button', { name: 'Mark contacted' }))
    await waitFor(() => expect(mocked.changeEnquiryStatus).toHaveBeenLastCalledWith('e1', { status: 'CONTACTED' }))

    await userEvent.click(within(dialog).getByRole('button', { name: 'Book a visit' }))
    const day = within(dialog).getByLabelText('Day of the visit')
    await userEvent.clear(day)
    await userEvent.type(day, '2099-01-15')
    await userEvent.type(within(dialog).getByLabelText('Time (optional)'), '10:30')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Book visit' }))
    await waitFor(() => expect(mocked.changeEnquiryStatus).toHaveBeenLastCalledWith('e1',
      { status: 'VISIT_BOOKED', visitOn: '2099-01-15', visitTime: '10:30' }))

    await userEvent.click(within(dialog).getByRole('button', { name: 'Close enquiry', expanded: false }))
    const confirm = within(dialog).getAllByRole('button', { name: 'Close enquiry' }).at(-1)!
    expect(confirm).toBeDisabled()
    await userEvent.type(within(dialog).getByLabelText('Why is it being closed?'), 'Chose another school')
    await userEvent.click(confirm)
    await waitFor(() => expect(mocked.changeEnquiryStatus).toHaveBeenLastCalledWith('e1',
      { status: 'CLOSED', reason: 'Chose another school' }))
  })

  it('a closed enquiry offers only Reopen; an admitted one links to the student and offers nothing', async () => {
    auth.permissions = MANAGER
    mocked.fetchEnquiry.mockResolvedValueOnce({ ...MEERA, status: 'CLOSED', closedReason: 'No reply' })
    renderAt('/enquiries')
    await userEvent.click(await screen.findByRole('button', { name: /Meera Iyer, ENQ/ }))
    let dialog = await screen.findByRole('dialog')
    expect(await within(dialog).findByText('No reply')).toBeInTheDocument()
    expect(within(dialog).getByRole('button', { name: 'Reopen' })).toBeInTheDocument()
    expect(within(dialog).queryByRole('link', { name: 'Admit' })).not.toBeInTheDocument()
    // The footer's Close; the corner's is the other.
    await userEvent.click(within(dialog).getAllByRole('button', { name: 'Close' }).at(-1)!)

    mocked.fetchEnquiry.mockResolvedValueOnce({ ...MEERA, id: 'e9', status: 'ADMITTED', studentId: 'st1', studentAdmissionNumber: 'ADM-2026-000004' })
    mocked.fetchEnquiries.mockResolvedValue(page([{ ...MEERA, id: 'e9' }]))
    await userEvent.click(await screen.findByRole('button', { name: /Meera Iyer, ENQ/ }))
    dialog = await screen.findByRole('dialog')
    expect(await within(dialog).findByRole('link', { name: 'Admitted as ADM-2026-000004' })).toHaveAttribute('href', '/students/st1')
    expect(within(dialog).queryByRole('button', { name: 'Mark contacted' })).not.toBeInTheDocument()
    expect(within(dialog).queryByRole('button', { name: 'Edit details' })).not.toBeInTheDocument()
  })
})

describe('Admitting from an enquiry', () => {
  it('opens the admission form filled in from the enquiry, and admits with the enquiry attached', async () => {
    auth.permissions = MANAGER
    vi.mocked(studentsApi.admitStudent).mockResolvedValue({ id: 'st1' } as StudentDetail)
    renderAt('/enquiries')
    await userEvent.click(await screen.findByRole('button', { name: /Meera Iyer, ENQ/ }))
    await userEvent.click(await within(await screen.findByRole('dialog')).findByRole('link', { name: 'Admit' }))

    expect(await screen.findByText(/Filled in from enquiry/)).toBeInTheDocument()
    expect(screen.getByTestId('where')).toHaveTextContent('/students/new?enquiry=e1')
    // Nothing typed twice: the child, the class and the parent are all there.
    await waitFor(() => expect(screen.getByLabelText(/^First name/, { selector: '#firstName, input[name="firstName"]' })).toHaveValue('Meera'))
    expect(screen.getByLabelText('Class')).toHaveValue('c5')
    expect(document.querySelector('input[name="guardians.0.firstName"]')).toHaveValue('Lata')
    expect(document.querySelector('input[name="guardians.0.phone"]')).toHaveValue('+91 98450 11111')

    // What the enquiry could not know: the section and the admission date.
    await userEvent.selectOptions(screen.getByLabelText('Section'), 'A')
    await userEvent.type(screen.getByLabelText(/Admission date/), '2026-10-20')
    await userEvent.click(screen.getByRole('button', { name: 'Save and continue' }))

    await waitFor(() => expect(studentsApi.admitStudent).toHaveBeenCalledWith(expect.objectContaining({
      firstName: 'Meera', lastName: 'Iyer', dateOfBirth: '2015-06-15', gender: 'FEMALE', sectionId: 's5a',
      guardians: [expect.objectContaining({ firstName: 'Lata', lastName: 'Iyer', phone: '+91 98450 11111', relationship: 'MOTHER', primary: true })],
    }), 'e1'))
    // Since 2026-11-06 the admission goes on to step 2, Documents; the receipt and the form are on Done.
    await waitFor(() => expect(screen.getByTestId('where')).toHaveTextContent('/students/admit/st1/documents'))
  })
})

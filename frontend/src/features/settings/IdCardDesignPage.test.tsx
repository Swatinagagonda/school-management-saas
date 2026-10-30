import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/idCardDesign'
import type { IdCardDesignView } from '@/api/endpoints/idCardDesign'
import * as staffApi from '@/api/endpoints/staff'
import * as studentsApi from '@/api/endpoints/students'
import { IdCardDesignPage } from './IdCardDesignPage'

const toast = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => toast }))
vi.mock('@/components/ui/ConfirmProvider', () => ({ useConfirm: () => () => Promise.resolve(true) }))
vi.mock('@/api/endpoints/students', () => ({ fetchStudents: vi.fn() }))
vi.mock('@/api/endpoints/staff', () => ({ fetchStaff: vi.fn() }))
const auth = vi.hoisted(() => ({ can: (_: string): boolean => true }))
vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => auth }))
vi.mock('@/api/endpoints/idCardDesign', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/idCardDesign')>()),
  fetchIdCardDesign: vi.fn(),
  saveIdCardDesign: vi.fn(),
  resetIdCardDesign: vi.fn(),
  previewIdCardDesign: vi.fn(),
}))

const ALL = ['CLASS_SECTION', 'ROLL_NUMBER', 'BLOOD_GROUP', 'VALID_TILL'] as const
const STAFF = ['EMPLOYEE_ID', 'DEPARTMENT', 'BLOOD_GROUP', 'JOINING_DATE', 'VALID_TILL'] as const
const STUDENT_PREVIEW = { kind: 'STUDENT', id: undefined }
const COLOURS = [
  { name: 'Navy', hex: '#0D2B54' }, { name: 'Maroon', hex: '#7A1F2B' }, { name: 'Green', hex: '#1E6B3A' },
  { name: 'Royal blue', hex: '#1D4ED8' }, { name: 'Purple', hex: '#5B21B6' }, { name: 'Teal', hex: '#0F5E63' },
  { name: 'Brown', hex: '#6B3E1F' }, { name: 'Black', hex: '#111827' },
]

function view(over: Partial<IdCardDesignView> = {}): IdCardDesignView {
  return {
    brandColour: '#0D2B54', logoPosition: 'HEADER_RIGHT', fields: [...ALL], staffFields: [...STAFF], isDefault: true,
    changedByName: null, changedAt: null, logo: 'OK',
    choices: { colours: COLOURS, customColour: true, logoPositions: ['HEADER_RIGHT', 'HEADER_LEFT'], fields: [...ALL], staffFields: [...STAFF] },
    ...over,
  }
}

/** A tick box in one of the two groups: the student cards' or the staff cards'. */
function box(group: 'student' | 'staff', label: string) {
  return within(screen.getByRole('group', { name: `Details on ${group} cards` })).getByLabelText(label)
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <IdCardDesignPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(api.fetchIdCardDesign).mockResolvedValue(view())
  vi.mocked(api.previewIdCardDesign).mockResolvedValue('data:image/png;base64,AAAA')
})

describe('ID card design', () => {
  it('never changed: Classic navy, logo top right, every detail; the preview on a picked student', async () => {
    renderPage()
    expect(await screen.findByText('Never changed: the default design, Classic navy.')).toBeInTheDocument()
    expect(screen.getByRole('radio', { name: 'Navy' })).toHaveAttribute('aria-checked', 'true')
    expect(screen.getByLabelText('Top right')).toBeChecked()
    for (const label of ['Class & section', 'Roll number', 'Blood group', 'Valid till']) {
      expect(box('student', label)).toBeChecked()
    }
    for (const label of ['Employee ID', 'Department or subject', 'Blood group', 'Date of joining', 'Valid till']) {
      expect(box('staff', label)).toBeChecked()
    }
    expect(await screen.findByRole('img', { name: 'Student ID card preview' })).toBeInTheDocument()
    expect(api.previewIdCardDesign).toHaveBeenCalledWith(
      { brandColour: '#0D2B54', logoPosition: 'HEADER_RIGHT', fields: [...ALL], staffFields: [...STAFF] }, STUDENT_PREVIEW)
    expect(screen.getByRole('button', { name: 'Save changes' })).toBeDisabled()
  })

  it('choose maroon, the logo top left, no blood group: the preview follows; Save stores it and says who changed it', async () => {
    const user = userEvent.setup()
    vi.mocked(api.saveIdCardDesign).mockResolvedValue(view({
      brandColour: '#7A1F2B', logoPosition: 'HEADER_LEFT', fields: ['CLASS_SECTION', 'ROLL_NUMBER', 'VALID_TILL'],
      isDefault: false, changedByName: 'Swati Office', changedAt: '2026-10-30T10:45:00Z',
    }))
    renderPage()
    await user.click(await screen.findByRole('radio', { name: 'Maroon' }))
    await user.click(screen.getByLabelText('Top left'))
    await user.click(box('student', 'Blood group'))
    const chosen = { brandColour: '#7A1F2B', logoPosition: 'HEADER_LEFT', fields: ['CLASS_SECTION', 'ROLL_NUMBER', 'VALID_TILL'], staffFields: [...STAFF] }
    await waitFor(() => expect(api.previewIdCardDesign).toHaveBeenLastCalledWith(chosen, STUDENT_PREVIEW))
    expect(screen.getByText('Not saved yet: only this preview has changed.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Save changes' }))
    expect(api.saveIdCardDesign).toHaveBeenCalledWith(chosen)
    expect(await screen.findByText(/^Last changed by Swati Office on /)).toBeInTheDocument()
  }, 20_000)

  it('too light a colour: says why, no preview of it, and no saving', async () => {
    const user = userEvent.setup()
    renderPage()
    const code = await screen.findByLabelText('Colour code')
    await user.clear(code)
    await user.type(code, '#FFEB3B')
    expect(await screen.findByText(/This colour is too light/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save changes' })).toBeDisabled()
    await new Promise((r) => setTimeout(r, 500))
    expect(api.previewIdCardDesign).not.toHaveBeenCalledWith(expect.objectContaining({ brandColour: '#FFEB3B' }), expect.anything())
  }, 20_000)

  it('every detail unticked: says one must stay', async () => {
    const user = userEvent.setup()
    renderPage()
    await screen.findByRole('group', { name: 'Details on student cards' })
    for (const label of ['Class & section', 'Roll number', 'Blood group', 'Valid till']) {
      await user.click(box('student', label))
    }
    expect(screen.getByText('Keep at least one detail on the card.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save changes' })).toBeDisabled()
  }, 20_000)

  it('staff details: untick some and Save sends them; never the private ones; one must stay', async () => {
    const user = userEvent.setup()
    vi.mocked(api.saveIdCardDesign).mockResolvedValue(view({ staffFields: ['EMPLOYEE_ID', 'VALID_TILL'], isDefault: false }))
    renderPage()
    const staff = await screen.findByRole('group', { name: 'Details on staff cards' })
    expect(within(staff).getByText(/Personal phone, home address, date of birth, salary and Aadhaar never are/)).toBeInTheDocument()
    expect(within(staff).getAllByRole('checkbox')).toHaveLength(5)
    for (const label of ['Employee ID', 'Department or subject', 'Blood group', 'Date of joining', 'Valid till']) {
      await user.click(box('staff', label))
    }
    expect(within(staff).getByText('Keep at least one detail on the card.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save changes' })).toBeDisabled()

    await user.click(box('staff', 'Valid till'))
    await user.click(box('staff', 'Employee ID'))
    await user.click(screen.getByRole('button', { name: 'Save changes' }))
    // Kept in the order the card prints them, whatever order they were ticked in.
    expect(api.saveIdCardDesign).toHaveBeenCalledWith(expect.objectContaining({ fields: [...ALL], staffFields: ['EMPLOYEE_ID', 'VALID_TILL'] }))
  }, 20_000)

  it('the preview switches to a staff card, on a staff member chosen by name', async () => {
    const user = userEvent.setup()
    vi.mocked(staffApi.fetchStaff).mockResolvedValue({
      content: [{ id: 'sf-3', fullName: 'Lakshmi Narayanan', designation: 'Senior Teacher' }],
      page: 0, size: 6, totalElements: 1, totalPages: 1, first: true, last: true,
    } as never)
    renderPage()
    await user.click(await screen.findByRole('radio', { name: 'Staff card' }))
    await waitFor(() => expect(api.previewIdCardDesign).toHaveBeenLastCalledWith(expect.anything(), { kind: 'STAFF', id: undefined }))
    await user.type(screen.getByLabelText('Preview with a staff member'), 'Laks')
    await user.click(await screen.findByRole('button', { name: /Lakshmi Narayanan/ }))
    await waitFor(() => expect(api.previewIdCardDesign).toHaveBeenLastCalledWith(expect.anything(), { kind: 'STAFF', id: 'sf-3' }))
    expect(await screen.findByRole('img', { name: 'Staff ID card preview for Lakshmi Narayanan' })).toBeInTheDocument()
  }, 20_000)

  it('someone who cannot see staff records gets no staff card preview', async () => {
    auth.can = (p: string) => p !== 'staff:read'
    try {
      renderPage()
      expect(await screen.findByLabelText('Preview with a student')).toBeInTheDocument()
      expect(screen.queryByRole('radio', { name: 'Staff card' })).not.toBeInTheDocument()
    } finally {
      auth.can = () => true
    }
  })

  it('Reset to default, after asking', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue(view({ brandColour: '#1E6B3A', isDefault: false, changedByName: 'Swati Office', changedAt: '2026-10-30T10:45:00Z' }))
    vi.mocked(api.resetIdCardDesign).mockResolvedValue(view({ changedByName: 'Swati Office', changedAt: '2026-10-30T11:00:00Z' }))
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Reset to default' }))
    await waitFor(() => expect(api.resetIdCardDesign).toHaveBeenCalled())
    expect(toast.success).toHaveBeenCalledWith('Back to the default design: Classic navy.')
    expect(await screen.findByRole('radio', { name: 'Navy' })).toHaveAttribute('aria-checked', 'true')
  })

  it('preview with any student: search, choose, and the preview is on them', async () => {
    const user = userEvent.setup()
    vi.mocked(studentsApi.fetchStudents).mockResolvedValue({
      content: [{ id: 'st-9', fullName: 'Venkata Lakshminarasimha', className: 'Grade 5', sectionName: 'A' }],
      page: 0, size: 6, totalElements: 1, totalPages: 1, first: true, last: true,
    } as never)
    renderPage()
    await user.type(await screen.findByLabelText('Preview with a student'), 'Venk')
    await user.click(await screen.findByRole('button', { name: /Venkata Lakshminarasimha/ }))
    expect(screen.getByText('Venkata Lakshminarasimha')).toBeInTheDocument()
    await waitFor(() => expect(api.previewIdCardDesign).toHaveBeenLastCalledWith(expect.anything(), { kind: 'STUDENT', id: 'st-9' }))
  }, 20_000)

  it('the logo check: missing, and too small', async () => {
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue(view({ logo: 'MISSING' }))
    const { unmount } = renderPage()
    expect(await screen.findByText('Your school has no logo')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'School profile' })).toHaveAttribute('href', '/settings/school')
    unmount()
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue(view({ logo: 'LOW_QUALITY' }))
    renderPage()
    expect(await screen.findByText('The logo is small and may print blurry')).toBeInTheDocument()
  })
})

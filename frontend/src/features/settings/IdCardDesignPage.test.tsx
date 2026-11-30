import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/idCardDesign'
import type { IdCardDesignChoice, IdCardDesignView } from '@/api/endpoints/idCardDesign'
import * as staffApi from '@/api/endpoints/staff'
import * as studentsApi from '@/api/endpoints/students'
import { printPdf } from '@/lib/printPdf'
import { IdCardDesignPage } from './IdCardDesignPage'

const toast = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => toast }))
vi.mock('@/components/ui/ConfirmProvider', () => ({ useConfirm: () => () => Promise.resolve(true) }))
vi.mock('@/api/endpoints/students', () => ({ fetchStudents: vi.fn() }))
vi.mock('@/api/endpoints/staff', () => ({ fetchStaff: vi.fn() }))
vi.mock('@/lib/printPdf', () => ({ printPdf: vi.fn() }))
const auth = vi.hoisted(() => ({ can: (_: string): boolean => true }))
vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => auth }))
vi.mock('@/api/endpoints/idCardDesign', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/idCardDesign')>()),
  fetchIdCardDesign: vi.fn(),
  saveIdCardDesign: vi.fn(),
  resetIdCardDesign: vi.fn(),
  previewIdCardDesign: vi.fn(),
  tryPrintIdCardDesign: vi.fn(),
}))

const ALL = ['CLASS_SECTION', 'ROLL_NUMBER', 'BLOOD_GROUP', 'VALID_TILL'] as const
const STAFF = ['EMPLOYEE_ID', 'DEPARTMENT', 'BLOOD_GROUP', 'JOINING_DATE', 'VALID_TILL'] as const
const COLOURS = [
  { name: 'Navy', hex: '#0D2B54' }, { name: 'Maroon', hex: '#7A1F2B' }, { name: 'Green', hex: '#1E6B3A' },
  { name: 'Royal blue', hex: '#1D4ED8' }, { name: 'Purple', hex: '#5B21B6' }, { name: 'Teal', hex: '#0F5E63' },
  { name: 'Brown', hex: '#6B3E1F' }, { name: 'Black', hex: '#111827' },
]
const DEFAULT: IdCardDesignChoice = {
  brandColour: '#0D2B54', logoPosition: 'HEADER_RIGHT', fields: [...ALL], staffFields: [...STAFF],
  look: 'CLASSIC', staffLook: 'CLASSIC', staffBrandColour: '#0D2B54', staffLogoPosition: 'HEADER_RIGHT',
  back: false, staffBack: false,
}

function view(over: Partial<IdCardDesignView> = {}): IdCardDesignView {
  return {
    ...DEFAULT, isDefault: true, changedByName: null, changedAt: null, logo: 'OK',
    choices: {
      colours: COLOURS, customColour: true, logoPositions: ['HEADER_RIGHT', 'HEADER_LEFT'], fields: [...ALL],
      staffFields: [...STAFF], looks: ['CLASSIC', 'MODERN_UPRIGHT', 'MODERN_SIDEWAYS'],
    },
    ...over,
  }
}

function box(label: string) {
  return within(screen.getByRole('group', { name: 'Details' })).getByLabelText(label)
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

describe('ID card design (2026-11-30)', () => {
  it('never changed: Classic navy, logo top right, every detail, front only; the preview on a picked student', async () => {
    renderPage()
    expect(await screen.findByText('Never changed: the default design, Classic navy.')).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'Student cards' })).toHaveAttribute('aria-selected', 'true')
    expect(screen.getByRole('radio', { name: /^Classic/ })).toHaveAttribute('aria-checked', 'true')
    expect(screen.getByRole('radio', { name: 'Navy' })).toHaveAttribute('aria-checked', 'true')
    expect(screen.getByLabelText('Top right')).toBeChecked()
    for (const label of ['Class & section', 'Roll number', 'Blood group', 'Valid till']) expect(box(label)).toBeChecked()
    // Classic prints on the front only.
    expect(screen.getByRole('checkbox', { name: /Print the back side/ })).toBeDisabled()
    expect(screen.getByText('Classic prints the front only.')).toBeInTheDocument()
    expect(await screen.findByRole('img', { name: 'Student ID card, front' })).toBeInTheDocument()
    expect(api.previewIdCardDesign).toHaveBeenCalledWith(DEFAULT, { kind: 'STUDENT', id: undefined, side: 'FRONT' })
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()
  })

  it('Modern upright in maroon with the back side: the preview shows both sides, and Save stores it', async () => {
    const user = userEvent.setup()
    vi.mocked(api.saveIdCardDesign).mockResolvedValue(view({
      brandColour: '#7A1F2B', look: 'MODERN_UPRIGHT', back: true, isDefault: false,
      changedByName: 'Swati Office', changedAt: '2026-11-30T10:45:00Z',
    }))
    renderPage()
    await user.click(await screen.findByRole('radio', { name: /^Modern upright/ }))
    await user.click(screen.getByRole('radio', { name: 'Maroon' }))
    await user.click(screen.getByRole('checkbox', { name: /Print the back side/ }))
    const chosen = { ...DEFAULT, brandColour: '#7A1F2B', look: 'MODERN_UPRIGHT', back: true }
    await waitFor(() => expect(api.previewIdCardDesign).toHaveBeenCalledWith(chosen, { kind: 'STUDENT', id: undefined, side: 'BACK' }))
    expect(await screen.findByRole('img', { name: 'Student ID card, back' })).toBeInTheDocument()
    expect(screen.getByText('Not saved yet: only this preview has changed.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(api.saveIdCardDesign).toHaveBeenCalledWith(chosen)
    expect(await screen.findByText(/^Last changed by Swati Office on /)).toBeInTheDocument()
  }, 20_000)

  it('choosing Classic again turns the back side off', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue(view({ look: 'MODERN_SIDEWAYS', back: true, isDefault: false }))
    renderPage()
    expect(await screen.findByRole('checkbox', { name: /Print the back side/ })).toBeChecked()
    await user.click(screen.getByRole('radio', { name: /^Classic/ }))
    expect(screen.getByRole('checkbox', { name: /Print the back side/ })).not.toBeChecked()
    expect(screen.getByRole('checkbox', { name: /Print the back side/ })).toBeDisabled()
  })

  it('staff cards have their own tab: their own look, colour and details, and a QR code on the back', async () => {
    const user = userEvent.setup()
    vi.mocked(api.saveIdCardDesign).mockResolvedValue(view({ isDefault: false }))
    renderPage()
    await user.click(await screen.findByRole('tab', { name: 'Staff cards' }))
    expect(within(screen.getByRole('group', { name: 'Details' })).getAllByRole('checkbox')).toHaveLength(5)
    expect(screen.getByText(/Personal phone, home address, date of birth, salary and Aadhaar never are/)).toBeInTheDocument()
    await user.click(screen.getByRole('radio', { name: /^Modern sideways/ }))
    await user.click(screen.getByRole('radio', { name: 'Green' }))
    await user.click(screen.getByLabelText('Top left'))
    expect(screen.getByText(/the staff member's QR code/)).toBeInTheDocument()
    await user.click(screen.getByRole('checkbox', { name: /Print the back side/ }))
    await user.click(box('Department or subject'))

    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(api.saveIdCardDesign).toHaveBeenCalledWith({
      ...DEFAULT, staffLook: 'MODERN_SIDEWAYS', staffBrandColour: '#1E6B3A', staffLogoPosition: 'HEADER_LEFT',
      staffBack: true, staffFields: ['EMPLOYEE_ID', 'BLOOD_GROUP', 'JOINING_DATE', 'VALID_TILL'],
    })
  }, 20_000)

  it('student cards never mention a QR code on their back', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('radio', { name: /^Modern upright/ }))
    expect(screen.getByText("The school's return address and a signature line.")).toBeInTheDocument()
    expect(screen.queryByText(/QR/)).not.toBeInTheDocument()
  })

  it('Try print makes one sample card in the choices on screen, saving nothing', async () => {
    const user = userEvent.setup()
    const pdf = new Blob(['%PDF'])
    vi.mocked(api.tryPrintIdCardDesign).mockResolvedValue(pdf)
    renderPage()
    await user.click(await screen.findByRole('radio', { name: /^Modern upright/ }))
    await user.click(screen.getByRole('button', { name: 'Try print' }))
    expect(api.tryPrintIdCardDesign).toHaveBeenCalledWith({ ...DEFAULT, look: 'MODERN_UPRIGHT' }, 'STUDENT')
    await waitFor(() => expect(printPdf).toHaveBeenCalledWith(pdf))
    expect(api.saveIdCardDesign).not.toHaveBeenCalled()
  })

  it('too light a colour: says why, no preview of it, and no saving', async () => {
    const user = userEvent.setup()
    renderPage()
    const code = await screen.findByLabelText('Colour code')
    await user.clear(code)
    await user.type(code, '#FFEB3B')
    expect(await screen.findByText(/This colour is too light/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()
    await new Promise((r) => setTimeout(r, 500))
    expect(api.previewIdCardDesign).not.toHaveBeenCalledWith(expect.objectContaining({ brandColour: '#FFEB3B' }), expect.anything())
  }, 20_000)

  it('every detail unticked: says one must stay', async () => {
    const user = userEvent.setup()
    renderPage()
    await screen.findByRole('group', { name: 'Details' })
    for (const label of ['Class & section', 'Roll number', 'Blood group', 'Valid till']) await user.click(box(label))
    expect(screen.getByText('Keep at least one detail on the card.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()
  }, 20_000)

  it('the staff preview is on a staff member chosen by name', async () => {
    const user = userEvent.setup()
    vi.mocked(staffApi.fetchStaff).mockResolvedValue({
      content: [{ id: 'sf-3', fullName: 'Lakshmi Narayanan', designation: 'Senior Teacher' }],
      page: 0, size: 6, totalElements: 1, totalPages: 1, first: true, last: true,
    } as never)
    renderPage()
    await user.click(await screen.findByRole('tab', { name: 'Staff cards' }))
    await user.type(screen.getByLabelText('Preview with a staff member'), 'Laks')
    await user.click(await screen.findByRole('button', { name: /Lakshmi Narayanan/ }))
    await waitFor(() => expect(api.previewIdCardDesign).toHaveBeenLastCalledWith(expect.anything(), { kind: 'STAFF', id: 'sf-3', side: 'FRONT' }))
    expect(await screen.findByRole('img', { name: 'Staff ID card, front, for Lakshmi Narayanan' })).toBeInTheDocument()
  }, 20_000)

  it('the student preview is on any student, searched by name', async () => {
    const user = userEvent.setup()
    vi.mocked(studentsApi.fetchStudents).mockResolvedValue({
      content: [{ id: 'st-9', fullName: 'Venkata Lakshminarasimha', className: 'Grade 5', sectionName: 'A' }],
      page: 0, size: 6, totalElements: 1, totalPages: 1, first: true, last: true,
    } as never)
    renderPage()
    await user.type(await screen.findByLabelText('Preview with a student'), 'Venk')
    await user.click(await screen.findByRole('button', { name: /Venkata Lakshminarasimha/ }))
    await waitFor(() => expect(api.previewIdCardDesign).toHaveBeenLastCalledWith(expect.anything(), { kind: 'STUDENT', id: 'st-9', side: 'FRONT' }))
  }, 20_000)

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

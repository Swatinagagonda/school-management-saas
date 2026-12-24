import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useParams } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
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
const auth = vi.hoisted(() => ({ can: (): boolean => true }))
vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => auth }))
vi.mock('@/api/endpoints/idCardDesign', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/idCardDesign')>()),
  fetchIdCardDesign: vi.fn(),
  saveIdCardDesign: vi.fn(),
  resetIdCardDesign: vi.fn(),
  previewIdCardDesign: vi.fn(),
  tryPrintIdCardDesign: vi.fn(),
  uploadIdCardPicture: vi.fn(),
  removeIdCardPicture: vi.fn(),
  fetchIdCardStyles: vi.fn(),
  removeIdCardBackPicture: vi.fn(),
  uploadIdCardBackPicture: vi.fn(),
  createIdCardStyle: vi.fn(),
  fetchDesignerStart: vi.fn(),
  fetchDesignerTemplates: vi.fn(),
  fetchDesignerStartPreview: vi.fn(),
  changeIdCardStyle: vi.fn(),
  deleteIdCardStyle: vi.fn(),
  makeIdCardStyleDefault: vi.fn(),
  tryPrintIdCardStyle: vi.fn(),
  makeIdCardLookDefault: vi.fn(),
}))
vi.mock('@/api/client', async (original) => ({
  ...(await original<typeof import('@/api/client')>()),
  fetchImageDataUrl: vi.fn(async () => 'data:image/png;base64,BBBB'),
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
  // Layer 2 (2026-12-03): a square photo and normal text unless chosen.
  photoShape: 'SQUARE', staffPhotoShape: 'SQUARE', textSize: 'NORMAL', staffTextSize: 'NORMAL',
  // 2026-12-06: the school name beside the logo unless chosen.
  schoolName: 'BESIDE', staffSchoolName: 'BESIDE',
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
  vi.mocked(api.fetchIdCardStyles).mockResolvedValue([])
})

describe('ID card design, Layer 1 (2026-12-03): Default, Make default, Try print, my own picture', () => {
  it('the look that prints has a Default badge; Make default on another saves just that look and says so', async () => {
    const user = userEvent.setup()
    vi.mocked(api.makeIdCardLookDefault).mockResolvedValue(view({ look: 'MODERN_UPRIGHT', isDefault: false }))
    renderPage()
    const classic = await screen.findByRole('radio', { name: /^Classic/ })
    expect(within(classic).getByText('Default')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Make Classic the default' })).toBeNull()
    await user.click(screen.getByRole('button', { name: 'Make Modern upright the default' }))
    await waitFor(() => expect(api.makeIdCardLookDefault).toHaveBeenCalledWith('STUDENT', 'MODERN_UPRIGHT'))
    expect(toast.success).toHaveBeenCalledWith('Modern upright now prints on student cards.')
  })

  it('Try print on a look makes one sample card in that look, saving nothing', async () => {
    const user = userEvent.setup()
    vi.mocked(api.tryPrintIdCardDesign).mockResolvedValue(new Blob(['%PDF']))
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Try print Modern sideways' }))
    await waitFor(() => expect(api.tryPrintIdCardDesign).toHaveBeenCalledWith(
      expect.objectContaining({ look: 'MODERN_SIDEWAYS' }), 'STUDENT'))
    expect(printPdf).toHaveBeenCalled()
    expect(api.saveIdCardDesign).not.toHaveBeenCalled()
  })

  it('My own picture is a look only once a picture is uploaded; a wrong kind of file is refused before sending', async () => {
    const user = userEvent.setup({ applyAccept: false })
    vi.mocked(api.uploadIdCardPicture).mockResolvedValue(view({ studentPictureUrl: '/settings/id-card-design/picture/STUDENT?v=1' }))
    renderPage()
    await screen.findByRole('radio', { name: /^Classic/ })
    expect(screen.queryByRole('radio', { name: /^My own picture/ })).toBeNull()
    // The pictures sit in their own section, closed at first (2026-12-06).
    await user.click(screen.getByRole('button', { name: /^Your pictures/ }))

    await user.upload(screen.getByLabelText('Upload your student card picture'), new File(['gif'], 'card.gif', { type: 'image/gif' }))
    expect(screen.getByText('The card picture must be a PNG or JPEG.')).toBeInTheDocument()
    expect(api.uploadIdCardPicture).not.toHaveBeenCalled()

    const picture = new File(['png'], 'card.png', { type: 'image/png' })
    await user.upload(screen.getByLabelText('Upload your student card picture'), picture)
    await waitFor(() => expect(api.uploadIdCardPicture).toHaveBeenCalledWith('STUDENT', picture))
    expect(await screen.findByRole('radio', { name: /^My own picture/ })).toBeInTheDocument()
  })

  it('Remove takes the picture away after asking; staff cards have their own', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue(view({ studentPictureUrl: '/settings/id-card-design/picture/STUDENT?v=1' }))
    vi.mocked(api.removeIdCardPicture).mockResolvedValue(view())
    renderPage()
    await user.click(await screen.findByRole('button', { name: /^Your pictures/ }))
    expect(await screen.findByAltText('Your student card picture')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Remove' }))
    await waitFor(() => expect(api.removeIdCardPicture).toHaveBeenCalledWith('STUDENT'))

    await user.click(screen.getByRole('tab', { name: 'Staff cards' }))
    expect(screen.getByLabelText('Upload your staff card picture')).toBeInTheDocument()
  })
})

describe('ID card styles, step 2 (2026-12-03): the design grid', () => {
  const PRIZE = { id: 'st-1', kind: 'STUDENT' as const, name: 'Prize day', options: { orientation: 'SIDEWAYS' as const } }

  it('Copy and edit saves a copy of the look on screen, named so it does not clash', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...PRIZE, name: 'Modern upright copy' }])
    vi.mocked(api.createIdCardStyle).mockResolvedValue({ ...PRIZE, name: 'Modern upright copy 2' })
    renderPage()
    await screen.findByText('Modern upright copy')
    await user.click(screen.getByRole('button', { name: 'Copy and edit Modern upright' }))
    await waitFor(() => expect(api.createIdCardStyle).toHaveBeenCalledWith('STUDENT', 'Modern upright copy 2',
      expect.objectContaining({ orientation: 'UPRIGHT', mainColour: '#0D2B54', details: [...ALL], logoPosition: 'RIGHT' })))
    expect(toast.success).toHaveBeenCalledWith(expect.stringContaining('Saved as "Modern upright copy 2"'))
  })

  // Owner, 2026-12-11 ("ok all"): "Design by hand" starts the free designer from a design or a blank card.
  it('Design by hand: a blank standing card is fetched and saved as a new style holding that layout', async () => {
    const user = userEvent.setup()
    const blank = { widthMm: 53.98, heightMm: 85.6, cornerMm: 3, background: '#FFFFFF', font: 'NOTO_SANS', front: [], back: null }
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([])
    vi.mocked(api.fetchDesignerStart).mockResolvedValue(blank as never)
    vi.mocked(api.createIdCardStyle).mockResolvedValue({ ...PRIZE, name: 'Student card by hand' })
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Design by hand' }))
    const choices = screen.getByRole('list', { name: 'Start from' })
    expect(within(choices).queryByText('My own picture')).not.toBeInTheDocument()
    await user.click(within(choices).getByText('Blank, standing'))
    await waitFor(() => expect(api.fetchDesignerStart).toHaveBeenCalledWith('STUDENT', 'BLANK_UPRIGHT'))
    await waitFor(() => expect(api.createIdCardStyle).toHaveBeenCalled())
    const [kind, name, options] = vi.mocked(api.createIdCardStyle).mock.calls[0]!
    expect(kind).toBe('STUDENT')
    expect(name).toMatch(/^Student card by hand/)
    expect(options.layout).toEqual(blank)
  })

  // Owner, 2026-12-11: "keep some 20 templates". A gallery of pictures; one tap starts the designer from it.
  it('Design by hand shows the templates as pictures; picking one starts a style from it', async () => {
    const user = userEvent.setup()
    const tmpl = { widthMm: 53.98, heightMm: 85.6, cornerMm: 3, background: '#FFFFFF', font: 'NOTO_SANS', front: [], back: null }
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([])
    vi.mocked(api.fetchDesignerTemplates).mockResolvedValue([
      { id: 'T01', name: 'Top colour band', sideways: false }, { id: 'T13', name: 'Left colour panel', sideways: true },
    ])
    vi.mocked(api.fetchDesignerStartPreview).mockResolvedValue('data:image/png;base64,AAAA')
    vi.mocked(api.fetchDesignerStart).mockResolvedValue(tmpl as never)
    vi.mocked(api.createIdCardStyle).mockResolvedValue({ ...PRIZE, name: 'Student card by hand' })
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Design by hand' }))
    const gallery = await screen.findByRole('list', { name: 'Templates' })
    await waitFor(() => expect(gallery.querySelectorAll('img')).toHaveLength(2))
    expect(api.fetchDesignerStartPreview).toHaveBeenCalledWith('STUDENT', 'T13')
    await user.click(within(gallery).getByRole('listitem', { name: 'Use the template Left colour panel' }))
    await waitFor(() => expect(api.fetchDesignerStart).toHaveBeenCalledWith('STUDENT', 'T13'))
    await waitFor(() => expect(vi.mocked(api.createIdCardStyle).mock.calls[0]![2].layout).toEqual(tmpl))
  })

  it('a saved style that prints has the Default badge, and then no ready-made look does', async () => {
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue(view({ studentStyle: 'st-1' }))
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([PRIZE])
    renderPage()
    const list = await screen.findByRole('list', { name: 'Your card styles' })
    expect(within(list).getByText('Default')).toBeInTheDocument()
    expect(within(screen.getByRole('radio', { name: /^Classic/ })).queryByText('Default')).toBeNull()
    expect(screen.queryByRole('button', { name: 'Make Prize day the default' })).toBeNull()
  })

  // Owner, 2026-12-11: with your own style printing, the ready-made options are hidden; touching them switched designs.
  it('your own style prints: no ready-made look is picked, its options and Save are hidden, and the page says how to change it', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue(view({ studentStyle: 'st-1' }))
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([PRIZE])
    renderPage()
    expect(await screen.findByText(/"Prize day" prints on student cards/)).toBeInTheDocument()
    expect(screen.getByRole('radio', { name: /^Classic/ })).toHaveAttribute('aria-checked', 'false')
    expect(screen.queryByRole('radiogroup', { name: 'Colour' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Save' })).not.toBeInTheDocument()
    // Clicking a ready-made design does not switch the screen to it.
    await user.click(screen.getByRole('radio', { name: /^Modern upright/ }))
    expect(screen.getByRole('radio', { name: /^Modern upright/ })).toHaveAttribute('aria-checked', 'false')
    expect(screen.queryByRole('radiogroup', { name: 'Colour' })).not.toBeInTheDocument()
  })

  it('a saved style: Try print, Make default, Rename and Delete', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([PRIZE])
    vi.mocked(api.tryPrintIdCardStyle).mockResolvedValue(new Blob(['%PDF']))
    vi.mocked(api.makeIdCardStyleDefault).mockResolvedValue(view({ studentStyle: 'st-1' }))
    vi.mocked(api.changeIdCardStyle).mockResolvedValue({ ...PRIZE, name: 'Prize night' })
    vi.mocked(api.deleteIdCardStyle).mockResolvedValue()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Try print Prize day' }))
    await waitFor(() => expect(api.tryPrintIdCardStyle).toHaveBeenCalledWith('st-1'))
    expect(printPdf).toHaveBeenCalled()

    await user.click(screen.getByRole('button', { name: 'Make Prize day the default' }))
    await waitFor(() => expect(api.makeIdCardStyleDefault).toHaveBeenCalledWith('st-1'))
    expect(toast.success).toHaveBeenCalledWith('"Prize day" now prints on student cards.')
  })

  it('Rename keeps the options; Delete asks first', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([PRIZE])
    vi.mocked(api.changeIdCardStyle).mockResolvedValue({ ...PRIZE, name: 'Prize night' })
    vi.mocked(api.deleteIdCardStyle).mockResolvedValue()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Rename Prize day' }))
    const box = screen.getByLabelText('New name for Prize day')
    await user.clear(box)
    await user.type(box, 'Prize night')
    await user.click(within(box.closest('form') as HTMLElement).getByRole('button', { name: 'Save' }))
    await waitFor(() => expect(api.changeIdCardStyle).toHaveBeenCalledWith('st-1', 'Prize night', PRIZE.options))

    await user.click(screen.getByRole('button', { name: 'Delete Prize day' }))
    await waitFor(() => expect(api.deleteIdCardStyle).toHaveBeenCalledWith('st-1'))
  })
})

describe('ID card design, Layer 2 (2026-12-03): photo shape and text size', () => {
  // Hidden for Classic, not greyed out (owner, 2026-12-11).
  it('hidden for Classic, with the reason; on a Modern look, Round and Large are saved for this kind only', async () => {
    const user = userEvent.setup()
    vi.mocked(api.saveIdCardDesign).mockResolvedValue(view())
    renderPage()
    expect(await screen.findByText(/Classic keeps its own photo and text\. Choose a Modern design above/)).toBeInTheDocument()
    expect(screen.queryByRole('radio', { name: 'Round' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('radio', { name: /^Modern upright/ }))
    expect(screen.getByRole('radio', { name: 'Round' })).toBeEnabled()
    expect(screen.getByRole('radio', { name: 'Square' })).toHaveAttribute('aria-checked', 'true')
    await user.click(screen.getByRole('radio', { name: 'Round' }))
    await user.click(screen.getByRole('radio', { name: 'Large' }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    await waitFor(() => expect(api.saveIdCardDesign).toHaveBeenCalledWith(expect.objectContaining({
      look: 'MODERN_UPRIGHT', photoShape: 'ROUND', textSize: 'LARGE', staffPhotoShape: 'SQUARE', staffTextSize: 'NORMAL',
    })))
  })

  it('the preview is asked for again with the new shape', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue(view({ look: 'MODERN_UPRIGHT' }))
    renderPage()
    await user.click(await screen.findByRole('radio', { name: 'Round' }))
    await waitFor(() => expect(api.previewIdCardDesign).toHaveBeenCalledWith(
      expect.objectContaining({ photoShape: 'ROUND' }), expect.anything()))
  })
})

describe('ID card design (2026-11-30)', () => {
  it('never changed: Classic navy, logo top right, every detail, front only; the preview on a picked student', async () => {
    renderPage()
    expect(await screen.findByText('Never changed: the default design, Classic navy.')).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'Student cards' })).toHaveAttribute('aria-selected', 'true')
    expect(screen.getByRole('radio', { name: /^Classic/ })).toHaveAttribute('aria-checked', 'true')
    expect(screen.getByRole('radio', { name: 'Navy' })).toHaveAttribute('aria-checked', 'true')
    expect(screen.getByLabelText('Top right')).toBeChecked()
    for (const label of ['Class and section', 'Roll number', 'Blood group', 'Valid till']) expect(box(label)).toBeChecked()
    // Classic prints on the front only.
    expect(screen.queryByRole('checkbox', { name: /Print the back side/ })).not.toBeInTheDocument()
    expect(screen.getByText(/Classic prints the front only\. Choose a Modern design above/)).toBeInTheDocument()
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
    // Classic: the box is gone (owner, 2026-12-11), and back on a Modern look it is off.
    expect(screen.queryByRole('checkbox', { name: /Print the back side/ })).not.toBeInTheDocument()
    await user.click(screen.getByRole('radio', { name: /^Modern sideways/ }))
    expect(screen.getByRole('checkbox', { name: /Print the back side/ })).not.toBeChecked()
  })

  it('staff cards have their own tab: their own look, colour and details, and a QR code on the back', async () => {
    const user = userEvent.setup()
    vi.mocked(api.saveIdCardDesign).mockResolvedValue(view({ isDefault: false }))
    renderPage()
    await user.click(await screen.findByRole('tab', { name: 'Staff cards' }))
    expect(within(screen.getByRole('group', { name: 'Details' })).getAllByRole('checkbox')).toHaveLength(5)
    // Since 2026-12-06 phone, address and date of birth are choices (off at first); salary and Aadhaar never are.
    expect(screen.getByText(/Never salary or Aadhaar/)).toBeInTheDocument()
    await user.click(screen.getByRole('radio', { name: /^Modern sideways/ }))
    await user.click(screen.getByRole('radio', { name: 'Green' }))
    await user.click(screen.getByLabelText('Top left'))
    expect(screen.getByText(/the staff member's QR code/)).toBeInTheDocument()
    await user.click(screen.getByRole('checkbox', { name: /Print the back side/ }))
    await user.click(box('Department'))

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
    for (const label of ['Class and section', 'Roll number', 'Blood group', 'Valid till']) await user.click(box(label))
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

describe('ID card design, easy flow step 7 (2026-12-06): clicking a design card', () => {
  const PRIZE = { id: 'st-1', kind: 'STUDENT' as const, name: 'Prize day', options: { orientation: 'SIDEWAYS' as const } }

  function EditorStandIn() {
    const { id } = useParams()
    return <p>Editor for {id}</p>
  }

  function renderWithEditor() {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    return render(
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/id-cards/design']}>
          <Routes>
            <Route path="/id-cards/design" element={<IdCardDesignPage />} />
            <Route path="/id-cards/design/styles/:id" element={<EditorStandIn />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    )
  }

  it("clicking a saved style's card opens it in the editor", async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([PRIZE])
    renderWithEditor()
    await user.click(await screen.findByTestId('style-card-st-1'))
    expect(await screen.findByText('Editor for st-1')).toBeInTheDocument()
  })

  it('Try print, Make default, Rename and Delete on a saved style do only their own job, not open the editor', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([PRIZE])
    vi.mocked(api.tryPrintIdCardStyle).mockResolvedValue(new Blob(['%PDF']))
    vi.mocked(api.makeIdCardStyleDefault).mockResolvedValue(view({ studentStyle: 'st-1' }))
    vi.mocked(api.deleteIdCardStyle).mockResolvedValue()
    renderWithEditor()
    await user.click(await screen.findByRole('button', { name: 'Try print Prize day' }))
    await waitFor(() => expect(api.tryPrintIdCardStyle).toHaveBeenCalledWith('st-1'))
    await user.click(screen.getByRole('button', { name: 'Make Prize day the default' }))
    await waitFor(() => expect(api.makeIdCardStyleDefault).toHaveBeenCalledWith('st-1'))
    await user.click(screen.getByRole('button', { name: 'Rename Prize day' }))
    await user.click(screen.getByLabelText('New name for Prize day'))
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    await user.click(screen.getByRole('button', { name: 'Delete Prize day' }))
    await waitFor(() => expect(api.deleteIdCardStyle).toHaveBeenCalledWith('st-1'))
    expect(screen.queryByText('Editor for st-1')).toBeNull()
  })

  it("keyboard: Tab to the style's name and press Enter to open the editor", async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([PRIZE])
    renderWithEditor()
    const open = await screen.findByRole('link', { name: 'Open Prize day in the editor' })
    open.focus()
    await user.keyboard('{Enter}')
    expect(await screen.findByText('Editor for st-1')).toBeInTheDocument()
  })

  it("clicking a ready-made design's card chooses it and shows it in the preview; its buttons do only their own job", async () => {
    const user = userEvent.setup()
    vi.mocked(api.tryPrintIdCardDesign).mockResolvedValue(new Blob(['%PDF']))
    renderWithEditor()
    const card = await screen.findByTestId('look-card-MODERN_SIDEWAYS')
    await user.click(card)
    expect(screen.getByRole('radio', { name: /^Modern sideways/ })).toHaveAttribute('aria-checked', 'true')
    await waitFor(() => expect(api.previewIdCardDesign).toHaveBeenLastCalledWith(
      expect.objectContaining({ look: 'MODERN_SIDEWAYS' }), expect.anything()))
    expect(screen.getByRole('heading', { name: 'Preview' }).closest('#id-card-preview')).not.toBeNull()

    await user.click(screen.getByRole('radio', { name: /^Classic/ }))
    await user.click(screen.getByRole('button', { name: 'Try print Modern upright' }))
    await waitFor(() => expect(api.tryPrintIdCardDesign).toHaveBeenCalled())
    expect(screen.getByRole('radio', { name: /^Classic/ })).toHaveAttribute('aria-checked', 'true')
    expect(screen.getByRole('radio', { name: /^Modern upright/ })).toHaveAttribute('aria-checked', 'false')
  })

  it('keyboard: a ready-made design is chosen with Enter on its card', async () => {
    const user = userEvent.setup()
    renderWithEditor()
    const radio = await screen.findByRole('radio', { name: /^Modern upright/ })
    radio.focus()
    await user.keyboard('{Enter}')
    expect(radio).toHaveAttribute('aria-checked', 'true')
  })
})

describe('ID card design, easy flow step 2 (2026-12-06): Copy and edit on a saved style', () => {
  const PRIZE = { id: 'st-1', kind: 'STUDENT' as const, name: 'Prize day', options: { orientation: 'SIDEWAYS' as const, mainColour: '#7A1F2B' } }

  function EditorStandIn() {
    const { id } = useParams()
    return <p>Editor for {id}</p>
  }

  function renderWithEditor() {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    return render(
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/id-cards/design']}>
          <Routes>
            <Route path="/id-cards/design" element={<IdCardDesignPage />} />
            <Route path="/id-cards/design/styles/:id" element={<EditorStandIn />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    )
  }

  it('one click saves a copy with the same kind and options under "X copy" and opens it in the editor', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([PRIZE])
    vi.mocked(api.createIdCardStyle).mockResolvedValue({ ...PRIZE, id: 'st-9', name: 'Prize day copy' })
    renderWithEditor()
    await user.click(await screen.findByRole('button', { name: 'Copy and edit Prize day' }))
    await waitFor(() => expect(api.createIdCardStyle).toHaveBeenCalledWith('STUDENT', 'Prize day copy', PRIZE.options))
    expect(await screen.findByText('Editor for st-9')).toBeInTheDocument()
    expect(toast.success).toHaveBeenCalledWith(expect.stringContaining('Saved as "Prize day copy"'))
  })

  it('takes the next free number; a copy of a copy is named from the original', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([
      PRIZE, { ...PRIZE, id: 'st-2', name: 'Prize day copy' }, { ...PRIZE, id: 'st-3', name: 'Prize day copy 2' },
      { ...PRIZE, id: 'st-4', name: 'Prize day copy 4' },
    ])
    vi.mocked(api.createIdCardStyle).mockResolvedValue({ ...PRIZE, id: 'st-9', name: 'Prize day copy 3' })
    renderWithEditor()
    await user.click(await screen.findByRole('button', { name: 'Copy and edit Prize day copy 2' }))
    await waitFor(() => expect(api.createIdCardStyle).toHaveBeenCalledWith('STUDENT', 'Prize day copy 3', PRIZE.options))
  })

  it('a staff style is copied as a staff style; student names do not count against it', async () => {
    const user = userEvent.setup()
    const GALA = { id: 'sf-1', kind: 'STAFF' as const, name: 'Gala', options: { back: true } }
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([GALA, { ...PRIZE, id: 'st-5', name: 'Gala copy' }])
    vi.mocked(api.createIdCardStyle).mockResolvedValue({ ...GALA, id: 'sf-9', name: 'Gala copy' })
    renderWithEditor()
    await user.click(await screen.findByRole('tab', { name: 'Staff cards' }))
    await user.click(await screen.findByRole('button', { name: 'Copy and edit Gala' }))
    await waitFor(() => expect(api.createIdCardStyle).toHaveBeenCalledWith('STAFF', 'Gala copy', GALA.options))
  })

  it('at 20 styles (student and staff together) it says so and creates nothing', async () => {
    const user = userEvent.setup()
    const many = Array.from({ length: 20 }, (_, i) => ({
      ...PRIZE, id: `st-${i}`, kind: (i < 12 ? 'STUDENT' : 'STAFF') as 'STUDENT' | 'STAFF', name: `Style ${i}`,
    }))
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue(many)
    renderWithEditor()
    await user.click(await screen.findByRole('button', { name: 'Copy and edit Style 0' }))
    expect(screen.getByText('A school can keep up to 20 card styles. Delete one you no longer use, then try again.'))
      .toBeInTheDocument()
    expect(api.createIdCardStyle).not.toHaveBeenCalled()
    expect(screen.queryByText(/Editor for/)).toBeNull()
  })

  it('if the server refuses (another person filled the last place), its message shows and nothing opens', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([PRIZE])
    vi.mocked(api.createIdCardStyle).mockRejectedValue(new ApiError(422, 'BUSINESS_RULE' as never,
      'A school can keep up to 20 card styles. Delete one you no longer use, then try again.'))
    renderWithEditor()
    await user.click(await screen.findByRole('button', { name: 'Copy and edit Prize day' }))
    expect(await screen.findByText(/A school can keep up to 20 card styles/)).toBeInTheDocument()
    expect(screen.queryByText(/Editor for/)).toBeNull()
  })
})

describe('ID card design, easy flow step 8 (2026-12-06): New style starts well', () => {
  function EditorStandIn() {
    const { id } = useParams()
    return <p>Editor for {id}</p>
  }

  function renderWithEditor() {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    return render(
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/id-cards/design']}>
          <Routes>
            <Route path="/id-cards/design" element={<IdCardDesignPage />} />
            <Route path="/id-cards/design/styles/:id" element={<EditorStandIn />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    )
  }

  const made = { id: 'st-new', kind: 'STUDENT' as const, name: 'New student style', options: {} }

  it("starts in the school's own colour (with its theme's colours), upright, a round photo, today's details, the back on", async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue(view({ brandColour: '#7A1F2B', fields: ['CLASS_SECTION', 'BLOOD_GROUP'] }))
    vi.mocked(api.createIdCardStyle).mockResolvedValue(made)
    renderWithEditor()
    expect(await screen.findByText(/No card styles yet/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'New student style' }))
    await waitFor(() => expect(api.createIdCardStyle).toHaveBeenCalledWith('STUDENT', 'New student style', {
      orientation: 'UPRIGHT', mainColour: '#7A1F2B', secondColour: '#F3C9A5', textColour: '#2A0E12', backgroundColour: '#FFF8F3',
      background: 'PLAIN', font: 'NOTO_SANS', details: ['CLASS_SECTION', 'BLOOD_GROUP'], photoShape: 'ROUND',
      back: true, backDetails: ['RETURN_ADDRESS', 'PHONE', 'RULES', 'SIGNATURE_LINE'],
    }))
    expect(await screen.findByText('Editor for st-new')).toBeInTheDocument()
  })

  it('a colour that is not one of the themes gets the usual gold and dark text on white; the name takes the next number', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue(view({ brandColour: '#1E6B3A' }))
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...made, id: 'st-1' }])
    vi.mocked(api.createIdCardStyle).mockResolvedValue({ ...made, name: 'New student style 2' })
    renderWithEditor()
    await user.click(await screen.findByRole('button', { name: 'New student style' }))
    await waitFor(() => expect(api.createIdCardStyle).toHaveBeenCalledWith('STUDENT', 'New student style 2', expect.objectContaining({
      mainColour: '#1E6B3A', secondColour: '#F2B705', textColour: '#111827', backgroundColour: '#FFFFFF' })))
  })

  it("a staff style: the staff cards' own colour, the staff details, named for staff", async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue(view({ brandColour: '#7A1F2B', staffBrandColour: '#0F5E63' }))
    vi.mocked(api.createIdCardStyle).mockResolvedValue({ ...made, kind: 'STAFF', name: 'New staff style' })
    renderWithEditor()
    await user.click(await screen.findByRole('tab', { name: 'Staff cards' }))
    await user.click(await screen.findByRole('button', { name: 'New staff style' }))
    await waitFor(() => expect(api.createIdCardStyle).toHaveBeenCalledWith('STAFF', 'New staff style', expect.objectContaining({
      mainColour: '#0F5E63', secondColour: '#9ED9D5', details: [...STAFF], photoShape: 'ROUND', back: true })))
  })

  it('a school colour too light for white writing falls back to navy', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue(view({ brandColour: '#FFEE99' }))
    vi.mocked(api.createIdCardStyle).mockResolvedValue(made)
    renderWithEditor()
    await user.click(await screen.findByRole('button', { name: 'New student style' }))
    await waitFor(() => expect(api.createIdCardStyle).toHaveBeenCalledWith('STUDENT', 'New student style',
      expect.objectContaining({ mainColour: '#0D2B54', secondColour: '#F2B705' })))
  })

  it('at 20 styles it says so and creates nothing', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue(Array.from({ length: 20 }, (_, i) => ({ ...made, id: `st-${i}`, name: `S ${i}` })))
    renderWithEditor()
    await user.click(await screen.findByRole('button', { name: 'New student style' }))
    expect(screen.getByText(/A school can keep up to 20 card styles/)).toBeInTheDocument()
    expect(api.createIdCardStyle).not.toHaveBeenCalled()
  })

  it('Copy and edit still copies the design exactly, keeping its layout: the new defaults are only for New style', async () => {
    const user = userEvent.setup()
    vi.mocked(api.createIdCardStyle).mockResolvedValue(made)
    renderWithEditor()
    await user.click(await screen.findByRole('button', { name: 'Copy and edit Classic' }))
    await waitFor(() => expect(api.createIdCardStyle).toHaveBeenCalledWith('STUDENT', 'Classic copy', {
      orientation: 'UPRIGHT', mainColour: '#0D2B54', background: 'PLAIN', details: [...ALL], photoShape: 'ROUNDED',
      logoPosition: 'RIGHT', back: false,
      // The copy keeps Classic's layout (owner, 2026-12-11, "ok a").
      base: 'CLASSIC', schoolName: 'BESIDE',
    }))
  })
})

describe('ID card design (2026-12-06): my own back picture', () => {
  it('upload a back picture apart from the front one; a wrong kind of file is refused before sending; remove asks first', async () => {
    const user = userEvent.setup({ applyAccept: false })
    vi.mocked(api.uploadIdCardBackPicture).mockResolvedValue(view({ studentBackPictureUrl: '/settings/id-card-design/back-picture/STUDENT?v=1' }))
    vi.mocked(api.removeIdCardBackPicture).mockResolvedValue(view())
    renderPage()
    await user.click(await screen.findByRole('button', { name: /^Your pictures/ }))
    const input = await screen.findByLabelText('Upload your student back picture')
    expect(screen.getByText('Use my own back picture')).toBeInTheDocument()
    await user.upload(input, new File(['gif'], 'back.gif', { type: 'image/gif' }))
    expect(screen.getByText('The back picture must be a PNG or JPEG.')).toBeInTheDocument()
    expect(api.uploadIdCardBackPicture).not.toHaveBeenCalled()
    const picture = new File(['png'], 'back.png', { type: 'image/png' })
    await user.upload(input, picture)
    await waitFor(() => expect(api.uploadIdCardBackPicture).toHaveBeenCalledWith('STUDENT', picture))
    expect(api.uploadIdCardPicture).not.toHaveBeenCalled()
    await user.click(await screen.findByRole('button', { name: 'Remove your student back picture' }))
    await waitFor(() => expect(api.removeIdCardBackPicture).toHaveBeenCalledWith('STUDENT'))
  })
})

describe('ID card design (2026-12-06): a child’s further details', () => {
  it('offered unticked; at six, the rest wait; phones and addresses note', async () => {
    const user = userEvent.setup()
    const more = [...ALL, 'DATE_OF_BIRTH', 'ADMISSION_NUMBER', 'GENDER', 'PARENT_PHONE', 'HOME_ADDRESS', 'ACADEMIC_YEAR'] as const
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue(view({
      choices: { ...view().choices, fields: [...more] },
    }))
    renderPage()
    expect(await screen.findByText(/Phone numbers, email and addresses start off/)).toBeInTheDocument()
    expect(box('Date of birth')).not.toBeChecked()
    await user.click(box('Date of birth'))
    await user.click(box('Admission number'))
    expect(box('Home address')).toBeDisabled()
    expect(screen.getByText(/A card shows up to 6 details/)).toBeInTheDocument()
  })
})

describe('ID card design (2026-12-06): a style whose own picture was removed', () => {
  it('its card says Picture missing; a plain style does not; with the picture back, no badge', async () => {
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([
      { id: 'st-1', kind: 'STUDENT', name: 'On picture', options: { background: 'PICTURE' } },
      { id: 'st-2', kind: 'STUDENT', name: 'Back art', options: { back: true, backBackground: 'PICTURE' } },
      { id: 'st-3', kind: 'STUDENT', name: 'Plain one', options: {} },
    ])
    const first = renderPage()
    const list = await screen.findByRole('list', { name: 'Your card styles' })
    expect(within(list).getAllByText('Picture missing')).toHaveLength(2)
    expect(within(screen.getByTestId('style-card-st-3')).queryByText('Picture missing')).toBeNull()
    first.unmount()

    vi.mocked(api.fetchIdCardDesign).mockResolvedValue(view({ studentPictureUrl: '/p', studentBackPictureUrl: '/b' }))
    renderPage()
    await screen.findByRole('list', { name: 'Your card styles' })
    expect(screen.queryByText('Picture missing')).toBeNull()
  })
})

describe('ID card design (2026-12-06): one word per thing', () => {
  it('the designs are headed Design, never Look; Class and section, Department', async () => {
    renderPage()
    expect(await screen.findByRole('radiogroup', { name: 'Design' })).toBeInTheDocument()
    expect(screen.queryByRole('radiogroup', { name: 'Look' })).toBeNull()
    expect(screen.queryByText('Look')).toBeNull()
    expect(box('Class and section')).toBeInTheDocument()
    expect(screen.getByText(/No card styles yet/)).toBeInTheDocument()
  })
})

describe('ID card design (2026-12-06): an organised page', () => {
  it('sections in order, each closing to show what is chosen; details in groups with a counter; Save always in reach', async () => {
    const user = userEvent.setup()
    renderPage()
    await screen.findByRole('radio', { name: /^Classic/ })
    expect(screen.getAllByRole('region').map((r) => r.querySelector('button')?.firstChild?.textContent)).toEqual(
      ['Design', 'Colour and logo', 'Details', 'Photo and text', 'Back side', 'Your pictures'])
    expect(screen.getByRole('button', { name: /^Your pictures/ })).toHaveAttribute('aria-expanded', 'false')
    expect(screen.getByText(/4 of 6 chosen/)).toBeInTheDocument()
    expect(screen.getByText('Usual')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^Colour and logo/ }))
    expect(screen.getByRole('button', { name: /^Colour and logo/ })).toHaveTextContent('Navy · logo top right')
    await user.click(screen.getByRole('button', { name: /^Back side/ }))
    expect(screen.getByRole('button', { name: /^Back side/ })).toHaveTextContent('Front only')
    expect(screen.queryByText('Not saved yet')).toBeNull()
    await user.click(screen.getByRole('radio', { name: /^Modern upright/ }))
    expect(screen.getByText('Not saved yet')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save' })).toBeEnabled()
  })
})

describe('ID card design (2026-12-06): the page keeps its place after a change', () => {
  it('after uploading a staff picture, the Staff cards tab and the Your pictures section stay open', async () => {
    const user = userEvent.setup({ applyAccept: false })
    vi.mocked(api.uploadIdCardPicture).mockResolvedValue(view({ staffPictureUrl: '/settings/id-card-design/picture/STAFF?v=1' }))
    renderPage()
    await user.click(await screen.findByRole('tab', { name: 'Staff cards' }))
    await user.click(screen.getByRole('button', { name: /^Your pictures/ }))
    await user.upload(screen.getByLabelText('Upload your staff card picture'), new File(['png'], 'card.png', { type: 'image/png' }))
    await waitFor(() => expect(api.uploadIdCardPicture).toHaveBeenCalledWith('STAFF', expect.any(File)))
    expect(await screen.findByAltText('Your staff card picture')).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'Staff cards' })).toHaveAttribute('aria-selected', 'true')
    expect(screen.getByRole('button', { name: /^Your pictures/ })).toHaveAttribute('aria-expanded', 'true')
  })

  it('a section closed by the admin stays closed after a save; the student details groups are all there', async () => {
    const user = userEvent.setup()
    vi.mocked(api.saveIdCardDesign).mockResolvedValue(view({ look: 'MODERN_UPRIGHT' }))
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue(view({
      choices: { ...view().choices, fields: [...ALL, 'DATE_OF_BIRTH', 'FATHER_NAME'] },
    }))
    renderPage()
    expect(await screen.findByText("From the student's record")).toBeInTheDocument()
    expect(screen.getByText('Parents and contacts')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^Back side/ }))
    await user.click(screen.getByRole('radio', { name: /^Modern upright/ }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    await waitFor(() => expect(api.saveIdCardDesign).toHaveBeenCalled())
    await waitFor(() => expect(screen.getByRole('button', { name: /^Back side/ })).toHaveAttribute('aria-expanded', 'false'))
  })
})

describe('ID card design (2026-12-06): the school name on its own line', () => {
  it('for Modern upright only; chosen, it is saved for this kind of card', async () => {
    const user = userEvent.setup()
    vi.mocked(api.saveIdCardDesign).mockResolvedValue(view({ look: 'MODERN_UPRIGHT', schoolName: 'OWN_LINE' }))
    renderPage()
    expect(await screen.findByText(/For Modern upright/)).toBeInTheDocument()
    expect(screen.queryByRole('radiogroup', { name: 'School name' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('radio', { name: /^Modern upright/ }))
    const group = screen.getByRole('radiogroup', { name: 'School name' })
    await user.click(within(group).getByRole('radio', { name: 'On its own line, larger' }))
    await waitFor(() => expect(api.previewIdCardDesign).toHaveBeenLastCalledWith(
      expect.objectContaining({ look: 'MODERN_UPRIGHT', schoolName: 'OWN_LINE', staffSchoolName: 'BESIDE' }), expect.anything()))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    await waitFor(() => expect(api.saveIdCardDesign).toHaveBeenCalledWith(expect.objectContaining({ schoolName: 'OWN_LINE' })))
  })
})

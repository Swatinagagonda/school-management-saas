import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as api from '@/api/endpoints/idCardDesign'
import type { IdCardStyle } from '@/api/endpoints/idCardDesign'
import { IdCardStyleEditorPage } from './IdCardStyleEditorPage'

const toast = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
const confirmed = vi.hoisted(() => ({ answer: true, asked: 0, last: null as null | { title?: string; description?: string } }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => toast }))
vi.mock('@/components/ui/ConfirmProvider', () => ({
  useConfirm: () => (options: { title?: string; description?: string }) => {
    confirmed.asked++
    confirmed.last = options
    return Promise.resolve(confirmed.answer)
  },
}))
vi.mock('@/hooks/useDebounced', () => ({ useDebounced: <T,>(value: T) => value }))
vi.mock('@/api/endpoints/idCardDesign', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/idCardDesign')>()),
  fetchIdCardStyles: vi.fn(),
  fetchDesignerTemplates: vi.fn(() => Promise.resolve([{ id: 'T05', name: 'Corner shapes', sideways: false }])),
  fetchTemplateLayout: vi.fn(),
  fetchIdCardDesign: vi.fn(),
  previewIdCardStyle: vi.fn(),
  changeIdCardStyle: vi.fn(),
  createIdCardStyle: vi.fn(),
  saveIdCardStyleDraft: vi.fn(),
  discardIdCardStyleDraft: vi.fn(),
  uploadIdCardSignature: vi.fn(),
  saveAndUseIdCardStyle: vi.fn(),
  removeIdCardSignature: vi.fn(),
}))
// These pages load slowly on a busy machine: a roomier limit than the default 5 seconds.
vi.setConfig({ testTimeout: 20_000 })

const STYLE: IdCardStyle = {
  id: 'st-1', kind: 'STUDENT', name: 'Prize day',
  options: { orientation: 'UPRIGHT', mainColour: '#0D2B54', details: ['CLASS_SECTION', 'ROLL_NUMBER'], back: false },
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/id-cards/design/styles/st-1']}>
        <Routes>
          <Route path="/id-cards/design/styles/:id" element={<IdCardStyleEditorPage />} />
          <Route path="/id-cards/design" element={<p>Back on the Design page</p>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  confirmed.answer = true
  confirmed.asked = 0
  vi.mocked(api.fetchIdCardStyles).mockResolvedValue([STYLE])
  vi.mocked(api.fetchIdCardDesign).mockResolvedValue({
    choices: { fields: ['CLASS_SECTION', 'ROLL_NUMBER', 'BLOOD_GROUP', 'VALID_TILL'], staffFields: [] },
  } as never)
  vi.mocked(api.previewIdCardStyle).mockResolvedValue('data:image/png;base64,AAAA')
})

describe('ID card style editor, step 3 (2026-12-03)', () => {
  it('four sections of options and a live preview of the front; the back shows only when on', async () => {
    const user = userEvent.setup()
    renderPage()
    expect(await screen.findByRole('heading', { name: 'Edit "Prize day"' }, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getAllByRole('region').map((r) => r.querySelector('button')?.textContent))
      .toEqual(['Colours', 'Details', 'Photo and logo', 'Back side'])
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenCalledWith('STUDENT', STYLE.options, 'FRONT'))
    expect(await screen.findByAltText('Front of the sample card')).toBeInTheDocument()
    expect(screen.queryByAltText('Back of the sample card')).toBeNull()

    await user.click(screen.getByRole('button', { name: 'Back side', expanded: false }))
    await user.click(screen.getByLabelText(/Print the back side/))
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenCalledWith('STUDENT', expect.objectContaining({ back: true }), 'BACK'))
    expect(screen.getByText("The school's return address and a signature line.")).toBeInTheDocument()
  })

  it('Details: show or hide each, and set the order with the arrows; the preview follows', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Details', expanded: false }, { timeout: 5000 }))
    await user.click(screen.getByRole('button', { name: 'Move Roll number up' }))
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenLastCalledWith('STUDENT',
      expect.objectContaining({ details: ['ROLL_NUMBER', 'CLASS_SECTION'] }), 'FRONT'))
    await user.click(screen.getByLabelText('Blood group'))
    await user.click(screen.getByRole('radio', { name: 'Sideways' }))
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenLastCalledWith('STUDENT',
      expect.objectContaining({ details: ['ROLL_NUMBER', 'CLASS_SECTION', 'BLOOD_GROUP'], orientation: 'SIDEWAYS' }), 'FRONT'))
  })

  it('Save sends the name and options and goes back to the Design page', async () => {
    const user = userEvent.setup()
    vi.mocked(api.changeIdCardStyle).mockResolvedValue({ ...STYLE, name: 'Prize night' })
    renderPage()
    const name = await screen.findByLabelText('Name', {}, { timeout: 5000 })
    await user.clear(name)
    await user.type(name, 'Prize night')
    await user.click(screen.getByRole('button', { name: 'Photo and logo', expanded: false }))
    await user.click(screen.getByRole('radio', { name: 'Round' }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    await waitFor(() => expect(api.changeIdCardStyle).toHaveBeenCalledWith('st-1', 'Prize night',
      expect.objectContaining({ photoShape: 'ROUND' })))
    expect(await screen.findByText('Back on the Design page')).toBeInTheDocument()
  })

  /* Owner, 2026-12-12: "after editing keep draft option". */
  it('Save as draft keeps the changes on the server and stays; printing is not changed', async () => {
    const user = userEvent.setup()
    vi.mocked(api.saveIdCardStyleDraft).mockResolvedValue({ ...STYLE, draft: { name: 'Prize day', options: STYLE.options, savedAt: '2026-12-12T10:00:00Z' } })
    renderPage()
    const draftButton = await screen.findByRole('button', { name: 'Save as draft' }, { timeout: 5000 })
    expect(draftButton).toBeDisabled() // nothing changed yet
    await user.click(screen.getByRole('button', { name: 'Photo and logo', expanded: false }))
    await user.click(screen.getByRole('radio', { name: 'Round' }))
    await user.click(screen.getByRole('button', { name: 'Save as draft' }))
    await waitFor(() => expect(api.saveIdCardStyleDraft).toHaveBeenCalledWith('st-1', 'Prize day', expect.objectContaining({ photoShape: 'ROUND' })))
    expect(await screen.findByRole('status')).toHaveTextContent('Printing still uses the card as last saved')
    expect(api.changeIdCardStyle).not.toHaveBeenCalled()
    expect(api.saveAndUseIdCardStyle).not.toHaveBeenCalled()
    expect(screen.queryByText('Back on the Design page')).toBeNull()
    // Kept in the draft: leaving does not ask.
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    expect(confirmed.asked).toBe(0)
    expect(await screen.findByText('Back on the Design page')).toBeInTheDocument()
  })

  it('a card with a draft opens on the draft; Discard draft goes back to the card as saved', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE,
      draft: { name: 'Prize day new', options: { ...STYLE.options, photoShape: 'ROUND' }, savedAt: '2026-12-12T10:00:00Z' } }])
    vi.mocked(api.discardIdCardStyleDraft).mockResolvedValue(STYLE)
    renderPage()
    expect(await screen.findByLabelText('Name', {}, { timeout: 5000 })).toHaveValue('Prize day new')
    expect(screen.getByRole('status')).toHaveTextContent('Draft')
    expect(screen.getByRole('button', { name: 'Save' })).toBeEnabled() // the draft can be saved for real
    await user.click(screen.getByRole('button', { name: 'Discard draft' }))
    await waitFor(() => expect(api.discardIdCardStyleDraft).toHaveBeenCalledWith('st-1'))
    await waitFor(() => expect(screen.getByLabelText('Name')).toHaveValue('Prize day'))
    expect(screen.queryByRole('status')).toBeNull()
  })

  it('Cancel with unsaved changes asks first; saying no stays', async () => {
    const user = userEvent.setup()
    confirmed.answer = false
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Photo and logo', expanded: false }, { timeout: 5000 }))
    await user.click(within(screen.getByRole('radiogroup', { name: 'Logo' })).getByRole('radio', { name: 'Left' }))
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    expect(confirmed.asked).toBe(1)
    expect(screen.queryByText('Back on the Design page')).toBeNull()
    expect(within(screen.getByRole('radiogroup', { name: 'Logo' })).getByRole('radio', { name: 'Left' }))
      .toHaveAttribute('aria-checked', 'true')
  })
})

describe('ID card style editor, step 4: Colours (2026-12-03)', () => {
  it('text and background colours, a gradient and the font reach the preview; no own picture offered without one', async () => {
    const user = userEvent.setup()
    renderPage()
    const text = await screen.findByLabelText('Text colour', {}, { timeout: 5000 })
    fireEvent.change(text, { target: { value: '#ffffff' } })
    fireEvent.change(screen.getByLabelText('Background colour'), { target: { value: '#102030' } })
    expect(screen.queryByRole('radio', { name: 'My own picture' })).toBeNull()
    await user.click(screen.getByRole('radio', { name: 'Gradient' }))
    await user.click(screen.getByRole('radio', { name: 'Noto Serif' }))
    expect(screen.getByText('Both write English, Kannada and Hindi names.')).toBeInTheDocument()
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenLastCalledWith('STUDENT', expect.objectContaining({
      textColour: '#FFFFFF', backgroundColour: '#102030', background: 'GRADIENT', font: 'NOTO_SERIF' }), 'FRONT'))
  })

  it('offers the own picture when the school has uploaded one for this kind of card', async () => {
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue({
      studentPictureUrl: '/pic', choices: { fields: ['CLASS_SECTION'], staffFields: [] },
    } as never)
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('radio', { name: 'My own picture' }, { timeout: 5000 }))
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenLastCalledWith('STUDENT',
      expect.objectContaining({ background: 'PICTURE' }), 'FRONT'))
  })

  it('an unreadable text colour shows the reason in place of the preview', async () => {
    vi.mocked(api.previewIdCardStyle).mockRejectedValue(
      new ApiError(400, 'BUSINESS_RULE' as never, 'The text colour would be hard to read on this background. Choose a darker or lighter one.'))
    renderPage()
    expect(await screen.findByText(/hard to read on this background/, {}, { timeout: 5000 })).toBeInTheDocument()
  })
})

describe('ID card style editor, step 5: Details (2026-12-03)', () => {
  it('up to three own lines, corners and border reach the preview', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Details', expanded: false }, { timeout: 5000 }))
    expect(screen.getAllByRole('textbox', { name: /Own line/ })).toHaveLength(3)
    await user.type(screen.getByRole('textbox', { name: 'Own line 1' }), 'Learn, lead, serve')
    await user.type(screen.getByRole('textbox', { name: 'Own line 2' }), 'Call 080 2345 6789')
    await user.click(screen.getByRole('radio', { name: 'Square' }))
    await user.click(screen.getByRole('radio', { name: 'Thick' }))
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenLastCalledWith('STUDENT', expect.objectContaining({
      customLines: ['Learn, lead, serve', 'Call 080 2345 6789'], corners: 'SQUARE', border: 'THICK' }), 'FRONT'))
    expect(screen.getByRole('textbox', { name: 'Own line 1' })).toHaveAttribute('maxLength', '60')
  })

  it('emptying the last line leaves no empty line behind', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, options: { ...STYLE.options, customLines: ['Motto', 'Old line'] } }])
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Details', expanded: false }, { timeout: 5000 }))
    expect(screen.getByRole('textbox', { name: 'Own line 2' })).toHaveValue('Old line')
    await user.clear(screen.getByRole('textbox', { name: 'Own line 2' }))
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenLastCalledWith('STUDENT',
      expect.objectContaining({ customLines: ['Motto'] }), 'FRONT'))
  })
})

describe('ID card style editor, step 6: Photo and logo (2026-12-05)', () => {
  it('photo size, position and bold border, logo size and the front signature reach the preview', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Photo and logo', expanded: false }, { timeout: 5000 }))
    expect(within(screen.getByRole('radiogroup', { name: 'Photo position' })).getAllByRole('radio').map((r) => r.textContent))
      .toEqual(['Left', 'Centre', 'Right'])
    await user.click(within(screen.getByRole('radiogroup', { name: 'Photo size' })).getByRole('radio', { name: 'Large' }))
    await user.click(within(screen.getByRole('radiogroup', { name: 'Photo position' })).getByRole('radio', { name: 'Right' }))
    await user.click(screen.getByLabelText(/Bold border round the photo/))
    await user.click(within(screen.getByRole('radiogroup', { name: 'Logo size' })).getByRole('radio', { name: 'Small' }))
    await user.click(screen.getByLabelText(/Principal's signature on the front/))
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenLastCalledWith('STUDENT', expect.objectContaining({
      photoSize: 'LARGE', photoPosition: 'RIGHT', photoBorder: true, logoSize: 'SMALL', signature: true }), 'FRONT'))
  })

  it('a sideways card offers the photo on the left or right only', async () => {
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, options: { ...STYLE.options, orientation: 'SIDEWAYS' } }])
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Photo and logo', expanded: false }, { timeout: 5000 }))
    const group = screen.getByRole('radiogroup', { name: 'Photo position' })
    expect(within(group).getAllByRole('radio').map((r) => r.textContent)).toEqual(['Left', 'Right'])
    expect(within(group).getByRole('radio', { name: 'Left' })).toHaveAttribute('aria-checked', 'true')
  })

  it('the ID card signature: PNG or JPEG up to 2 MB is uploaded; other files are refused before sending', async () => {
    vi.mocked(api.uploadIdCardSignature).mockResolvedValue({ choices: { fields: [], staffFields: [] }, cardSignatureUrl: null } as never)
    const user = userEvent.setup({ applyAccept: false })
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Photo and logo', expanded: false }, { timeout: 5000 }))
    const input = screen.getByLabelText('Upload a signature for ID cards')
    await user.upload(input, new File(['gif'], 'sign.gif', { type: 'image/gif' }))
    expect(await screen.findByText('The signature must be a PNG or JPEG.')).toBeInTheDocument()
    await user.upload(input, new File([new Uint8Array(2 * 1024 * 1024 + 1)], 'big.png', { type: 'image/png' }))
    expect(await screen.findByText('The signature must be 2 MB or smaller.')).toBeInTheDocument()
    expect(api.uploadIdCardSignature).not.toHaveBeenCalled()
    const good = new File(['png'], 'sign.png', { type: 'image/png' })
    await user.upload(input, good)
    await waitFor(() => expect(api.uploadIdCardSignature).toHaveBeenCalledWith(good))
    expect(toast.success).toHaveBeenCalledWith('The ID card signature is saved.')
  })
})

describe('ID card style editor, step 7: Back side (2026-12-05)', () => {
  it('choose and order the parts and add up to two own lines; the back preview follows', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Back side', expanded: false }, { timeout: 5000 }))
    expect(screen.queryByRole('list', { name: 'Back parts shown' })).toBeNull()
    await user.click(screen.getByLabelText(/Print the back side/))
    const list = screen.getByRole('list', { name: 'Back parts shown' })
    expect(within(list).getAllByRole('checkbox').map((c) => c.closest('label')?.textContent)).toEqual([
      "Return address (the school's name and address)", 'Phone number', 'Card rules', 'Signature line'])
    expect(within(list).queryByRole('button', { name: 'Move Signature line up' })).toBeNull()
    await user.click(screen.getByRole('button', { name: 'Move Phone number up' }))
    await user.click(screen.getByLabelText('Card rules'))
    expect(screen.getAllByRole('textbox', { name: /Back line/ })).toHaveLength(2)
    await user.type(screen.getByRole('textbox', { name: 'Back line 1' }), 'Valid only with the school stamp')
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenLastCalledWith('STUDENT', expect.objectContaining({
      back: true, backDetails: ['PHONE', 'RETURN_ADDRESS', 'SIGNATURE_LINE'], backLines: ['Valid only with the school stamp'] }),
    expect.anything()))
    expect(api.previewIdCardStyle).toHaveBeenCalledWith('STUDENT', expect.objectContaining({
      backDetails: ['PHONE', 'RETURN_ADDRESS', 'SIGNATURE_LINE'] }), 'BACK')
  })

  it('the last part cannot be left off; a student back says nothing about codes, a staff back mentions its check-in code', async () => {
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, options: { ...STYLE.options, back: true, backDetails: ['PHONE'] } }])
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Back side', expanded: false }, { timeout: 5000 }))
    expect(screen.getByLabelText('Phone number')).toBeDisabled()
    expect(screen.getByRole('region', { name: 'Back side' }).textContent).not.toMatch(/QR|barcode|check-in code/i)
  })

  it('a staff style notes the check-in code on the back', async () => {
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, kind: 'STAFF', options: { ...STYLE.options, back: true } }])
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Back side', expanded: false }, { timeout: 5000 }))
    expect(screen.getByText("Staff cards always carry the staff member's check-in code on the back.")).toBeInTheDocument()
  })
})

describe('ID card style editor, easy flow step 4 (2026-12-06): one page of sections', () => {
  it('Colours is open at the start, the rest closed; a heading opens and closes its section, keeping what was chosen', async () => {
    const user = userEvent.setup()
    renderPage()
    const colours = await screen.findByRole('button', { name: 'Colours' }, { timeout: 5000 })
    expect(colours).toHaveAttribute('aria-expanded', 'true')
    for (const name of ['Details', 'Photo and logo', 'Back side']) {
      expect(screen.getByRole('button', { name })).toHaveAttribute('aria-expanded', 'false')
    }
    expect(screen.getByLabelText('Main colour')).toBeInTheDocument()
    expect(screen.queryByLabelText('Own line 1')).toBeNull()

    await user.click(screen.getByRole('button', { name: 'Details' }))
    await user.type(screen.getByRole('textbox', { name: 'Own line 1' }), 'Motto')
    await user.click(screen.getByRole('button', { name: 'Details' }))
    expect(screen.queryByLabelText('Own line 1')).toBeNull()
    await user.click(screen.getByRole('button', { name: 'Details' }))
    expect(screen.getByRole('textbox', { name: 'Own line 1' })).toHaveValue('Motto')
    expect(screen.getByLabelText('Main colour')).toBeInTheDocument()
  })

  it('the preview stays in view: one panel, kept at the top while the options scroll', async () => {
    renderPage()
    const preview = await screen.findByTestId('style-preview', {}, { timeout: 5000 })
    expect(preview.className).toMatch(/sticky/)
    expect(within(preview).getByRole('heading', { name: 'Preview' })).toBeInTheDocument()
    expect(await within(preview).findByAltText('Front of the sample card')).toBeInTheDocument()
  })

  it('every section’s options are saved together, as before', async () => {
    const user = userEvent.setup()
    vi.mocked(api.changeIdCardStyle).mockResolvedValue(STYLE)
    renderPage()
    fireEvent.change(await screen.findByLabelText('Main colour', {}, { timeout: 5000 }), { target: { value: '#7a1f2b' } })
    await user.click(screen.getByRole('radio', { name: 'Noto Serif' }))

    await user.click(screen.getByRole('button', { name: 'Details' }))
    await user.click(screen.getByRole('radio', { name: 'Sideways' }))
    await user.type(screen.getByRole('textbox', { name: 'Own line 1' }), 'Learn, lead, serve')
    await user.click(within(screen.getByRole('radiogroup', { name: 'Corners' })).getByRole('radio', { name: 'Square' }))
    await user.click(within(screen.getByRole('radiogroup', { name: 'Border' })).getByRole('radio', { name: 'Thin' }))

    await user.click(screen.getByRole('button', { name: 'Photo and logo' }))
    await user.click(screen.getByRole('radio', { name: 'Round' }))
    await user.click(within(screen.getByRole('radiogroup', { name: 'Photo size' })).getByRole('radio', { name: 'Large' }))
    await user.click(within(screen.getByRole('radiogroup', { name: 'Logo size' })).getByRole('radio', { name: 'Small' }))
    await user.click(screen.getByLabelText(/Principal's signature on the front/))

    await user.click(screen.getByRole('button', { name: 'Back side' }))
    await user.click(screen.getByLabelText(/Print the back side/))
    await user.click(screen.getByLabelText('Card rules'))
    await user.type(screen.getByRole('textbox', { name: 'Back line 1' }), 'Valid with the school stamp')

    await user.click(screen.getByRole('button', { name: 'Save' }))
    await waitFor(() => expect(api.changeIdCardStyle).toHaveBeenCalledWith('st-1', 'Prize day', expect.objectContaining({
      mainColour: '#7A1F2B', font: 'NOTO_SERIF',
      orientation: 'SIDEWAYS', customLines: ['Learn, lead, serve'], corners: 'SQUARE', border: 'THIN',
      photoShape: 'ROUND', photoSize: 'LARGE', logoSize: 'SMALL', signature: true,
      back: true, backDetails: ['RETURN_ADDRESS', 'PHONE', 'SIGNATURE_LINE'], backLines: ['Valid with the school stamp'],
    })))
  })

  it('a refused colour still shows the reason, as before', async () => {
    vi.mocked(api.previewIdCardStyle).mockRejectedValue(
      new ApiError(400, 'BUSINESS_RULE' as never, 'The text colour would be hard to read on this background. Choose a darker or lighter one.'))
    renderPage()
    expect(await screen.findByText(/hard to read on this background/, {}, { timeout: 5000 })).toBeInTheDocument()
  })
})

describe('ID card style editor, easy flow step 3 (2026-12-06): colour themes', () => {
  it('one tap sets all four colours; changing one after that leaves no theme chosen', async () => {
    const user = userEvent.setup()
    renderPage()
    const themes = await screen.findByRole('radiogroup', { name: 'Colour theme' }, { timeout: 5000 })
    expect(within(themes).getAllByRole('radio')).toHaveLength(8)
    expect(screen.getByRole('heading', { name: 'Custom colours' })).toBeInTheDocument()
    await user.click(within(themes).getByRole('radio', { name: 'Forest' }))
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenLastCalledWith('STUDENT', expect.objectContaining({
      mainColour: '#1F5130', secondColour: '#A7D7B0', textColour: '#10261A', backgroundColour: '#F4FAF5' }), 'FRONT'))
    expect(within(themes).getByRole('radio', { name: 'Forest' })).toHaveAttribute('aria-checked', 'true')
    expect(screen.getByLabelText('Main colour')).toHaveValue('#1f5130')

    fireEvent.change(screen.getByLabelText('Text colour'), { target: { value: '#000000' } })
    expect(within(themes).getAllByRole('radio').filter((r) => r.getAttribute('aria-checked') === 'true')).toHaveLength(0)
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenLastCalledWith('STUDENT', expect.objectContaining({
      mainColour: '#1F5130', textColour: '#000000' }), 'FRONT'))
  })

  it('a saved style in its own colours opens unchanged: no theme chosen and nothing to save', async () => {
    const own = { ...STYLE, options: { ...STYLE.options, mainColour: '#123456', secondColour: '#ABCDEF', textColour: '#101010', backgroundColour: '#FAFAFA' } }
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([own])
    renderPage()
    const themes = await screen.findByRole('radiogroup', { name: 'Colour theme' }, { timeout: 5000 })
    expect(within(themes).getAllByRole('radio').filter((r) => r.getAttribute('aria-checked') === 'true')).toHaveLength(0)
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenCalledWith('STUDENT', own.options, 'FRONT'))
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()
  })

  it('a style in a theme’s exact colours shows that theme as chosen', async () => {
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, options: { ...STYLE.options,
      mainColour: '#5B2A6E', secondColour: '#E2C6EE', textColour: '#241029', backgroundColour: '#FBF6FD' } }])
    renderPage()
    const themes = await screen.findByRole('radiogroup', { name: 'Colour theme' }, { timeout: 5000 })
    expect(within(themes).getByRole('radio', { name: 'Plum' })).toHaveAttribute('aria-checked', 'true')
  })
})

describe('ID card style editor, easy flow step 6 (2026-12-06): Use for printing', () => {
  it('asks once, then saves and makes the style the default in one call, and goes back to the Design page', async () => {
    const user = userEvent.setup()
    vi.mocked(api.saveAndUseIdCardStyle).mockResolvedValue({ choices: { fields: [], staffFields: [] }, studentStyle: 'st-1' } as never)
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Details' }, { timeout: 5000 }))
    await user.click(screen.getByRole('radio', { name: 'Sideways' }))
    await user.click(screen.getByRole('button', { name: 'Use for printing' }))
    expect(confirmed.asked).toBe(1)
    await waitFor(() => expect(api.saveAndUseIdCardStyle).toHaveBeenCalledWith('st-1', 'Prize day',
      expect.objectContaining({ orientation: 'SIDEWAYS' })))
    expect(api.changeIdCardStyle).not.toHaveBeenCalled()
    expect(toast.success).toHaveBeenCalledWith('"Prize day" is saved and now prints on student cards.')
    expect(await screen.findByText('Back on the Design page')).toBeInTheDocument()
  })

  it('saying no changes nothing', async () => {
    const user = userEvent.setup()
    confirmed.answer = false
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Use for printing' }, { timeout: 5000 }))
    expect(api.saveAndUseIdCardStyle).not.toHaveBeenCalled()
    expect(screen.queryByText('Back on the Design page')).toBeNull()
  })

  it('if the server refuses, its reason shows, the page stays with the changes on screen, and nothing is kept', async () => {
    const user = userEvent.setup()
    vi.mocked(api.saveAndUseIdCardStyle).mockRejectedValue(new ApiError(422, 'BUSINESS_RULE' as never,
      'There is already a student card style called "Gala".'))
    renderPage()
    const name = await screen.findByLabelText('Name', {}, { timeout: 5000 })
    await user.clear(name)
    await user.type(name, 'Gala')
    await user.click(screen.getByRole('button', { name: 'Use for printing' }))
    expect(await screen.findByText('There is already a student card style called "Gala".')).toBeInTheDocument()
    expect(screen.queryByText('Back on the Design page')).toBeNull()
    expect(screen.getByLabelText('Name')).toHaveValue('Gala')
    expect(screen.getByRole('button', { name: 'Save' })).toBeEnabled()
    expect(toast.success).not.toHaveBeenCalled()
  })

  it('works for a staff style too, saying staff cards', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, kind: 'STAFF' }])
    vi.mocked(api.saveAndUseIdCardStyle).mockResolvedValue({ choices: { fields: [], staffFields: [] }, staffStyle: 'st-1' } as never)
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Use for printing' }, { timeout: 5000 }))
    await waitFor(() => expect(toast.success).toHaveBeenCalledWith('"Prize day" is saved and now prints on staff cards.'))
  })
})

describe('ID card style editor, easy flow step 8 (2026-12-06): saved styles and the Use for printing question', () => {
  it('an existing style opens exactly as saved: the preview gets its own options, and there is nothing to save', async () => {
    renderPage()
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenCalledWith('STUDENT', STYLE.options, 'FRONT'))
    expect(vi.mocked(api.previewIdCardStyle).mock.calls.every(([, options]) => options === STYLE.options)).toBe(true)
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()
    expect(api.changeIdCardStyle).not.toHaveBeenCalled()
  })

  it('the Use for printing question says staff cards for a staff style, and student cards for a student style', async () => {
    const user = userEvent.setup()
    confirmed.answer = false
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, kind: 'STAFF' }])
    const first = renderPage()
    await user.click(await screen.findByRole('button', { name: 'Use for printing' }, { timeout: 5000 }))
    expect(confirmed.last?.description).toContain('prints on all staff cards from now on')
    expect(confirmed.last?.description).not.toContain('student')
    first.unmount()

    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([STYLE])
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Use for printing' }, { timeout: 5000 }))
    expect(confirmed.last?.description).toContain('prints on all student cards from now on')
  })
})

describe('ID card style editor (2026-12-06): the school name and logo on your own picture', () => {
  it('offered only with the own picture background, off at first; ticking it reaches the preview', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue({
      studentPictureUrl: '/pic', choices: { fields: ['CLASS_SECTION'], staffFields: [] },
    } as never)
    renderPage()
    await screen.findByRole('radio', { name: 'My own picture' }, { timeout: 5000 })
    expect(screen.queryByLabelText(/Print the school's name and logo at the top/)).toBeNull()
    await user.click(screen.getByRole('radio', { name: 'My own picture' }))
    const box = screen.getByLabelText(/Print the school's name and logo at the top/)
    expect(box).not.toBeChecked()
    await user.click(box)
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenLastCalledWith('STUDENT',
      expect.objectContaining({ background: 'PICTURE', pictureHeader: true }), 'FRONT'))
  })
})

describe('ID card style editor (2026-12-06): own picture cards are upright', () => {
  it('with the own picture background, Card shape offers Upright only, says why, and the photo can still go left, centre or right', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, options: { ...STYLE.options, orientation: 'SIDEWAYS', background: 'PICTURE' } }])
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue({
      studentPictureUrl: '/pic', choices: { fields: ['CLASS_SECTION'], staffFields: [] },
    } as never)
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Details' }, { timeout: 5000 }))
    const shape = screen.getByRole('radiogroup', { name: 'Card shape' })
    expect(within(shape).getAllByRole('radio').map((r) => r.textContent)).toEqual(['Upright'])
    expect(within(shape).getByRole('radio', { name: 'Upright' })).toHaveAttribute('aria-checked', 'true')
    expect(screen.getByText(/Cards on your own picture are upright/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Photo and logo' }))
    expect(within(screen.getByRole('radiogroup', { name: 'Photo position' })).getAllByRole('radio').map((r) => r.textContent))
      .toEqual(['Left', 'Centre', 'Right'])
  })

  it('on a plain background both shapes are offered, as before', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Details' }, { timeout: 5000 }))
    expect(within(screen.getByRole('radiogroup', { name: 'Card shape' })).getAllByRole('radio').map((r) => r.textContent))
      .toEqual(['Upright', 'Sideways'])
    expect(screen.queryByText(/Cards on your own picture are upright/)).toBeNull()
  })
})

describe('ID card style editor (2026-12-06): my back picture', () => {
  it('Back background offers My back picture once one is uploaded; choosing it reaches the back preview', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, options: { ...STYLE.options, back: true } }])
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue({
      studentBackPictureUrl: '/back', choices: { fields: ['CLASS_SECTION'], staffFields: [] },
    } as never)
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Back side' }, { timeout: 5000 }))
    const group = await screen.findByRole('radiogroup', { name: 'Back background' })
    expect(within(group).getByRole('radio', { name: 'Plain' })).toHaveAttribute('aria-checked', 'true')
    await user.click(within(group).getByRole('radio', { name: 'My back picture' }))
    expect(screen.getByText(/Your back picture fills the back/)).toBeInTheDocument()
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenLastCalledWith('STUDENT',
      expect.objectContaining({ backBackground: 'PICTURE' }), 'BACK'))
  })

  it('without a back picture only Plain is offered, with where to upload one', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, options: { ...STYLE.options, back: true } }])
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Back side' }, { timeout: 5000 }))
    const group = await screen.findByRole('radiogroup', { name: 'Back background' })
    expect(within(group).getAllByRole('radio').map((r) => r.textContent)).toEqual(['Plain'])
    expect(screen.getByText(/To use your own back picture, upload it on the Design page first/)).toBeInTheDocument()
  })
})

describe('ID card style editor (2026-12-06): a child’s further details', () => {
  const MORE = ['CLASS_SECTION', 'ROLL_NUMBER', 'BLOOD_GROUP', 'VALID_TILL', 'DATE_OF_BIRTH', 'ADMISSION_NUMBER', 'GENDER',
    'STUDENT_PHONE', 'FATHER_NAME', 'MOTHER_NAME', 'PARENT_PHONE', 'EMERGENCY_CONTACT', 'HOME_ADDRESS', 'ACADEMIC_YEAR']

  it('offered unticked with plain names; at six ticked, the rest wait; a note says phones and addresses start off', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue({ choices: { fields: MORE, staffFields: [] } } as never)
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Details' }, { timeout: 5000 }))
    for (const label of ['Date of birth', 'Admission number', "Father's name", 'Parent phone', 'Emergency contact', 'Home address', 'Academic year']) {
      expect(screen.getByLabelText(label)).not.toBeChecked()
    }
    expect(screen.getByText(/Phone numbers, email and addresses start off/)).toBeInTheDocument()
    await user.click(screen.getByLabelText('Blood group'))
    await user.click(screen.getByLabelText('Date of birth'))
    await user.click(screen.getByLabelText('Admission number'))
    await user.click(screen.getByLabelText("Father's name"))
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenLastCalledWith('STUDENT', expect.objectContaining({
      details: ['CLASS_SECTION', 'ROLL_NUMBER', 'BLOOD_GROUP', 'DATE_OF_BIRTH', 'ADMISSION_NUMBER', 'FATHER_NAME'] }), 'FRONT'))
    expect(screen.getByLabelText('Home address')).toBeDisabled()
    expect(screen.getByText(/A card shows up to 6 details/)).toBeInTheDocument()
    await user.click(screen.getByLabelText('Roll number'))
    expect(screen.getByLabelText('Home address')).toBeEnabled()
  })
})

describe('ID card style editor (2026-12-06): a member of staff’s further details', () => {
  it('a staff style offers them unticked with plain names', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, kind: 'STAFF', options: { ...STYLE.options, details: ['EMPLOYEE_ID'] } }])
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue({ choices: { fields: [], staffFields: [
      'EMPLOYEE_ID', 'DEPARTMENT', 'DATE_OF_BIRTH', 'STAFF_PHONE', 'EMAIL', 'QUALIFICATION', 'STAFF_TYPE', 'HOME_ADDRESS', 'ACADEMIC_YEAR'] } } as never)
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Details' }, { timeout: 5000 }))
    for (const label of ['Date of birth', 'Phone', 'Email', 'Qualification', 'Teaching or non-teaching', 'Home address', 'Academic year']) {
      expect(screen.getByLabelText(label)).not.toBeChecked()
    }
    expect(screen.getByText(/Phone numbers, email and addresses start off/)).toBeInTheDocument()
    await user.click(screen.getByLabelText('Qualification'))
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenLastCalledWith('STAFF',
      expect.objectContaining({ details: ['EMPLOYEE_ID', 'QUALIFICATION'] }), 'FRONT'))
  })
})

describe('ID card style editor (2026-12-06): an own picture that was removed', () => {
  it('a style on the own picture says the picture was removed and how to fix it', async () => {
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, options: { ...STYLE.options, background: 'PICTURE' } }])
    renderPage()
    expect(await screen.findByText(/Your own card picture was removed, so this prints without it/, {}, { timeout: 5000 })).toBeInTheDocument()
  })
})

describe('ID card style editor (2026-12-06): the card-full guard', () => {
  it('an upright card with more than four details takes one own line; sideways takes three', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, options: { ...STYLE.options,
      details: ['CLASS_SECTION', 'ROLL_NUMBER', 'BLOOD_GROUP', 'VALID_TILL', 'DATE_OF_BIRTH'] } }])
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue({ choices: { fields: [
      'CLASS_SECTION', 'ROLL_NUMBER', 'BLOOD_GROUP', 'VALID_TILL', 'DATE_OF_BIRTH'], staffFields: [] } } as never)
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Details' }, { timeout: 5000 }))
    expect(screen.getByText(/This upright card is full: with 5 details/)).toBeInTheDocument()
    expect(screen.getByRole('textbox', { name: 'Own line 1' })).toBeEnabled()
    expect(screen.getByRole('textbox', { name: 'Own line 2' })).toBeDisabled()
    await user.click(screen.getByRole('radio', { name: 'Sideways' }))
    expect(screen.queryByText(/This upright card is full/)).toBeNull()
    expect(screen.getByRole('textbox', { name: 'Own line 2' })).toBeEnabled()
  })
})

describe('ID card style editor (2026-12-06): one name per thing', () => {
  it('says My own picture and Date of joining', async () => {
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue({ studentPictureUrl: '/p', choices: { fields: ['CLASS_SECTION'], staffFields: [] } } as never)
    renderPage()
    expect(await screen.findByRole('radio', { name: 'My own picture' }, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.queryByRole('radio', { name: 'Own picture' })).toBeNull()
  })
})

describe('ID card style editor (2026-12-06): the school name on its own line', () => {
  it('offered on an upright card, not a sideways one; chosen, it reaches the preview', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Photo and logo' }, { timeout: 5000 }))
    await user.click(screen.getByRole('radio', { name: 'On its own line, larger' }))
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenLastCalledWith('STUDENT',
      expect.objectContaining({ schoolName: 'OWN_LINE' }), 'FRONT'))
    await user.click(screen.getByRole('button', { name: 'Details' }))
    await user.click(screen.getByRole('radio', { name: 'Sideways' }))
    expect(screen.queryByRole('radiogroup', { name: 'School name' })).toBeNull()
  })
})

/* Owner, 2026-12-11 ("ok a"): a copy of a ready-made design keeps its layout; only that design's options show. */
describe('ID card style editor: a copy of a ready-made design', () => {
  /* Owner, 2026-12-12: "make same as template": a ready-made copy opens in the same designer as a template. */
  const LAID = { widthMm: 53.98, heightMm: 85.6, cornerMm: 3, background: '#FFFFFF', font: 'NOTO_SANS', back: null,
    front: [{ id: 'Band', type: 'RECT', name: 'Band', x: 0, y: 0, w: 53.98, h: 20, fill: '#0D2B54' }] }

  it('a Classic copy opens in the designer: colours, header with the logo side, details; no photo shape, no back side', async () => {
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, options: { ...STYLE.options, base: 'CLASSIC' } }])
    vi.mocked(api.fetchTemplateLayout).mockResolvedValue(LAID as never)
    vi.mocked(api.previewIdCardStyle).mockResolvedValue('data:image/png;base64,AAAA' as never)
    renderPage()
    const ribbon = await screen.findByRole('toolbar', { name: 'Card ribbon' }, { timeout: 5000 })
    expect(within(ribbon).getAllByRole('group').map((g) => g.getAttribute('aria-label'))).toEqual(['Edit', 'Colours', 'Card', 'Header'])
    expect(within(ribbon).getByLabelText('Logo')).toBeInTheDocument()
    expect(within(ribbon).queryByLabelText('School name')).toBeNull()
    expect(within(ribbon).queryByRole('checkbox', { name: 'Print a back side' })).toBeNull()
    expect(screen.getByText(/from a ready-made design/)).toBeInTheDocument()
    expect(api.fetchTemplateLayout).toHaveBeenCalledWith('STUDENT', expect.objectContaining({ base: 'CLASSIC' }))
  })

  it('a Modern upright copy opens in the designer with the logo side, the school name line, photo shape and back side', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, options: { ...STYLE.options, base: 'MODERN_UPRIGHT' } }])
    vi.mocked(api.fetchTemplateLayout).mockResolvedValue(LAID as never)
    vi.mocked(api.previewIdCardStyle).mockResolvedValue('data:image/png;base64,AAAA' as never)
    renderPage()
    const ribbon = await screen.findByRole('toolbar', { name: 'Card ribbon' }, { timeout: 5000 })
    expect(within(ribbon).getAllByRole('group').map((g) => g.getAttribute('aria-label'))).toEqual(['Edit', 'Colours', 'Card', 'Header', 'Photo'])
    expect(within(ribbon).getByRole('checkbox', { name: 'Print a back side' })).toBeInTheDocument()
    await user.selectOptions(within(ribbon).getByLabelText('School name'), 'OWN_LINE')
    await waitFor(() => expect(api.fetchTemplateLayout).toHaveBeenCalledWith('STUDENT', expect.objectContaining({ schoolName: 'OWN_LINE' })))
    await user.selectOptions(within(ribbon).getByLabelText('Logo'), 'LEFT')
    await waitFor(() => expect(api.fetchTemplateLayout).toHaveBeenCalledWith('STUDENT', expect.objectContaining({ logoPosition: 'LEFT' })))
  })
})

/* Owner, 2026-12-11: "where is the school name?" A My own picture copy can print the name and logo on top. */
describe('ID card style editor: a copy of My own picture', () => {
  it('offers the school name and logo at the top; ticked, it reaches the preview and the name position appears', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, options: { ...STYLE.options, base: 'OWN_PICTURE', background: 'PICTURE' } }])
    renderPage()
    expect(await screen.findByTestId('base-note', {}, { timeout: 5000 })).toHaveTextContent('Copied from My own picture')
    const photo = screen.getByRole('button', { name: 'Photo and logo' })
    if (photo.getAttribute('aria-expanded') === 'false') await user.click(photo)
    expect(screen.queryByText('School name')).not.toBeInTheDocument()
    await user.click(screen.getByLabelText(/Print the school's name and logo at the top/))
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenCalledWith('STUDENT',
      expect.objectContaining({ pictureHeader: true, base: 'OWN_PICTURE' }), 'FRONT'))
    expect(screen.getByText('School name')).toBeInTheDocument()
  })
})

/* Owner, 2026-12-11: white was unreadable on a light picture. The school name's colour can be chosen. */
describe('ID card style editor: the school name colour on a picture', () => {
  it('appears once the name is printed on the picture, white to start, and reaches the preview', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, options: { ...STYLE.options, base: 'OWN_PICTURE',
      background: 'PICTURE', pictureHeader: true } }])
    renderPage()
    await screen.findByTestId('base-note', {}, { timeout: 5000 })
    const photo = screen.getByRole('button', { name: 'Photo and logo' })
    if (photo.getAttribute('aria-expanded') === 'false') await user.click(photo)
    const colours = screen.getByRole('radiogroup', { name: 'School name colour' })
    expect(within(colours).getByRole('radio', { name: 'White' })).toHaveAttribute('aria-checked', 'true')
    // One tap on a ready colour (owner, 2026-12-11: the browser's picker stayed on white).
    await user.click(within(colours).getByRole('radio', { name: 'Maroon' }))
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenCalledWith('STUDENT',
      expect.objectContaining({ headerColour: '#7A1F2B' }), 'FRONT'))
    fireEvent.change(screen.getByLabelText('Another school name colour'), { target: { value: '#1f4e3d' } })
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenCalledWith('STUDENT',
      expect.objectContaining({ headerColour: '#1F4E3D' }), 'FRONT'))
  })
})

/* Owner, 2026-12-12: a template card's colours and details and moving by hand, on one page. */
describe('ID card style editor: a card made from a template', () => {
  const LAYOUT = { widthMm: 53.98, heightMm: 85.6, cornerMm: 3, background: '#FFFFFF', font: 'NOTO_SANS', back: null,
    front: [{ id: 'Band', type: 'RECT', name: 'Band', x: 0, y: 0, w: 53.98, h: 20, fill: '#0F766E' }] }

  it('opens in the designer: colours on the ribbon, details at the left; a change redraws it and keeps what was moved', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ ...STYLE, options: { ...STYLE.options, base: 'T05', mainColour: '#0F766E', secondColour: '#F97362' } }])
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue({ choices: { fields: ['CLASS_SECTION', 'ROLL_NUMBER', 'BLOOD_GROUP'], staffFields: [] } } as never)
    vi.mocked(api.previewIdCardStyle).mockResolvedValue('data:image/png;base64,AAAA' as never)
    vi.mocked(api.fetchTemplateLayout).mockImplementation(async (_kind, o) =>
      ({ ...LAYOUT, front: [{ ...LAYOUT.front[0]!, fill: o.mainColour }] }) as never)
    vi.mocked(api.changeIdCardStyle).mockResolvedValue(STYLE as never)
    renderPage()
    // Like a word processor: the colours on the ribbon above the card, the details at its left.
    const ribbon = await screen.findByRole('toolbar', { name: 'Card ribbon' }, { timeout: 5000 })
    expect(within(ribbon).getAllByRole('group').map((g) => g.getAttribute('aria-label'))).toEqual(['Edit', 'Colours', 'Card', 'Photo'])
    expect(within(ribbon).getByRole('button', { name: 'Main colour: #0F766E' })).toBeInTheDocument()
    expect(within(ribbon).getByRole('button', { name: 'Undo' })).toBeInTheDocument()
    await user.click(await screen.findByRole('checkbox', { name: 'Blood group' }))
    await waitFor(() => expect(api.fetchTemplateLayout).toHaveBeenCalledWith('STUDENT',
      expect.objectContaining({ base: 'T05', details: ['ROLL_NUMBER', 'BLOOD_GROUP'] })))
    // A word processor's colour button: sixty colours in shades, colour pairs, More colours.
    await user.click(within(ribbon).getByRole('button', { name: 'Main colour: #0F766E' }))
    const menu = screen.getByRole('dialog', { name: 'Main colour colours' })
    expect(within(menu).getAllByRole('radio')).toHaveLength(60)
    expect(within(menu).getAllByRole('button', { name: /^Colour pair / }).length).toBeGreaterThan(4)
    await user.click(within(menu).getByRole('radio', { name: 'Main colour #7A1F2B' }))
    await waitFor(() => expect(api.fetchTemplateLayout).toHaveBeenCalledWith('STUDENT', expect.objectContaining({ mainColour: '#7A1F2B' })))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    await waitFor(() => expect(api.changeIdCardStyle).toHaveBeenCalled())
    const saved = vi.mocked(api.changeIdCardStyle).mock.calls[0]![2]
    expect(saved).toMatchObject({ base: 'T05', mainColour: '#7A1F2B', details: ['ROLL_NUMBER', 'BLOOD_GROUP'] })
    expect(saved.layout!.front[0]).toMatchObject({ id: 'Band', fill: '#7A1F2B' })
  })
})

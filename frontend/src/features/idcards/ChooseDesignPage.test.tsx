import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/idCardDesign'
import * as pdfs from '@/api/endpoints/studentPdfs'
import { ChooseDesignPage } from './ChooseDesignPage'
import { QuickPrints, ReadyToPrint } from './PrintExtras'

vi.mock('@/api/endpoints/idCardDesign', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/idCardDesign')>()),
  fetchIdCardDesign: vi.fn(), fetchIdCardStyles: vi.fn(), fetchDesignerTemplates: vi.fn(), fetchLookPreview: vi.fn(),
  fetchDesignerStartPreview: vi.fn(), fetchDesignerStart: vi.fn(), createIdCardStyle: vi.fn(), deleteIdCardStyle: vi.fn(),
  makeIdCardLookDefault: vi.fn(), makeIdCardStyleDefault: vi.fn(), previewIdCardStyle: vi.fn(), discardIdCardStyleDraft: vi.fn(),
}))
vi.mock('@/api/endpoints/studentPdfs', () => ({ fetchIdCardReadiness: vi.fn() }))
vi.mock('@/api/endpoints/students', () => ({ fetchStudents: vi.fn(() => Promise.resolve({ content: [] })) }))
vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: () => true }) }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ success: vi.fn(), error: vi.fn() }) }))
vi.mock('@/components/ui/ConfirmProvider', () => ({ useConfirm: () => async () => true }))

const PIC = 'data:image/png;base64,AAAA'

function renderAt(ui: React.ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/id-cards/design']}>
        <Routes>
          <Route path="/id-cards/design" element={ui} />
          <Route path="/id-cards/design/styles/:id" element={<p>Designer open</p>} />
          <Route path="/id-cards/design/edit" element={<p>Edit page open</p>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(api.fetchIdCardDesign).mockResolvedValue({ look: 'CLASSIC', staffLook: 'MODERN_UPRIGHT', studentStyle: null } as never)
  vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ id: 's-1', kind: 'STUDENT', name: 'Prize day', options: {} }] as never)
  vi.mocked(api.fetchDesignerTemplates).mockResolvedValue([{ id: 'T02', name: 'Bold header, gold line', sideways: false }])
  vi.mocked(api.fetchLookPreview).mockResolvedValue(PIC)
  vi.mocked(api.fetchDesignerStartPreview).mockResolvedValue(PIC)
})

/* ID card management arranged around what a school does (owner, 2026-12-11). */
describe('Choose design: one Templates list', () => {
  it('ready-made designs and the templates are one list of pictures; the one printing is In use', async () => {
    renderAt(<ChooseDesignPage />)
    const templates = await screen.findByRole('region', { name: 'Templates' })
    expect(within(templates).getByTestId('gallery-Classic')).toHaveTextContent('In use')
    expect(within(templates).getByText('Bold header, gold line')).toBeInTheDocument()
    expect(within(templates).queryByText('My own picture')).not.toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Ready-made designs' })).not.toBeInTheDocument()
    expect(within(screen.getByRole('region', { name: 'Your own cards' })).getByText('Prize day')).toBeInTheDocument()
  })

  it('"Use for student cards" on a ready-made design makes it print; on your own card too', async () => {
    const user = userEvent.setup()
    vi.mocked(api.makeIdCardLookDefault).mockResolvedValue({ look: 'MODERN_UPRIGHT' } as never)
    vi.mocked(api.makeIdCardStyleDefault).mockResolvedValue({ look: 'CLASSIC', studentStyle: 's-1' } as never)
    renderAt(<ChooseDesignPage />)
    const modern = await screen.findByTestId('gallery-Modern upright')
    await user.click(within(modern).getByRole('button', { name: 'Use for student cards' }))
    await waitFor(() => expect(api.makeIdCardLookDefault).toHaveBeenCalledWith('STUDENT', 'MODERN_UPRIGHT'))
    await user.click(within(screen.getByTestId('gallery-Prize day')).getByRole('button', { name: 'Use for student cards' }))
    await waitFor(() => expect(api.makeIdCardStyleDefault).toHaveBeenCalledWith('s-1'))
  })

  it('a template is used or edited as the school\'s own card made from it, in its own colours, the same editor as all', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchDesignerTemplates).mockResolvedValue([
      { id: 'T02', name: 'Bold header, gold line', sideways: false, mainColour: '#7A1F2B', secondColour: '#D4A017' },
    ])
    vi.mocked(api.createIdCardStyle).mockResolvedValue({ id: 'new-1', name: 'Bold header, gold line (student)' } as never)
    vi.mocked(api.makeIdCardStyleDefault).mockResolvedValue({ look: 'CLASSIC', studentStyle: 'new-1' } as never)
    renderAt(<ChooseDesignPage />)
    const tile = await screen.findByTestId('gallery-Bold header, gold line')
    await user.click(within(tile).getByRole('button', { name: 'Use for student cards' }))
    await waitFor(() => expect(api.makeIdCardStyleDefault).toHaveBeenCalledWith('new-1'))
    expect(vi.mocked(api.createIdCardStyle).mock.calls[0]![2]).toMatchObject({ base: 'T02', mainColour: '#7A1F2B', secondColour: '#D4A017' })
  })

  it('Edit on a template opens the same editor; a ready-made design too', async () => {
    const user = userEvent.setup()
    vi.mocked(api.createIdCardStyle).mockResolvedValue({ id: 'new-2', name: 'Modern upright (student)' } as never)
    vi.mocked(api.fetchIdCardDesign).mockResolvedValue({ look: 'CLASSIC', staffLook: 'MODERN_UPRIGHT', studentStyle: null,
      brandColour: '#0D2B54', logoPosition: 'HEADER_RIGHT', fields: ['ROLL_NUMBER'], photoShape: 'SQUARE', back: false } as never)
    renderAt(<ChooseDesignPage />)
    await user.click(await screen.findByRole('button', { name: 'Edit Modern upright' }))
    expect(await screen.findByText('Designer open')).toBeInTheDocument()
    expect(vi.mocked(api.createIdCardStyle).mock.calls[0]![2]).toMatchObject({ base: 'MODERN_UPRIGHT', mainColour: '#0D2B54' })
  })

  it('a draft shows under Your own cards in its draft look; Continue editing opens it, Discard draft throws it away', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchIdCardStyles).mockResolvedValue([{ id: 's-1', kind: 'STUDENT', name: 'Prize day', options: {},
      draft: { name: 'Prize day new', options: { mainColour: '#7A1F2B' }, savedAt: '2026-12-12T10:00:00Z' } }] as never)
    vi.mocked(api.previewIdCardStyle).mockResolvedValue(PIC)
    vi.mocked(api.discardIdCardStyleDraft).mockResolvedValue({} as never)
    renderAt(<ChooseDesignPage />)
    const own = await screen.findByRole('region', { name: 'Your own cards' })
    const tile = await within(own).findByTestId('draft-Prize day new')
    expect(within(tile).getByText('Draft')).toBeInTheDocument()
    await waitFor(() => expect(api.previewIdCardStyle).toHaveBeenCalledWith('STUDENT', { mainColour: '#7A1F2B' }, 'FRONT'))
    // The saved card keeps its own tile too.
    expect(within(own).getByTestId('gallery-Prize day')).toBeInTheDocument()
    await user.click(within(tile).getByRole('button', { name: 'Discard the draft Prize day new' }))
    await waitFor(() => expect(api.discardIdCardStyleDraft).toHaveBeenCalledWith('s-1'))
    await user.click(within(tile).getByRole('button', { name: 'Continue editing the draft Prize day new' }))
    expect(await screen.findByText('Designer open')).toBeInTheDocument()
  })

  it('the Staff cards switch shows the staff design in use', async () => {
    const user = userEvent.setup()
    renderAt(<ChooseDesignPage />)
    await user.click(await screen.findByRole('radio', { name: 'Staff cards' }))
    expect(await screen.findByTestId('gallery-Modern upright')).toHaveTextContent('In use')
    expect(screen.queryByText('Prize day')).not.toBeInTheDocument()
  })
})

describe('Print: ready to print, and the quick prints', () => {
  it('says which design prints and how many have no photo', async () => {
    vi.mocked(pdfs.fetchIdCardReadiness).mockResolvedValue({ students: 120, studentsWithoutPhoto: 7, staff: 15, staffWithoutPhoto: 0 })
    renderAt(<ReadyToPrint studentDesign="Classic" staffDesign="Modern upright" canStaff />)
    const box = await screen.findByTestId('ready-to-print')
    expect(box).toHaveTextContent('Student cards print inClassic')
    expect(box).toHaveTextContent('Staff cards print inModern upright')
    expect(await within(box).findByText('7 of 120 students without a photo')).toBeInTheDocument()
    expect(within(box).getByRole('link', { name: 'Change the design' })).toHaveAttribute('href', '/id-cards/design')
  })

  it('Print the whole school opens the whole school\'s cards', async () => {
    const user = userEvent.setup()
    const onWhole = vi.fn()
    renderAt(<QuickPrints onWholeSchool={onWhole} onStudent={vi.fn()} />)
    await user.click(screen.getByRole('button', { name: 'Print the whole school' }))
    expect(onWhole).toHaveBeenCalled()
  })
})

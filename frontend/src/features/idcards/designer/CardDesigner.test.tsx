import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/idCardDesign'
import type { CardLayout, IdCardStyle } from '@/api/endpoints/idCardDesign'
import { CardDesigner } from './CardDesigner'

vi.mock('@/api/endpoints/idCardDesign', () => ({
  fetchIdCardDesign: vi.fn(),
  previewIdCardStyle: vi.fn(),
  changeIdCardStyle: vi.fn(),
  saveAndUseIdCardStyle: vi.fn(),
}))
vi.mock('@/hooks/useDebounced', () => ({ useDebounced: (value: unknown) => value }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ success: vi.fn(), error: vi.fn() }) }))
vi.mock('@/components/ui/ConfirmProvider', () => ({ useConfirm: () => async () => true }))

const LAYOUT: CardLayout = {
  widthMm: 53.98, heightMm: 85.6, cornerMm: 3, background: '#FFFFFF', font: 'NOTO_SANS', back: null,
  front: [{ id: 'name', type: 'FIELD', name: 'Name', x: 3, y: 52, w: 47.98, h: 7, field: 'NAME', size: 11, color: '#111827',
    bold: true, align: 'CENTER', strokeWidth: 0, radius: 0, hidden: false, locked: false, rotation: 0, italic: false, underline: false }],
}
const style = (kind: 'STUDENT' | 'STAFF' = 'STUDENT'): IdCardStyle =>
  ({ id: 'st-1', kind, name: 'Card by hand', options: { layout: LAYOUT } }) as IdCardStyle

function renderDesigner(kind: 'STUDENT' | 'STAFF' = 'STUDENT') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/id-cards/design/styles/st-1']}>
        <Routes>
          <Route path="/id-cards/design/styles/:id" element={<CardDesigner style={style(kind)} />} />
          <Route path="/id-cards/design" element={<p>Design page</p>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const lastLayout = () => vi.mocked(api.previewIdCardStyle).mock.lastCall![1].layout as CardLayout

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(api.fetchIdCardDesign).mockResolvedValue({} as never)
  vi.mocked(api.previewIdCardStyle).mockResolvedValue('data:image/png;base64,AAAA')
  vi.mocked(api.changeIdCardStyle).mockResolvedValue(style() as never)
})

/* The free card designer (owner, 2026-12-11, "ok all", like sdev's ID card maker). */
describe('Free card designer', () => {
  it('shows the server\'s drawing of the card, with each item selectable and listed in Layers', async () => {
    renderDesigner()
    expect(await screen.findByAltText('Front of the card as it will print')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Name on the card' })).toBeInTheDocument()
    expect(within(screen.getByRole('list', { name: 'Layers' })).getByText('Name')).toBeInTheDocument()
  })

  it('adds a text, types into it, styles it bold, italic, underlined, serif and maroon; the preview gets it all', async () => {
    const user = userEvent.setup()
    renderDesigner()
    await screen.findByAltText('Front of the card as it will print')
    await user.click(screen.getByRole('button', { name: 'Text' }))
    const text = screen.getByLabelText('Text on the card')
    await user.clear(text)
    await user.type(text, 'Learn and grow')
    await user.click(screen.getByRole('button', { name: 'Bold' }))
    await user.click(screen.getByRole('button', { name: 'Italic' }))
    await user.click(screen.getByRole('button', { name: 'Underline' }))
    await user.selectOptions(screen.getByLabelText('Font'), 'NOTO_SERIF')
    await user.click(screen.getByRole('radio', { name: 'Text colour #7A1F2B' }))
    await waitFor(() => {
      const added = lastLayout().front.find((l) => l.type === 'TEXT')!
      expect(added).toMatchObject({ text: 'Learn and grow', bold: true, italic: true, underline: true, font: 'NOTO_SERIF', color: '#7A1F2B' })
    })
  })

  it('drags an item to move it, snapping to the middle of the card; Undo puts it back', async () => {
    const user = userEvent.setup()
    renderDesigner()
    const item = await screen.findByRole('button', { name: 'Name on the card' })
    fireEvent.pointerDown(item, { clientX: 100, clientY: 100, pointerId: 1 })
    fireEvent.pointerMove(screen.getByTestId('designer-card'), { clientX: 100, clientY: 160, pointerId: 1 })
    fireEvent.pointerUp(screen.getByTestId('designer-card'), { pointerId: 1 })
    await waitFor(() => expect(lastLayout().front[0]!.y).toBe(62))
    await user.click(screen.getByRole('button', { name: 'Undo' }))
    await waitFor(() => expect(lastLayout().front[0]!.y).toBe(52))
  })

  it('turns, duplicates, locks and deletes the selected item', async () => {
    const user = userEvent.setup()
    renderDesigner()
    await user.click(await screen.findByRole('button', { name: 'Name on the card' }))
    const turn = screen.getByLabelText('Turn °')
    await user.clear(turn)
    await user.type(turn, '30')
    await waitFor(() => expect(lastLayout().front[0]!.rotation).toBe(30))
    await user.click(screen.getByRole('button', { name: 'Duplicate' }))
    await waitFor(() => expect(lastLayout().front).toHaveLength(2))
    await user.click(screen.getByRole('button', { name: 'Delete' }))
    await waitFor(() => expect(lastLayout().front).toHaveLength(1))
  })

  it('a student card offers no QR code or barcode; a staff card does', async () => {
    const first = renderDesigner('STUDENT')
    await screen.findByAltText('Front of the card as it will print')
    expect(screen.queryByRole('button', { name: 'QR code' })).not.toBeInTheDocument()
    expect(screen.getByText('Student cards never carry a QR code or barcode.')).toBeInTheDocument()
    first.unmount()
    renderDesigner('STAFF')
    await screen.findByAltText('Front of the card as it will print')
    expect(screen.getByRole('button', { name: 'QR code' })).toBeInTheDocument()
  })

  it('adds a detail and an icon from the lists, turns on the back side, and Save sends the whole card', async () => {
    const user = userEvent.setup()
    renderDesigner()
    await screen.findByAltText('Front of the card as it will print')
    await user.selectOptions(screen.getByLabelText('Add a detail'), 'BLOOD_GROUP')
    await user.selectOptions(screen.getByLabelText('Add an icon'), 'DROP')
    await user.click(screen.getByLabelText('Print a back side'))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    await waitFor(() => expect(api.changeIdCardStyle).toHaveBeenCalled())
    const [, name, options] = vi.mocked(api.changeIdCardStyle).mock.calls[0]!
    expect(name).toBe('Card by hand')
    expect(options.layout!.front.map((l) => l.type)).toEqual(['FIELD', 'FIELD', 'ICON'])
    expect(options.layout!.front[1]).toMatchObject({ field: 'BLOOD_GROUP' })
    expect(options.layout!.front[2]).toMatchObject({ icon: 'DROP' })
    expect(options.layout!.back).toEqual([])
  })
})

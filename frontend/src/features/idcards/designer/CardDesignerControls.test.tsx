import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/idCardDesign'
import type { CardLayer, CardLayout, IdCardStyle } from '@/api/endpoints/idCardDesign'
import { CardDesigner } from './CardDesigner'
import { ICON_LABELS } from './designerModel'

vi.mock('@/api/endpoints/idCardDesign', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/idCardDesign')>()),
  fetchIdCardDesign: vi.fn(), previewIdCardStyle: vi.fn(), changeIdCardStyle: vi.fn(), saveAndUseIdCardStyle: vi.fn(),
  fetchTemplateLayout: vi.fn(), saveIdCardStyleDraft: vi.fn(), discardIdCardStyleDraft: vi.fn(),
}))
// Many clicks each: a roomier limit.
vi.setConfig({ testTimeout: 30_000 })
vi.mock('@/hooks/useDebounced', () => ({ useDebounced: (value: unknown) => value }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ success: vi.fn(), error: vi.fn() }) }))
vi.mock('@/components/ui/ConfirmProvider', () => ({ useConfirm: () => async () => true }))

const base = { strokeWidth: 0, radius: 0, hidden: false, locked: false, rotation: 0, italic: false, underline: false, bold: false }
const item = (extra: Partial<CardLayer>) => ({ ...base, x: 5, y: 5, w: 20, h: 8, ...extra }) as CardLayer
const card = (front: CardLayer[]): CardLayout =>
  ({ widthMm: 53.98, heightMm: 85.6, cornerMm: 3, background: '#FFFFFF', font: 'NOTO_SANS', back: null, front })

function show(style: IdCardStyle) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/s']}>
        <Routes>
          <Route path="/s" element={<CardDesigner style={style} />} />
          <Route path="/id-cards/design" element={<p>Design page</p>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}
const drawn = () => vi.mocked(api.previewIdCardStyle).mock.lastCall![1].layout as CardLayout
const sent = () => vi.mocked(api.previewIdCardStyle).mock.lastCall![1]

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(api.fetchIdCardDesign).mockResolvedValue({
    choices: { fields: ['NAME', 'CLASS_SECTION', 'ROLL_NUMBER', 'BLOOD_GROUP', 'VALID_TILL', 'DATE_OF_BIRTH'], staffFields: [] },
    studentPictureUrl: null,
  } as never)
  vi.mocked(api.previewIdCardStyle).mockResolvedValue('data:image/png;base64,AAAA')
})

/* Owner, 2026-12-12: "each and every icons and details working properly or not check ... any overlap". */
describe('Every control of the card designer', () => {
  it('every Add button and every icon puts its item on the card', async () => {
    const user = userEvent.setup()
    show({ id: 's', kind: 'STAFF', name: 'Hand', options: { layout: card([]) } } as IdCardStyle)
    await screen.findByAltText('Front of the card as it will print')
    const add = ['Text', 'School name', 'Photo', 'Logo', 'Signature', 'Box', 'Circle', 'Line', 'QR code', 'Barcode']
    for (const b of add) await user.click(screen.getByRole('button', { name: new RegExp(`^${b}$`) }))
    await user.selectOptions(screen.getByLabelText('Add a detail'), 'BLOOD_GROUP')
    for (const icon of Object.keys(ICON_LABELS)) await user.selectOptions(screen.getByLabelText('Add an icon'), icon)
    await waitFor(() => expect(drawn().front.map((l) => l.type)).toEqual([
      'TEXT', 'FIELD', 'PHOTO', 'LOGO', 'SIGNATURE', 'RECT', 'CIRCLE', 'LINE', 'QR', 'BARCODE', 'FIELD',
      ...Object.keys(ICON_LABELS).map(() => 'ICON')]))
    expect(drawn().front.filter((l) => l.type === 'ICON').map((l) => l.icon)).toEqual(Object.keys(ICON_LABELS))
  })

  it('every setting of a selected text works: words, font, size, bold, italic, underline, the three alignments, colour, place, turn', async () => {
    const user = userEvent.setup()
    show({ id: 's', kind: 'STUDENT', name: 'Hand', options: { layout: card([item({ id: 't', type: 'TEXT', name: 'Motto', text: 'Hi', size: 8, color: '#111827', align: 'LEFT' })]) } } as IdCardStyle)
    await user.click(await screen.findByTestId('item-t'))
    await user.clear(screen.getByRole('textbox', { name: 'Text on the card' }))
    await user.type(screen.getByRole('textbox', { name: 'Text on the card' }), 'Learn')
    await user.selectOptions(screen.getByLabelText('Font'), 'NOTO_SERIF')
    await user.clear(screen.getByLabelText('Text size'))
    await user.type(screen.getByLabelText('Text size'), '12')
    for (const b of ['Bold', 'Italic', 'Underline']) await user.click(screen.getByRole('button', { name: b }))
    for (const [b, a] of [['Align right', 'RIGHT'], ['Centre', 'CENTER'], ['Align left', 'LEFT']] as const) {
      await user.click(screen.getByRole('button', { name: b }))
      await waitFor(() => expect(drawn().front[0]!.align).toBe(a))
    }
    await user.click(screen.getByRole('radio', { name: 'Text colour #7A1F2B' }))
    for (const [label, v] of [['Left', '7'], ['Top', '9'], ['Width', '30'], ['Height', '6'], ['Turn °', '15']] as const) {
      await user.clear(screen.getByLabelText(label, { exact: true }))
      await user.type(screen.getByLabelText(label, { exact: true }), v)
    }
    await waitFor(() => expect(drawn().front[0]).toMatchObject({ text: 'Learn', font: 'NOTO_SERIF', size: 12, bold: true, italic: true,
      underline: true, color: '#7A1F2B', x: 7, y: 9, w: 30, h: 6, rotation: 15 }))
  })

  it('every setting of a box, a line and a photo works: fill, border, thickness, corners, photo shape', async () => {
    const user = userEvent.setup()
    show({ id: 's', kind: 'STUDENT', name: 'Hand', options: { layout: card([
      item({ id: 'b', type: 'RECT', name: 'Box', fill: '#FFFFFF', stroke: '#111827' }),
      item({ id: 'l', type: 'LINE', name: 'Line', y: 30, stroke: '#111827', strokeWidth: 0.3 }),
      item({ id: 'p', type: 'PHOTO', name: 'Photo', y: 40, shape: 'RECT' }),
    ]) } } as IdCardStyle)
    await user.click(await screen.findByTestId('item-b'))
    await user.click(screen.getByRole('radio', { name: 'Fill #F2B705' }))
    await user.click(screen.getByRole('radio', { name: 'Border #0D2B54' }))
    await user.clear(screen.getByLabelText('Rounded corners'))
    await user.type(screen.getByLabelText('Rounded corners'), '2')
    await user.click(screen.getByTestId('item-l'))
    await user.click(screen.getByRole('radio', { name: 'Line colour #B91C1C' }))
    await user.clear(screen.getByLabelText('Border thickness'))
    await user.type(screen.getByLabelText('Border thickness'), '1')
    await user.click(screen.getByTestId('item-p'))
    await user.click(screen.getByRole('button', { name: 'Round photo' }))
    await waitFor(() => {
      const [b, l, p] = drawn().front
      expect(b).toMatchObject({ fill: '#F2B705', stroke: '#0D2B54', radius: 2 })
      expect(l).toMatchObject({ stroke: '#B91C1C', strokeWidth: 1 })
      expect(p).toMatchObject({ shape: 'CIRCLE' })
    })
  })

  it('every item button works: forward, backward, duplicate, lock, hide, delete; and undo, redo', async () => {
    const user = userEvent.setup()
    show({ id: 's', kind: 'STUDENT', name: 'Hand', options: { layout: card([
      item({ id: 'a', type: 'RECT', name: 'A', fill: '#FFFFFF' }), item({ id: 'b', type: 'RECT', name: 'B', fill: '#FFFFFF' })]) } } as IdCardStyle)
    await user.click(await screen.findByTestId('item-a'))
    await user.click(screen.getByRole('button', { name: 'Bring forward' }))
    await waitFor(() => expect(drawn().front.map((l) => l.id)).toEqual(['b', 'a']))
    await user.click(screen.getByRole('button', { name: 'Send backward' }))
    await waitFor(() => expect(drawn().front.map((l) => l.id)).toEqual(['a', 'b']))
    await user.click(screen.getByRole('button', { name: 'Lock' }))
    await waitFor(() => expect(drawn().front[0]!.locked).toBe(true))
    await user.click(screen.getByRole('button', { name: 'Unlock' }))
    await user.click(screen.getByRole('button', { name: 'Hide' }))
    await waitFor(() => expect(drawn().front[0]!.hidden).toBe(true))
    await user.click(screen.getByRole('button', { name: 'Show' }))
    await user.click(screen.getByRole('button', { name: 'Duplicate' }))
    await waitFor(() => expect(drawn().front).toHaveLength(3))
    await user.click(screen.getByRole('button', { name: 'Delete' }))
    await waitFor(() => expect(drawn().front).toHaveLength(2))
    await user.click(screen.getByRole('button', { name: 'Undo' }))
    await waitFor(() => expect(drawn().front).toHaveLength(3))
    await user.click(screen.getByRole('button', { name: 'Redo' }))
    await waitFor(() => expect(drawn().front).toHaveLength(2))
  })

  it('the ribbon on a card drawn by hand: background, font, back side and the back of the card', async () => {
    const user = userEvent.setup()
    show({ id: 's', kind: 'STUDENT', name: 'Hand', options: { layout: card([]) } } as IdCardStyle)
    const ribbon = await screen.findByRole('toolbar', { name: 'Card ribbon' })
    expect(within(ribbon).getAllByRole('group').map((g) => g.getAttribute('aria-label'))).toEqual(['Edit', 'Card'])
    await user.click(within(ribbon).getByRole('button', { name: /^Background:/ }))
    await user.click(screen.getByRole('radio', { name: 'Background #F3F4F6' }))
    await user.selectOptions(within(ribbon).getByLabelText('Card font'), 'NOTO_SERIF')
    expect(screen.getByRole('radio', { name: 'Back' })).toBeDisabled()
    await user.click(within(ribbon).getByRole('checkbox', { name: 'Print a back side' }))
    await user.click(screen.getByRole('radio', { name: 'Back' }))
    await waitFor(() => expect(drawn()).toMatchObject({ background: '#F3F4F6', font: 'NOTO_SERIF', back: [] }))
    expect(vi.mocked(api.previewIdCardStyle).mock.lastCall![2]).toBe('BACK')
  })
})

describe('A template card: nothing in two places, details as the template draws them', () => {
  const TEMPLATE = card([item({ id: 'Band', type: 'RECT', name: 'Band', fill: '#0D2B54' }),
    item({ id: 'Photo', type: 'PHOTO', name: 'Photo', y: 20, shape: 'RECT' })])
  const tStyle = { id: 's', kind: 'STUDENT', name: 'Corner shapes (student)',
    options: { base: 'T05', mainColour: '#0D2B54', details: ['ROLL_NUMBER'], layout: TEMPLATE } } as IdCardStyle

  it('details: as many as the template has rows for; the name and class are always there, not ticks; no second Add a detail', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchTemplateLayout).mockResolvedValue(TEMPLATE)
    show(tStyle)
    expect(await screen.findByText(/On the card: 1 of 3\. Name and class are always there\./)).toBeInTheDocument()
    expect(screen.queryByRole('checkbox', { name: 'Name' })).toBeNull()
    expect(screen.queryByRole('checkbox', { name: 'Class and section' })).toBeNull()
    expect(screen.queryByLabelText('Add a detail')).toBeNull()
    await user.click(screen.getByRole('checkbox', { name: 'Blood group' }))
    await waitFor(() => expect(screen.getByRole('checkbox', { name: 'Blood group' })).toBeChecked())
    await user.click(screen.getByRole('checkbox', { name: 'Valid till' }))
    await waitFor(() => expect(screen.getByRole('checkbox', { name: 'Valid till' })).toBeChecked())
    // The template has three rows: full, it says so, and a fourth swaps out the last chosen.
    expect(screen.getByTestId('details-full')).toHaveTextContent('room for 3. Tick another to swap it for Valid till')
    expect(screen.getByRole('checkbox', { name: 'Date of birth' })).toBeEnabled()
    await user.click(screen.getByRole('checkbox', { name: 'Date of birth' }))
    await waitFor(() => expect(screen.getByRole('checkbox', { name: 'Date of birth' })).toBeChecked())
    expect(screen.getByRole('checkbox', { name: 'Valid till' })).not.toBeChecked()
    expect(screen.getByRole('checkbox', { name: 'Roll number' })).toBeChecked()
  })

  it('photo shape is chosen on the ribbon only; undo takes a colour change back on the ribbon too', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchTemplateLayout).mockImplementation(async (_k, o) =>
      card([item({ id: 'Band', type: 'RECT', name: 'Band', fill: o.mainColour }), TEMPLATE.front[1]!]))
    show(tStyle)
    await user.click(await screen.findByTestId('item-Photo'))
    expect(screen.queryByRole('button', { name: 'Round photo' })).toBeNull()
    expect(screen.getByText('Photo shape: on the ribbon above.')).toBeInTheDocument()

    const ribbon = screen.getByRole('toolbar', { name: 'Card ribbon' })
    await user.click(within(ribbon).getByRole('button', { name: 'Main colour: #0D2B54' }))
    await user.click(screen.getByRole('radio', { name: 'Main colour #7A1F2B' }))
    await waitFor(() => expect(within(ribbon).getByRole('button', { name: 'Main colour: #7A1F2B' })).toBeInTheDocument())
    await waitFor(() => expect(drawn().front[0]!.fill).toBe('#7A1F2B'))
    await user.click(within(ribbon).getByRole('button', { name: 'Undo' }))
    await waitFor(() => expect(within(ribbon).getByRole('button', { name: 'Main colour: #0D2B54' })).toBeInTheDocument())
    expect(drawn().front[0]!.fill).toBe('#0D2B54')
    expect(sent().mainColour).toBe('#0D2B54')
  })
})

describe('The card while editing', () => {
  it('a click outside the card, in the grey area, leaves nothing selected: no handles over the card', async () => {
    const user = userEvent.setup()
    show({ id: 's', kind: 'STUDENT', name: 'Hand', options: { layout: card([item({ id: 'a', type: 'RECT', name: 'A', fill: '#FFFFFF' })]) } } as IdCardStyle)
    await user.click(await screen.findByTestId('item-a'))
    expect(screen.getByTestId('item-a').querySelectorAll('span').length).toBeGreaterThan(0)
    await user.click(screen.getByTestId('designer-area'))
    expect(screen.getByTestId('item-a').querySelectorAll('span')).toHaveLength(0)
    expect(screen.getByText('Select an item')).toBeInTheDocument()
    // Nothing selected: trimmed to the card, nothing past its edge shows; never a scroll bar around it.
    expect(screen.getByTestId('designer-card')).toHaveClass('overflow-hidden')
    expect(screen.getByTestId('designer-area')).toHaveClass('overflow-hidden')
    await user.click(screen.getByTestId('item-a'))
    expect(screen.getByTestId('designer-card')).not.toHaveClass('overflow-hidden')
  })

  it('an item cannot be put off the card: typed or nudged past an edge, it stops at the edge', async () => {
    const user = userEvent.setup()
    show({ id: 's', kind: 'STUDENT', name: 'Hand', options: { layout: card([item({ id: 'a', type: 'ICON', name: 'Icon', icon: 'STAR', w: 5, h: 5 })]) } } as IdCardStyle)
    await user.click(await screen.findByTestId('item-a'))
    await user.clear(screen.getByLabelText('Left', { exact: true }))
    await user.type(screen.getByLabelText('Left', { exact: true }), '-30')
    await waitFor(() => expect(drawn().front[0]!.x).toBe(0))
    await user.clear(screen.getByLabelText('Top', { exact: true }))
    await user.type(screen.getByLabelText('Top', { exact: true }), '200')
    await waitFor(() => expect(drawn().front[0]!.y).toBe(80.6)) // 85.6 tall card, 5 tall icon
    await user.click(screen.getByTestId('designer-card'))
    await user.click(screen.getByTestId('item-a'))
    await user.keyboard('{Shift>}{ArrowLeft}{/Shift}')
    expect(drawn().front[0]!.x).toBe(0)
  })
})

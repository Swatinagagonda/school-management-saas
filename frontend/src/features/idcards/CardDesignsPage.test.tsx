import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/idCardDesigns'
import type { CardDesignSummary } from '@/api/endpoints/idCardDesigns'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { CardDesignsPage, sizeLine } from './CardDesignsPage'

vi.mock('@/api/endpoints/idCardDesigns', () => ({
  fetchCardDesigns: vi.fn(),
  fetchCardDesignPreview: vi.fn(),
  fetchTryPrint: vi.fn(),
  copyCardDesign: vi.fn(),
  blankCardDesign: vi.fn(),
  makeDefaultCardDesign: vi.fn(),
  deleteCardDesign: vi.fn(),
}))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ success: vi.fn(), error: vi.fn() }) }))
vi.mock('@/lib/printPdf', () => ({ printPdf: vi.fn() }))

const designs = vi.mocked(api)

const CLASSIC: CardDesignSummary = {
  id: 'builtin-classic', name: 'Classic', description: 'The card printed before.', builtIn: true, classic: true,
  isDefault: true, portrait: true, twoSided: false, widthMm: 53.98, heightMm: 85.6,
}
const UPRIGHT: CardDesignSummary = {
  id: 'builtin-modern-upright', name: 'Modern (upright)', description: 'A colour band.', builtIn: true, classic: false,
  isDefault: false, portrait: true, twoSided: true, widthMm: 53.98, heightMm: 85.6,
}
const MINE: CardDesignSummary = {
  id: '6f1c2c6e-0000-4000-8000-000000000001', name: 'Modern (upright) (copy)', description: null, builtIn: false,
  classic: false, isDefault: false, portrait: true, twoSided: true, widthMm: 53.98, heightMm: 85.6,
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ConfirmProvider>
        <MemoryRouter><CardDesignsPage /></MemoryRouter>
      </ConfirmProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  designs.fetchCardDesigns.mockResolvedValue([CLASSIC, UPRIGHT, MINE])
  designs.fetchCardDesignPreview.mockResolvedValue('blob:preview')
})

describe('ID cards › Design (2026-11-30)', () => {
  it('lists student designs first, with the one that prints marked Default and both sides of a two-sided card', async () => {
    renderPage()

    const classic = (await screen.findByRole('heading', { name: 'Classic' })).closest('div.space-y-3') as HTMLElement
    expect(within(classic).getByText('Default')).toBeInTheDocument()
    expect(within(classic).getByRole('link', { name: /Change colour and details/ })).toHaveAttribute('href', '/id-cards/design/classic')
    expect(designs.fetchCardDesigns).toHaveBeenCalledWith('STUDENT')
    expect(await screen.findByRole('img', { name: 'Modern (upright), back, on a sample card' })).toBeInTheDocument()
  })

  it('switches to staff designs', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('tab', { name: 'Staff cards' }))
    expect(designs.fetchCardDesigns).toHaveBeenLastCalledWith('STAFF')
  })

  it('copies a ready-made design, makes one the default, and adds a blank card', async () => {
    designs.copyCardDesign.mockResolvedValue(MINE)
    designs.makeDefaultCardDesign.mockResolvedValue([CLASSIC, UPRIGHT, MINE])
    designs.blankCardDesign.mockResolvedValue({ ...MINE, name: 'Blank (sideways)', portrait: false })
    const user = userEvent.setup()
    renderPage()

    const upright = (await screen.findByRole('heading', { name: 'Modern (upright)' })).closest('div.space-y-3') as HTMLElement
    await user.click(within(upright).getByRole('button', { name: 'Copy and edit' }))
    expect(designs.copyCardDesign).toHaveBeenCalledWith('STUDENT', 'builtin-modern-upright')
    await user.click(within(upright).getByRole('button', { name: 'Make default' }))
    expect(designs.makeDefaultCardDesign).toHaveBeenCalledWith('STUDENT', 'builtin-modern-upright')
    await user.click(screen.getByRole('button', { name: 'Blank sideways' }))
    expect(designs.blankCardDesign).toHaveBeenCalledWith('STUDENT', false)
  })

  it('deletes only the school\'s own designs, after asking', async () => {
    designs.deleteCardDesign.mockResolvedValue([CLASSIC, UPRIGHT])
    const user = userEvent.setup()
    renderPage()

    expect(await screen.findByRole('button', { name: `Delete ${MINE.name}` })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Delete Modern (upright)' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: `Delete ${MINE.name}` }))
    await user.click(await screen.findByRole('button', { name: 'Delete design' }))
    expect(designs.deleteCardDesign).toHaveBeenCalledWith('STUDENT', MINE.id)
  })

  it('describes each design\'s size and sides', () => {
    expect(sizeLine(UPRIGHT)).toBe('54 × 85.6 mm · front & back')
    expect(sizeLine({ ...CLASSIC, portrait: false, widthMm: 85.6, heightMm: 53.98 })).toBe('85.6 × 54 mm · front only')
  })
})

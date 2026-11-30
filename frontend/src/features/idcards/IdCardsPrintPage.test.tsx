import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as designApi from '@/api/endpoints/idCardDesign'
import { IdCardsPrintPage } from './IdCardsPrintPage'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }),
}))
vi.mock('@/api/endpoints/idCardDesign', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/idCardDesign')>()),
  fetchSavedLooks: vi.fn(),
}))
vi.mock('@/features/students/IdCards', () => ({
  SectionIdCardsDialog: ({ look }: { look?: string }) => <p>Choosing a class and section, look {look}</p>,
  IdCardPreviewDialog: ({ target }: { target: { kind: string; look?: string } }) => <p>Preview of {target.kind}, look {target.look}</p>,
}))

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(<QueryClientProvider client={client}><MemoryRouter><IdCardsPrintPage /></MemoryRouter></QueryClientProvider>)
}

beforeEach(() => {
  vi.clearAllMocks()
  auth.permissions = ['id_card:bulk', 'staff:read']
  vi.mocked(designApi.fetchSavedLooks).mockResolvedValue({ student: 'MODERN_UPRIGHT', staff: 'CLASSIC' })
})

describe('ID cards › Print (2026-11-30)', () => {
  it('each Look dropdown starts on the look saved on the Design tab', async () => {
    renderPage()
    const looks = await screen.findAllByLabelText('Look')
    expect(looks).toHaveLength(2)
    await vi.waitFor(() => expect(looks[0]).toHaveValue('MODERN_UPRIGHT'))
    expect(looks[1]).toHaveValue('CLASSIC')
    expect(within(looks[0]!).getAllByRole('option').map((o) => o.textContent)).toEqual(['Classic', 'Modern upright', 'Modern sideways'])
  })

  it('prints a class and section, and every staff card, in the look picked for this print', async () => {
    const user = userEvent.setup()
    renderPage()
    const looks = await screen.findAllByLabelText('Look')
    await vi.waitFor(() => expect(looks[0]).toHaveValue('MODERN_UPRIGHT'))

    await user.selectOptions(looks[0]!, 'MODERN_SIDEWAYS')
    await user.click(screen.getByRole('button', { name: 'Choose class and section' }))
    expect(screen.getByText('Choosing a class and section, look MODERN_SIDEWAYS')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Staff ID cards' }))
    expect(screen.getByText('Preview of allStaff, look CLASSIC')).toBeInTheDocument()
  })

  it('shows no staff cards to someone who cannot read the staff list', async () => {
    auth.permissions = ['id_card:bulk']
    renderPage()
    expect(await screen.findByRole('button', { name: 'Choose class and section' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Staff ID cards' })).not.toBeInTheDocument()
    expect(screen.getAllByLabelText('Look')).toHaveLength(1)
  })
})

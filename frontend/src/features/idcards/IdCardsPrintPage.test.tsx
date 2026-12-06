import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academicsApi from '@/api/endpoints/academics'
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
vi.mock('@/api/endpoints/academics', () => ({ fetchClasses: vi.fn() }))
vi.mock('@/features/students/IdCards', () => ({
  IdCardPreviewDialog: ({ target }: { target: { kind: string; label?: string; look?: string; validFor?: string } }) => (
    <p>Preview of {target.kind} {target.label ?? ''}, look {target.look}, valid {target.validFor}</p>
  ),
}))
// These pages load slowly on a busy machine: a roomier limit than the default 5 seconds.
vi.setConfig({ testTimeout: 20_000 })

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(<QueryClientProvider client={client}><MemoryRouter><IdCardsPrintPage /></MemoryRouter></QueryClientProvider>)
}

beforeEach(() => {
  vi.clearAllMocks()
  auth.permissions = ['id_card:bulk', 'staff:read']
  vi.mocked(designApi.fetchSavedLooks).mockResolvedValue({ student: 'MODERN_UPRIGHT', staff: 'CLASSIC' })
  vi.mocked(academicsApi.fetchClasses).mockResolvedValue([
    { id: 'c5', name: 'Grade 5', sections: [{ id: 's5a', name: 'A' }, { id: 's5b', name: 'B' }] },
  ] as never)
})

describe('ID cards › Print (2026-12-03: choices on the tab)', () => {
  it('each Look starts on the saved look; My own picture is offered only when the school has one', async () => {
    renderPage()
    const looks = await screen.findAllByLabelText('Design')
    expect(looks).toHaveLength(2)
    await vi.waitFor(() => expect(looks[0]).toHaveValue('MODERN_UPRIGHT'))
    expect(looks[1]).toHaveValue('CLASSIC')
    expect(within(looks[0]!).getAllByRole('option').map((o) => o.textContent)).toEqual(['Classic', 'Modern upright (default)', 'Modern sideways'])
    expect(within(screen.getAllByLabelText('Valid for')[0]!).getAllByRole('option').map((o) => o.textContent))
      .toEqual(['This session', '1 year', '2 years'])
  })

  it('with the school\'s own staff picture, staff cards offer My own picture and student cards do not', async () => {
    vi.mocked(designApi.fetchSavedLooks).mockResolvedValue({ student: 'CLASSIC', staff: 'OWN_PICTURE', staffPicture: true })
    renderPage()
    const looks = await screen.findAllByLabelText('Design')
    await vi.waitFor(() => expect(looks[1]).toHaveValue('OWN_PICTURE'))
    expect(within(looks[0]!).queryByRole('option', { name: 'My own picture' })).toBeNull()
  })

  it('Print student cards needs a class and section, then prints them in the look and validity chosen', async () => {
    const user = userEvent.setup()
    renderPage()
    const print = await screen.findByRole('button', { name: 'Print student cards' })
    expect(print).toBeDisabled()
    await vi.waitFor(() => expect(screen.getByRole('option', { name: 'Grade 5' })).toBeInTheDocument())
    await user.selectOptions(screen.getByLabelText('Class'), 'c5')
    await user.selectOptions(screen.getByLabelText('Section'), 's5b')
    await user.selectOptions(screen.getAllByLabelText('Design')[0]!, 'MODERN_SIDEWAYS')
    await user.selectOptions(screen.getAllByLabelText('Valid for')[0]!, 'ONE_YEAR')
    await user.click(print)
    expect(screen.getByText('Preview of section Grade 5 B, look MODERN_SIDEWAYS, valid ONE_YEAR')).toBeInTheDocument()
  })

  it('Print staff cards prints everyone in the look and validity chosen', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.selectOptions((await screen.findAllByLabelText('Valid for'))[1]!, 'TWO_YEARS')
    await user.click(screen.getByRole('button', { name: 'Print staff cards' }))
    expect(screen.getByText(/Preview of allStaff\s*, look CLASSIC, valid TWO_YEARS/)).toBeInTheDocument()
  })

  it('the school\'s saved styles are in each Look list; a saved style that prints by default is where it starts', async () => {
    vi.mocked(designApi.fetchSavedLooks).mockResolvedValue({
      student: 'CLASSIC', staff: 'CLASSIC', studentStyle: 'st-1',
      styles: [{ id: 'st-1', kind: 'STUDENT', name: 'Prize day' }, { id: 'st-2', kind: 'STAFF', name: 'Staff gala' }],
    })
    renderPage()
    const looks = await screen.findAllByLabelText('Design')
    await vi.waitFor(() => expect(looks[0]).toHaveValue('STYLE:st-1'))
    expect(within(looks[0]!).getByRole('option', { name: 'Prize day (default)' })).toBeInTheDocument()
    expect(within(looks[0]!).queryByRole('option', { name: 'Staff gala' })).toBeNull()
    expect(within(looks[1]!).getByRole('option', { name: 'Staff gala' })).toBeInTheDocument()
  })

  it('shows no staff cards to someone who cannot read the staff list', async () => {
    auth.permissions = ['id_card:bulk']
    renderPage()
    expect(await screen.findByRole('button', { name: 'Print student cards' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Print staff cards' })).not.toBeInTheDocument()
    expect(screen.getAllByLabelText('Design')).toHaveLength(1)
  })
})

describe('ID cards › Print, step 8 (2026-12-05): Student and Staff panels side by side', () => {
  it('two panels, each with its own choices; ready-made designs and my saved styles in separate groups', async () => {
    vi.mocked(designApi.fetchSavedLooks).mockResolvedValue({
      student: 'CLASSIC', staff: 'MODERN_SIDEWAYS',
      styles: [{ id: 'st-1', kind: 'STUDENT', name: 'Prize day' }, { id: 'st-2', kind: 'STAFF', name: 'Staff gala' }],
    })
    renderPage()
    const student = (await screen.findByText('Student cards')).closest('.rounded-xl') as HTMLElement
    expect(screen.getByText('Staff cards')).toBeInTheDocument()
    const designs = await screen.findAllByLabelText('Design')
    await vi.waitFor(() => expect(designs[1]).toHaveValue('MODERN_SIDEWAYS'))
    const groups = within(designs[0]!).getAllByRole('group').map((g) => g.getAttribute('label'))
    expect(groups).toEqual(['Ready-made designs', 'My saved styles'])
    expect(within(designs[1]!).getByRole('option', { name: 'Modern sideways (default)' })).toBeInTheDocument()
    expect(within(designs[1]!).getByRole('option', { name: 'Staff gala' })).toBeInTheDocument()
    expect(student.textContent).not.toMatch(/QR|barcode/i)
  })

  it('without saved styles there is no empty "My saved styles" group', async () => {
    renderPage()
    const designs = await screen.findAllByLabelText('Design')
    await vi.waitFor(() => expect(designs[0]).toHaveValue('MODERN_UPRIGHT'))
    expect(within(designs[0]!).getAllByRole('group').map((g) => g.getAttribute('label'))).toEqual(['Ready-made designs'])
  })

  it('each panel prints in its own saved style', async () => {
    vi.mocked(designApi.fetchSavedLooks).mockResolvedValue({
      student: 'CLASSIC', staff: 'CLASSIC',
      styles: [{ id: 'st-1', kind: 'STUDENT', name: 'Prize day' }, { id: 'st-2', kind: 'STAFF', name: 'Staff gala' }],
    })
    const user = userEvent.setup()
    renderPage()
    await vi.waitFor(() => expect(screen.getByRole('option', { name: 'Grade 5' })).toBeInTheDocument())
    await user.selectOptions(screen.getByLabelText('Class'), 'c5')
    await user.selectOptions(screen.getByLabelText('Section'), 's5a')
    const designs = screen.getAllByLabelText('Design')
    await user.selectOptions(designs[0]!, 'STYLE:st-1')
    await user.selectOptions(designs[1]!, 'STYLE:st-2')
    await user.click(screen.getByRole('button', { name: 'Print student cards' }))
    expect(screen.getByText('Preview of section Grade 5 A, look STYLE:st-1, valid SESSION')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Print staff cards' }))
    expect(screen.getByText(/Preview of allStaff\s*, look STYLE:st-2, valid SESSION/)).toBeInTheDocument()
  })
})

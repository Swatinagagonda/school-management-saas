import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/hiring'
import { StaffLettersCard } from './StaffLettersCard'

vi.mock('@/api/endpoints/hiring', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/hiring')>()),
  fetchStaffLetters: vi.fn(), issueJoiningLetter: vi.fn(), fetchLetterPdf: vi.fn(),
}))
vi.mock('@/lib/printPdf', () => ({ printPdf: vi.fn() }))
Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:preview'), revokeObjectURL: vi.fn() })

const offer: api.Letter = { id: 'l1', kind: 'OFFER', serial: 'OFFER-2026-0001', issuedOn: '2026-12-10', issuedBy: 'Meena Rao', joiningOn: '2026-12-16', canOpen: false }
const joining: api.Letter = { id: 'l2', kind: 'JOINING', serial: 'JOIN-2026-0001', issuedOn: '2026-12-16', issuedBy: 'Meena Rao', joiningOn: '2026-12-16', canOpen: true }

function show(working = true) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><StaffLettersCard staffId="s9" name="ಅನನ್ಯ ರಾವ್" working={working} /></QueryClientProvider>)
}

beforeEach(() => vi.clearAllMocks())

/* Owner, 2026-12-16, step H4: joining letters from the staff page. */
describe('Hiring letters on the staff page', () => {
  it('issues a joining letter with its optional lines, lists it, and opens it to check; the offer letter needs the pay permission', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchStaffLetters).mockResolvedValue([offer])
    vi.mocked(api.issueJoiningLetter).mockResolvedValue([joining, offer])
    vi.mocked(api.fetchLetterPdf).mockResolvedValue({ blob: new Blob(['%PDF']), fileName: 'Joining-letter-JOIN-2026-0001.pdf' })
    show()
    expect(await screen.findByText('OFFER-2026-0001')).toBeInTheDocument()
    expect(screen.getByText('Opens with the offered pay permission')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Joining letter' }))
    const dialog = screen.getByRole('dialog')
    await user.type(within(dialog).getByLabelText('Reporting to'), 'The Principal')
    await user.click(within(dialog).getByRole('button', { name: 'Issue joining letter' }))
    await waitFor(() => expect(api.issueJoiningLetter).toHaveBeenCalledWith('s9', { reportingTo: 'The Principal', workingHours: undefined, note: undefined }))
    expect(await screen.findByText('JOIN-2026-0001')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Open JOIN-2026-0001' }))
    await waitFor(() => expect(api.fetchLetterPdf).toHaveBeenCalledWith('l2'))
    expect(await screen.findByRole('dialog', { name: 'Check before printing' })).toBeInTheDocument()
  })

  it('no joining letter for someone who is not working here now', async () => {
    vi.mocked(api.fetchStaffLetters).mockResolvedValue([])
    show(false)
    expect(await screen.findByText('No letters yet.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Joining letter' })).toBeNull()
  })
})

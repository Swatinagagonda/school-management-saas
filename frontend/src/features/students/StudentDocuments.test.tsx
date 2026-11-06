import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { useState } from 'react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as documentsApi from '@/api/endpoints/documents'
import type { StudentDocument } from '@/api/types'
import { AdmissionDocuments, type AdmissionDocumentChoices } from './AdmissionDocuments'
import { StudentDocumentsCard } from './StudentDocumentsCard'

const auth = vi.hoisted(() => ({ permissions: ['student:read', 'student:update'] as string[] }))
vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }) }))
vi.mock('@/api/endpoints/documents', () => ({
  fetchStudentDocuments: vi.fn(),
  fetchDocumentTypes: vi.fn(),
  receiveDocument: vi.fn(),
  returnDocument: vi.fn(),
}))

const row = (id: string, name: string, over: Partial<StudentDocument> = {}): StudentDocument => ({
  documentTypeId: id, name, archived: false, status: 'NOT_RECEIVED', original: null,
  receivedOn: null, receivedBy: null, returnedOn: null, returnedBy: null, ...over,
})
const tc = row('tc', 'Previous school TC', { status: 'RECEIVED', original: true, receivedOn: '2026-06-01', receivedBy: 'Meena Rao' })
const photos = row('ph', 'Photos', { status: 'RECEIVED', original: false, receivedOn: '2026-06-01', receivedBy: 'Meena Rao' })
const birth = row('bc', 'Birth certificate')

function renderIt(node: React.ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(<QueryClientProvider client={client}><MemoryRouter>{node}</MemoryRouter></QueryClientProvider>)
}

beforeEach(() => {
  vi.resetAllMocks()
  auth.permissions = ['student:read', 'student:update']
  vi.mocked(documentsApi.fetchStudentDocuments).mockResolvedValue([tc, photos, birth])
})

describe("A student's Documents card", () => {
  it('shows what was received, original or copy, when and by whom; a missing one can be received later', async () => {
    vi.mocked(documentsApi.receiveDocument).mockResolvedValue([tc, photos, { ...birth, status: 'RECEIVED', original: false, receivedOn: '2026-11-06', receivedBy: 'Meena Rao' }])
    const user = userEvent.setup()
    renderIt(<StudentDocumentsCard studentId="st1" hasLeft={false} />)

    expect(await screen.findByText('Original · received 01-06-2026 by Meena Rao')).toBeInTheDocument()
    expect(screen.getByText('Not received yet')).toBeInTheDocument()
    expect(screen.queryByTestId('originals-to-return')).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Receive' }))
    await user.click(screen.getByRole('radio', { name: 'Copy' }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(documentsApi.receiveDocument).toHaveBeenCalledWith('st1', 'bc', expect.objectContaining({ original: false }))
    expect(await screen.findByText('Copy · received 06-11-2026 by Meena Rao')).toBeInTheDocument()
  })

  it('when the student has left, lists the originals to return first, each with Returned; copies are not listed', async () => {
    vi.mocked(documentsApi.returnDocument).mockResolvedValue([{ ...tc, status: 'RETURNED', returnedOn: '2026-11-06', returnedBy: 'Meena Rao' }, photos, birth])
    const user = userEvent.setup()
    renderIt(<StudentDocumentsCard studentId="st1" hasLeft />)

    const box = within(await screen.findByTestId('originals-to-return'))
    expect(box.getAllByRole('listitem').map((li) => li.textContent)).toEqual([expect.stringContaining('Previous school TC')])
    await user.click(box.getByRole('button', { name: 'Returned' }))
    expect(documentsApi.returnDocument).toHaveBeenCalledWith('st1', 'tc')
    expect(await screen.findByText(/returned 06-11-2026 by Meena Rao/)).toBeInTheDocument()
  })

  it('someone who only views students sees the record, without the buttons', async () => {
    auth.permissions = ['student:read']
    renderIt(<StudentDocumentsCard studentId="st1" hasLeft />)
    await screen.findByText('Not received yet')
    expect(screen.queryByRole('button', { name: /Receive|Returned|Change/ })).not.toBeInTheDocument()
  })
})

describe('The admission form: Documents received', () => {
  it('ticks what was handed in, as original or copy', async () => {
    vi.mocked(documentsApi.fetchDocumentTypes).mockResolvedValue([
      { id: 'tc', name: 'Previous school TC', displayOrder: 1 },
      { id: 'bc', name: 'Birth certificate', displayOrder: 2 },
    ])
    const seen: AdmissionDocumentChoices[] = []
    function Harness() {
      const [value, setValue] = useState<AdmissionDocumentChoices>({})
      seen.push(value)
      return <AdmissionDocuments value={value} onChange={setValue} />
    }
    const user = userEvent.setup()
    renderIt(<Harness />)

    await user.click(await screen.findByRole('checkbox', { name: 'Previous school TC' }))
    await user.click(screen.getByRole('checkbox', { name: 'Birth certificate' }))
    await user.click(within(screen.getByRole('radiogroup', { name: 'Birth certificate: original or copy' })).getByRole('radio', { name: 'Copy' }))
    expect(seen.at(-1)).toEqual({ tc: 'original', bc: 'copy' })
  })
})

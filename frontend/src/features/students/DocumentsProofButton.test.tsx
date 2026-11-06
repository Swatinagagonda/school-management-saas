import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as documentsApi from '@/api/endpoints/documents'
import * as pdfApi from '@/api/endpoints/studentPdfs'
import type { StudentDocument } from '@/api/types'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { DocumentsProofButton } from './DocumentsProofButton'

/* "Documents received (PDF)" (owner, 2026-11-06): once one document is in. Written, not run. */

vi.mock('@/api/endpoints/documents', () => ({ fetchStudentDocuments: vi.fn() }))
vi.mock('@/api/endpoints/studentPdfs', () => ({ downloadDocumentsProof: vi.fn(() => Promise.resolve()) }))

const docs = vi.mocked(documentsApi)

const row = (status: string): StudentDocument =>
  ({ documentTypeId: status, name: status, archived: false, status, original: null, receivedOn: null, receivedBy: null, returnedOn: null, returnedBy: null }) as never

function renderButton() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <DocumentsProofButton studentId="st-1" name="Asha Rao" />
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => vi.resetAllMocks())

describe('Documents received (PDF)', () => {
  it('is hidden until a document is received', async () => {
    docs.fetchStudentDocuments.mockResolvedValue([row('NOT_RECEIVED')])
    renderButton()
    await waitFor(() => expect(docs.fetchStudentDocuments).toHaveBeenCalled())
    expect(screen.queryByRole('button', { name: 'Documents received (PDF)' })).not.toBeInTheDocument()
  })

  it('shows once one is in, and downloads the proof', async () => {
    docs.fetchStudentDocuments.mockResolvedValue([row('RECEIVED'), row('NOT_RECEIVED')])
    const user = userEvent.setup()
    renderButton()
    await user.click(await screen.findByRole('button', { name: 'Documents received (PDF)' }))
    expect(pdfApi.downloadDocumentsProof).toHaveBeenCalledWith('st-1')
  })
})

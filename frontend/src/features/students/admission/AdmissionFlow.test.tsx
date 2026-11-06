import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as documentsApi from '@/api/endpoints/documents'
import * as pdfApi from '@/api/endpoints/studentPdfs'
import * as studentsApi from '@/api/endpoints/students'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { AdmissionDocumentsStep } from './AdmissionDocumentsStep'
import { AdmissionDonePage } from './AdmissionDonePage'

/* The admission steps 2 and 3 (owner, 2026-11-06). Written, not run. */

vi.mock('@/api/endpoints/students', () => ({ fetchStudent: vi.fn() }))
vi.mock('@/api/endpoints/documents', () => ({
  fetchDocumentTypes: vi.fn(),
  fetchStudentDocuments: vi.fn(),
  receiveDocument: vi.fn(),
}))
vi.mock('@/api/endpoints/studentPdfs', () => ({
  downloadAdmissionFormPdf: vi.fn(() => Promise.resolve()),
  downloadDocumentsProof: vi.fn(() => Promise.resolve()),
}))

const STUDENT = { id: 'st-21', fullName: 'Nikhil Iyer', admissionNumber: 'ADM-2026-000021', status: 'ACTIVE' }

function Where() {
  return <p data-testid="where">{useLocation().pathname}</p>
}

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter initialEntries={[path]}>
            <Routes>
              <Route path="/students/admit/:id/documents" element={<AdmissionDocumentsStep />} />
              <Route path="/students/admit/:id/done" element={<><AdmissionDonePage /><Where /></>} />
            </Routes>
          </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(studentsApi.fetchStudent).mockResolvedValue(STUDENT as never)
  vi.mocked(documentsApi.fetchDocumentTypes).mockResolvedValue([{ id: 'tc', name: 'Previous school TC', displayOrder: 1 }] as never)
  vi.mocked(documentsApi.fetchStudentDocuments).mockResolvedValue([])
})

describe('Admission steps', () => {
  it('step 2 saves the ticked documents and goes on to Done', async () => {
    vi.mocked(documentsApi.receiveDocument).mockResolvedValue([] as never)
    const user = userEvent.setup()
    renderAt('/students/admit/st-21/documents')

    await user.click(await screen.findByRole('checkbox', { name: 'Previous school TC' }))
    await user.click(screen.getByRole('button', { name: 'Save 1 and continue' }))
    await waitFor(() => expect(documentsApi.receiveDocument).toHaveBeenCalledWith('st-21', 'tc', { original: true }))
    expect(await screen.findByTestId('where')).toHaveTextContent('/students/admit/st-21/done')
  })

  it('step 2 can be skipped', async () => {
    const user = userEvent.setup()
    renderAt('/students/admit/st-21/documents')
    await user.click(await screen.findByRole('button', { name: 'Skip for now' }))
    expect(await screen.findByTestId('where')).toHaveTextContent('/students/admit/st-21/done')
    expect(documentsApi.receiveDocument).not.toHaveBeenCalled()
  })

  it('Done offers the admission form, the ID card, and the document receipt only when one was received', async () => {
    const user = userEvent.setup()
    renderAt('/students/admit/st-21/done')

    expect(await screen.findByRole('heading', { name: 'Nikhil Iyer is admitted' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Download admission form' }))
    expect(pdfApi.downloadAdmissionFormPdf).toHaveBeenCalledWith('st-21')
    expect(screen.getByRole('button', { name: 'Download ID card' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Download document receipt' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Admit another student/ })).toHaveAttribute('href', '/students/new')
  })

  it('Done shows the document receipt once a document was received', async () => {
    vi.mocked(documentsApi.fetchStudentDocuments).mockResolvedValue([{ documentTypeId: 'tc', status: 'RECEIVED' }] as never)
    renderAt('/students/admit/st-21/done')
    expect(await screen.findByRole('button', { name: 'Download document receipt' })).toBeInTheDocument()
  })
})

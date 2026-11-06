import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as clientApi from '@/api/client'
import * as pdfApi from '@/api/endpoints/studentPdfs'
import * as studentsApi from '@/api/endpoints/students'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { AdmissionFormPrintPage } from './print/AdmissionFormPrintPage'

/* One "Admission form" button; the receipt PDF beside Print on its screen (owner, 2026-11-06). Written, not run. */

vi.mock('@/api/endpoints/students', () => ({ fetchAdmissionForm: vi.fn() }))
vi.mock('@/api/endpoints/studentPdfs', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/studentPdfs')>()),
  downloadAdmissionReceipt: vi.fn(() => Promise.resolve()),
}))
vi.mock('@/api/client', async (original) => ({
  ...(await original<typeof import('@/api/client')>()),
  fetchImageDataUrl: vi.fn(() => Promise.resolve(null)),
}))

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(clientApi.fetchImageDataUrl).mockResolvedValue(null as never)
  vi.mocked(studentsApi.fetchAdmissionForm).mockResolvedValue({
    student: { id: 'st-1', fullName: 'Aarav Sharma', admissionNumber: 'ADM-1', guardians: [] },
    school: { name: 'Demo Valley Public School', hasLogo: false, currency: 'INR' },
  } as never)
})

describe('Admission papers', () => {
  it('the admission form screen has the receipt PDF beside Print', async () => {
    const user = userEvent.setup()
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <ToastProvider>
          <MemoryRouter initialEntries={['/print/admission-form/st-1']}>
            <Routes>
              <Route path="/print/admission-form/:id" element={<AdmissionFormPrintPage />} />
            </Routes>
          </MemoryRouter>
        </ToastProvider>
      </QueryClientProvider>,
    )
    await user.click(await screen.findByRole('button', { name: 'Admission receipt (PDF)' }))
    expect(pdfApi.downloadAdmissionReceipt).toHaveBeenCalledWith('st-1')
    expect(screen.getByRole('button', { name: 'Print' })).toBeInTheDocument()
  })
})

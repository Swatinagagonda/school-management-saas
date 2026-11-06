import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as documentsApi from '@/api/endpoints/documents'
import * as pdfApi from '@/api/endpoints/studentPdfs'
import * as staffApi from '@/api/endpoints/staff'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { JoiningDocumentsStep } from './JoiningDocumentsStep'
import { JoiningDonePage } from './JoiningDonePage'

/* Adding a staff member in four steps (owner, 2026-11-07). Written, not run. */

const perms = vi.hoisted(() => ({ list: ['staff_document:manage', 'academics:manage'] }))
vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: (p: string) => perms.list.includes(p) }) }))
vi.mock('@/api/endpoints/staff', () => ({ fetchStaffMember: vi.fn() }))
vi.mock('@/api/endpoints/documents', () => ({
  fetchDocumentTypes: vi.fn(),
  fetchStaffDocuments: vi.fn(),
  receiveStaffDocument: vi.fn(),
}))
vi.mock('@/api/endpoints/studentPdfs', () => ({
  downloadJoiningForm: vi.fn(() => Promise.resolve()),
  downloadStaffDocumentsProof: vi.fn(() => Promise.resolve()),
}))

const KAVITHA = {
  id: 'sf-16', fullName: 'Kavitha Rao', firstName: 'Kavitha', employeeNumber: 'EMP-2026-000016', designation: 'TGT Science',
  staffType: 'TEACHING', status: 'ACTIVE', hasLogin: true, loginEmail: 'kavitha@school.test',
}

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter initialEntries={[path]}>
            <Routes>
              <Route path="/staff/join/:id/documents" element={<JoiningDocumentsStep />} />
              <Route path="/staff/join/:id/classes" element={<p>Classes step</p>} />
              <Route path="/staff/join/:id/done" element={<JoiningDonePage />} />
            </Routes>
          </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  perms.list = ['staff_document:manage', 'academics:manage']
  vi.mocked(staffApi.fetchStaffMember).mockResolvedValue(KAVITHA as never)
  vi.mocked(documentsApi.fetchDocumentTypes).mockResolvedValue([{ id: 'pan', name: 'PAN card', displayOrder: 1 }] as never)
  vi.mocked(documentsApi.fetchStaffDocuments).mockResolvedValue([])
})

describe('Adding a staff member', () => {
  it('step 2 uses the Staff list, saves to the staff member, and goes on to Classes and subjects for a teacher', async () => {
    vi.mocked(documentsApi.receiveStaffDocument).mockResolvedValue([] as never)
    const user = userEvent.setup()
    renderAt('/staff/join/sf-16/documents')

    await user.click(await screen.findByRole('checkbox', { name: 'PAN card' }))
    expect(documentsApi.fetchDocumentTypes).toHaveBeenCalledWith('STAFF')
    await user.click(screen.getByRole('button', { name: 'Save 1 and continue' }))
    expect(documentsApi.receiveStaffDocument).toHaveBeenCalledWith('sf-16', 'pan', { original: true })
    expect(await screen.findByText('Classes step')).toBeInTheDocument()
  })

  it('Done offers the joining form, the ID card and the sign-in details; the receipt only once one is in', async () => {
    const user = userEvent.setup()
    renderAt('/staff/join/sf-16/done')

    expect(await screen.findByRole('heading', { name: 'Kavitha Rao has joined' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Download joining form' }))
    expect(pdfApi.downloadJoiningForm).toHaveBeenCalledWith('sf-16')
    expect(screen.getByRole('button', { name: 'Download staff ID card' })).toBeInTheDocument()
    expect(screen.getByText('kavitha@school.test')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Download document receipt' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Add another staff member/ })).toHaveAttribute('href', '/staff/new')
  })
})

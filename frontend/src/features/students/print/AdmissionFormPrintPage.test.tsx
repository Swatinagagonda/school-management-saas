import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as clientApi from '@/api/client'
import * as studentsApi from '@/api/endpoints/students'
import type { AdmissionFormPrint } from '@/api/types'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { AdmissionFormPrintPage } from './AdmissionFormPrintPage'

vi.mock('@/api/endpoints/students', () => ({ fetchAdmissionForm: vi.fn() }))
vi.mock('@/api/client', async (original) => ({
  ...(await original<typeof import('@/api/client')>()),
  fetchImageDataUrl: vi.fn(),
}))

const FORM: AdmissionFormPrint = {
  letterhead: { name: 'Green Valley School', address: '12 MG Road', city: 'Bengaluru', phone: '+91 80 1234 5678', hasLogo: true, currency: 'INR' },
  student: {
    id: 'st1', admissionNumber: 'ADM-2026-000004', firstName: 'Meera', lastName: 'Iyer', fullName: 'Meera Iyer',
    dateOfBirth: '2015-06-15', age: 11, gender: 'FEMALE', bloodGroup: 'B+', nationality: 'Indian',
    previousSchool: 'Little Flower Nursery', address: '4 Park Street', city: 'Bengaluru', admissionDate: '2026-10-20',
    status: 'ACTIVE', createdAt: '2026-10-20T04:30:00Z', updatedAt: '2026-10-20T04:30:00Z',
    guardians: [
      { id: 'g1', firstName: 'Lata', lastName: 'Iyer', fullName: 'Lata Iyer', phone: '+91 98450 11111', occupation: 'Teacher',
        relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true, alertsOptOut: false, whatsappAgreedOn: null },
      { id: 'g2', firstName: 'Ravi', lastName: 'Iyer', fullName: 'Ravi Iyer', phone: '+91 98450 22222',
        relationship: 'FATHER', primary: false, emergencyContact: false, canPickup: true, alertsOptOut: false, whatsappAgreedOn: null },
    ],
  },
  className: 'Grade 5', sectionName: 'A', rollNumber: '7', sessionName: '2026-27', printedOn: '2026-10-20',
}

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      {/* The receipt PDF button beside Print reports through toasts (2026-11-06). */}
      <ToastProvider>
        <MemoryRouter initialEntries={[path]}>
          <Routes>
            <Route path="/print/admission-form/:id" element={<AdmissionFormPrintPage />} />
          </Routes>
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(clientApi.fetchImageDataUrl).mockResolvedValue('data:image/png;base64,AAAA')
})

describe('AdmissionFormPrintPage', () => {
  it("prints the school's header and logo, the student, this session's class, both parents and the signature lines", async () => {
    vi.mocked(studentsApi.fetchAdmissionForm).mockResolvedValue(FORM)
    renderAt('/print/admission-form/st1')

    const form = await screen.findByRole('region', { name: 'Admission form for Meera Iyer' })
    expect(studentsApi.fetchAdmissionForm).toHaveBeenCalledWith('st1')
    expect(within(form).getByText('Green Valley School')).toBeInTheDocument()
    // The logo is decorative (alt=""), so it is found as an element, not by role.
    await waitFor(() => expect(form.querySelector('img')).toHaveAttribute('src', 'data:image/png;base64,AAAA'))
    expect(within(form).getByText('ADM-2026-000004')).toBeInTheDocument()
    // Dates as the receipts print them.
    expect(within(form).getByText('15/06/2015')).toBeInTheDocument()
    expect(within(form).getByText('Grade 5, Section A')).toBeInTheDocument()
    expect(within(form).getByText('Little Flower Nursery')).toBeInTheDocument()

    const rows = within(form).getAllByRole('row')
    expect(rows[1]).toHaveTextContent('MotherLata Iyer+91 98450 11111TeacherPrimary contact, Emergency contact, May collect')
    expect(rows[2]).toHaveTextContent('FatherRavi Iyer+91 98450 22222—May collect')

    expect(within(form).getByText('Signature of parent or guardian')).toBeInTheDocument()
    expect(within(form).getByText('Signature of the principal')).toBeInTheDocument()
    // No photo on file: a box to paste one in, not an empty hole.
    expect(within(form).getByText('Paste a passport photo')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Print' })).toBeEnabled()
  })

  it('a student not yet placed says so, and every missing detail prints as a dash', async () => {
    vi.mocked(studentsApi.fetchAdmissionForm).mockResolvedValue({
      ...FORM, className: null, sectionName: null, rollNumber: null, sessionName: null,
      student: { ...FORM.student, bloodGroup: undefined, religion: undefined, guardians: [] },
    })
    renderAt('/print/admission-form/st1')

    const form = await screen.findByRole('region', { name: 'Admission form for Meera Iyer' })
    expect(within(form).getByText('Not yet placed')).toBeInTheDocument()
    expect(within(form).getByText('None on record.')).toBeInTheDocument()
    expect(within(form).getAllByText('—').length).toBeGreaterThanOrEqual(3)
  })
})

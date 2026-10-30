import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/enquiries'
import type { Enquiry, EnquiryCounts, PageResponse } from '@/api/types'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { localToday } from '@/lib/dates'
import { EnquiriesCard } from './EnquiriesCard'
import { visitLine } from './labels'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }),
}))
vi.mock('@/api/endpoints/enquiries', () => ({
  fetchEnquiries: vi.fn(),
  fetchEnquiryCounts: vi.fn(),
  fetchEnquiry: vi.fn(),
  createEnquiry: vi.fn(),
  updateEnquiry: vi.fn(),
  changeEnquiryStatus: vi.fn(),
}))
vi.mock('@/api/endpoints/academics', () => ({ fetchClasses: vi.fn().mockResolvedValue([]) }))

const mocked = vi.mocked(api)
const today = localToday()

function enquiry(over: Partial<Enquiry>): Enquiry {
  return {
    id: 'e1', enquiryNumber: 'ENQ-2026-000001', status: 'NEW', source: 'WALK_IN',
    childFirstName: 'Meera', childLastName: 'Iyer', dateOfBirth: null, gender: null, classId: 'c5', className: 'Grade 5',
    parentFirstName: 'Lata', parentLastName: 'Iyer', relationship: 'MOTHER', phone: '+91 98450 11111', email: null,
    notes: null, visitOn: null, visitTime: null, closedReason: null, studentId: null, studentAdmissionNumber: null,
    createdAt: '2026-10-20T04:30:00Z', statusChangedAt: '2026-10-20T04:30:00Z', ...over,
  }
}

const TARA = enquiry({ id: 'e2', childFirstName: 'Tara', childLastName: 'Rao', parentFirstName: 'Uma', parentLastName: 'Rao', phone: '+91 98450 44444', status: 'VISIT_BOOKED', visitOn: today, visitTime: '10:30:00' })
const MEERA = enquiry({})
const COUNTS: EnquiryCounts = { byStatus: { NEW: 4, CONTACTED: 2, VISIT_BOOKED: 1, ADMITTED: 3, CLOSED: 1 }, open: 7 }

function page(content: Enquiry[], totalElements = content.length): PageResponse<Enquiry> {
  return { content, page: 0, size: 5, totalElements, totalPages: 1, first: true, last: true }
}

function renderCard() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <MemoryRouter>
          <EnquiriesCard />
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  mocked.fetchEnquiries.mockResolvedValue(page([TARA, MEERA], 7))
  mocked.fetchEnquiryCounts.mockResolvedValue(COUNTS)
})

describe('The dashboard enquiries card', () => {
  it('for the office: open ones only, the counts, a booked visit first with its day, Record enquiry, and how many more', async () => {
    auth.permissions = ['enquiry:read', 'enquiry:manage', 'student:create']
    renderCard()

    const card = await screen.findByTestId('enquiries-card')
    expect(mocked.fetchEnquiries).toHaveBeenCalledWith({ open: true, size: 5 })
    expect(await within(card).findByText('New 4 · Contacted 2 · Visit booked 1')).toBeInTheDocument()
    expect(within(card).getByRole('heading', { name: 'Enquiries 7 open' })).toBeInTheDocument()
    const rows = within(within(card).getByRole('list', { name: 'Open enquiries' })).getAllByRole('button')
    expect(rows.map((r) => r.getAttribute('aria-label'))).toEqual(['Tara Rao, Visit booked, Visit today 10:30', 'Meera Iyer, New'])
    expect(within(card).getByText('Lata Iyer · +91 98450 11111', { exact: false })).toBeInTheDocument()
    expect(within(card).getByRole('link', { name: '5 more open' })).toHaveAttribute('href', '/enquiries')
    expect(within(card).getByRole('link', { name: 'See all enquiries' })).toHaveAttribute('href', '/enquiries')
    expect(within(card).getByRole('button', { name: 'Record enquiry' })).toBeInTheDocument()
  })

  it('Record enquiry opens the form on the dashboard', async () => {
    const user = userEvent.setup()
    auth.permissions = ['enquiry:read', 'enquiry:manage']
    renderCard()
    await user.click(await screen.findByRole('button', { name: 'Record enquiry' }))
    expect(await screen.findByRole('dialog')).toBeInTheDocument()
  })

  it('for the principal: no Record button, and a row opens the enquiry to read, with no Edit', async () => {
    const user = userEvent.setup()
    auth.permissions = ['enquiry:read']
    mocked.fetchEnquiry.mockResolvedValue(MEERA)
    renderCard()

    const card = await screen.findByTestId('enquiries-card')
    await user.click(await within(card).findByRole('button', { name: 'Meera Iyer, New' }))
    const dialog = await screen.findByRole('dialog')
    expect(mocked.fetchEnquiry).toHaveBeenCalledWith('e1')
    expect(await within(dialog).findByRole('heading', { name: 'Meera Iyer' })).toBeInTheDocument()
    expect(within(dialog).queryByRole('button', { name: 'Edit details' })).not.toBeInTheDocument()
    expect(within(card).queryByRole('button', { name: 'Record enquiry' })).not.toBeInTheDocument()
  })

  it('nothing open: a short line, no counts', async () => {
    auth.permissions = ['enquiry:read']
    mocked.fetchEnquiries.mockResolvedValue(page([]))
    mocked.fetchEnquiryCounts.mockResolvedValue({ byStatus: { NEW: 0, CONTACTED: 0, VISIT_BOOKED: 0, ADMITTED: 2, CLOSED: 1 }, open: 0 })
    renderCard()
    expect(await screen.findByText('No open enquiries.')).toBeInTheDocument()
    expect(screen.queryByText(/^New 0/)).not.toBeInTheDocument()
  })

  it('the visit reads as today, tomorrow, a day, or a missed day; nothing unless booked', () => {
    const on = (visitOn: string, visitTime: string | null = null) => visitLine({ status: 'VISIT_BOOKED', visitOn, visitTime }, '2026-10-30')
    expect(on('2026-10-30', '09:00:00')).toBe('Visit today 09:00')
    expect(on('2026-10-31')).toBe('Visit tomorrow')
    expect(on('2026-11-05', '11:15:00')).toBe('Visit 05-11-2026 11:15')
    expect(on('2026-10-28')).toBe('Visit was 28-10-2026')
    expect(visitLine({ status: 'NEW', visitOn: null, visitTime: null }, '2026-10-30')).toBeNull()
  })
})

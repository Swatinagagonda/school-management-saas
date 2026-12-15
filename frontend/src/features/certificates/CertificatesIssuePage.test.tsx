import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academics from '@/api/endpoints/academics'
import * as api from '@/api/endpoints/certificates'
import * as students from '@/api/endpoints/students'
import { CertificatesIssuePage } from './CertificatesIssuePage'

vi.mock('@/api/endpoints/certificates', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/certificates')>()),
  issueCertificates: vi.fn(), downloadCertificates: vi.fn(),
}))
vi.mock('@/api/endpoints/academics', () => ({ fetchSections: vi.fn() }))
vi.mock('@/api/endpoints/students', () => ({ fetchStudents: vi.fn() }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ success: vi.fn(), error: vi.fn() }) }))

const kid = (id: string, fullName: string) => ({ id, fullName, admissionNumber: `ADM-${id}`, firstName: fullName, lastName: '' })

function show() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><MemoryRouter><CertificatesIssuePage /></MemoryRouter></QueryClientProvider>)
}

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(academics.fetchSections).mockResolvedValue([{ id: 'sec-a', displayName: 'Grade 5 - A' }] as never)
  vi.mocked(students.fetchStudents).mockResolvedValue({ content: [kid('s1', 'Asha Rao'), kid('s2', 'ಅನನ್ಯ ರಾವ್'), kid('s3', 'Ravi K')] } as never)
})

/* Owner, 2026-12-13, step C2: nothing is issued until the office confirms. */
describe('Issue certificates', () => {
  it('offers the five awards, not yet 100% Attendance (next step, from the attendance records)', async () => {
    show()
    const awards = await screen.findByRole('radiogroup', { name: 'Award' })
    expect(within(awards).getAllByRole('radio').map((r) => r.textContent)).toEqual([
      expect.stringContaining('Student of the Class'), expect.stringContaining('Academic Excellence'),
      expect.stringContaining('Most Improved Student'), expect.stringContaining('Good Citizenship'),
      expect.stringContaining('Your own award')])
    expect(screen.queryByText('100% Attendance')).toBeNull()
  })

  it('class, ticks, own lines, then a review; only Confirm issues, all at once; then Print all', async () => {
    const user = userEvent.setup()
    vi.mocked(api.issueCertificates).mockResolvedValue([
      { id: 'c1', studentName: 'Asha Rao', title: 'Good Citizenship', serial: 'CERT-2026-0001' },
      { id: 'c2', studentName: 'ಅನನ್ಯ ರಾವ್', title: 'Good Citizenship', serial: 'CERT-2026-0002' },
    ] as never)
    vi.mocked(api.downloadCertificates).mockResolvedValue()
    show()
    await user.click(await screen.findByRole('radio', { name: /Good Citizenship/ }))
    await user.type(screen.getByLabelText('One short line for every certificate (if you like)'), 'For helping others.')
    await user.selectOptions(await screen.findByLabelText('Class and section'), 'sec-a')
    await user.click(await screen.findByRole('checkbox', { name: /Asha Rao/ }))
    await user.click(screen.getByRole('checkbox', { name: /ಅನನ್ಯ ರಾವ್/ }))
    await user.type(screen.getByLabelText('Own line for ಅನನ್ಯ ರಾವ್'), 'Kind to everyone.')
    await user.click(screen.getByRole('button', { name: 'Review 2 certificates' }))
    expect(api.issueCertificates).not.toHaveBeenCalled()
    const review = screen.getByRole('dialog')
    expect(within(review).getByText('Asha Rao')).toBeInTheDocument()
    await user.click(within(review).getByRole('button', { name: 'Confirm and issue 2' }))
    await waitFor(() => expect(api.issueCertificates).toHaveBeenCalledWith([
      { studentId: 's1', kind: 'GOOD_CITIZENSHIP', title: undefined, reason: 'For helping others.', periodFrom: undefined, periodTo: undefined },
      { studentId: 's2', kind: 'GOOD_CITIZENSHIP', title: undefined, reason: 'Kind to everyone.', periodFrom: undefined, periodTo: undefined },
    ]))
    expect(await screen.findByText('2 certificates issued.')).toBeInTheDocument()
    expect(screen.getByText(/CERT-2026-0002/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Print all 2' }))
    await waitFor(() => expect(api.downloadCertificates).toHaveBeenCalledWith(['c1', 'c2']))
  })

  it('a custom award needs its name, and a period needs both dates, before Review', async () => {
    const user = userEvent.setup()
    show()
    await user.click(await screen.findByRole('radio', { name: /Your own award/ }))
    await user.selectOptions(await screen.findByLabelText('Class and section'), 'sec-a')
    await user.click(await screen.findByRole('checkbox', { name: /Ravi K/ }))
    expect(screen.getByRole('button', { name: 'Review 1 certificate' })).toBeDisabled()
    await user.type(screen.getByLabelText(/Name of the award/), 'Best Science Project')
    expect(screen.getByRole('button', { name: 'Review 1 certificate' })).toBeEnabled()
    await user.type(screen.getByLabelText('From'), '2026-06-01')
    expect(screen.getByText('Give both dates, or neither.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Review 1 certificate' })).toBeDisabled()
  })

  /* Owner, 2026-12-15: one layout; the title is "Certificate of" and the award; a custom name stays short. */
  it('shows the title on the certificate, and keeps a custom name and the line short', async () => {
    const user = userEvent.setup()
    show()
    await screen.findByRole('radiogroup', { name: 'Award' })
    expect(screen.getByText('Certificate of Honour: Student of the Class')).toBeInTheDocument()
    await user.click(screen.getByRole('radio', { name: /Academic Excellence/ }))
    expect(screen.getByText('Certificate of Academic Excellence')).toBeInTheDocument()
    await user.click(screen.getByRole('radio', { name: /Your own award/ }))
    const name = screen.getByLabelText(/Name of the award/)
    expect(name).toHaveAttribute('maxLength', '40')
    await user.type(name, 'Best Science Project')
    expect(screen.getByText('Certificate of Best Science Project')).toBeInTheDocument()
    expect(screen.getByText('20 of 40 letters')).toBeInTheDocument()
    expect(screen.getByLabelText('One short line for every certificate (if you like)')).toHaveAttribute('maxLength', '100')
  })
})

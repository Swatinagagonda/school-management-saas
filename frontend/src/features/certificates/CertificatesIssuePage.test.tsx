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
  issueCertificates: vi.fn(), fetchCertificatesPdf: vi.fn(), fetchAttendanceCheck: vi.fn(),
  fetchCertificateExams: vi.fn(), fetchToppers: vi.fn(), fetchMostImproved: vi.fn(),
}))
vi.mock('@/lib/printPdf', () => ({ printPdf: vi.fn() }))
vi.mock('@/api/endpoints/academics', () => ({ fetchSections: vi.fn() }))
vi.mock('@/api/endpoints/students', () => ({ fetchStudents: vi.fn() }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ success: vi.fn(), error: vi.fn() }) }))

const kid = (id: string, fullName: string) => ({ id, fullName, admissionNumber: `ADM-${id}`, firstName: fullName, lastName: '' })

// jsdom has no object URLs; the preview only needs one to show the PDF.
Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:preview'), revokeObjectURL: vi.fn() })

function show() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><MemoryRouter><CertificatesIssuePage /></MemoryRouter></QueryClientProvider>)
}

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(academics.fetchSections).mockResolvedValue([{ id: 'sec-a', displayName: 'Grade 5 - A' }] as never)
  vi.mocked(students.fetchStudents).mockResolvedValue({ content: [kid('s1', 'Asha Rao'), kid('s2', 'ಅನನ್ಯ ರಾವ್'), kid('s3', 'Ravi K')] } as never)
  vi.mocked(api.fetchCertificateExams).mockResolvedValue([])
})

/* Owner, 2026-12-13, step C2: nothing is issued until the office confirms. */
describe('Issue certificates', () => {
  it('offers the six awards, 100% Attendance first (found from the register, step C3)', async () => {
    show()
    const awards = await screen.findByRole('radiogroup', { name: 'Award' })
    expect(within(awards).getAllByRole('radio').map((r) => r.textContent)).toEqual([
      expect.stringContaining('100% Attendance'),
      expect.stringContaining('Student of the Class'), expect.stringContaining('Academic Excellence'),
      expect.stringContaining('Most Improved Student'), expect.stringContaining('Good Citizenship'),
      expect.stringContaining('Your own award')])
    // Student of the Class stays with the office (owner, 2026-12-15).
    expect(screen.getByRole('radio', { name: /Student of the Class/ })).toHaveTextContent('Chosen by the school for the term or the year.')
  })

  it('class, ticks, own lines, then a review; only Confirm issues, all at once; then Print all', async () => {
    const user = userEvent.setup()
    vi.mocked(api.issueCertificates).mockResolvedValue([
      { id: 'c1', studentName: 'Asha Rao', title: 'Good Citizenship', serial: 'CERT-2026-0001' },
      { id: 'c2', studentName: 'ಅನನ್ಯ ರಾವ್', title: 'Good Citizenship', serial: 'CERT-2026-0002' },
    ] as never)
    vi.mocked(api.fetchCertificatesPdf).mockResolvedValue({ blob: new Blob(['%PDF']), fileName: 'Certificates-2.pdf' })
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
    await waitFor(() => expect(api.fetchCertificatesPdf).toHaveBeenCalledWith(['c1', 'c2']))
    expect(await screen.findByRole('dialog', { name: 'Check before printing' })).toBeInTheDocument()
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

  /* Owner, 2026-12-15, step C3: 100% Attendance from the register; only 100% can be ticked, nothing is ticked for you. */
describe('Issue certificates: 100% Attendance', () => {
  const row = (studentId: string, studentName: string, standing: string, extra: object = {}) => ({
    studentId, studentName, admissionNumber: `ADM-${studentId}`, standing, attended: 5, absent: 0, halfDays: 0, excused: 0,
    notOnRegister: 0, ...extra,
  })
  const checked = (fewMarked: boolean) => ({
    sectionId: 'sec-a', className: 'Grade 5 – A', from: '2026-06-01', to: '2026-06-06', schoolDays: fewMarked ? 11 : 5,
    markedDays: 5, fewMarked,
    students: [
      row('s1', 'Asha Rao', 'FULL'), row('s2', 'Bala K', 'FULL'),
      row('s3', 'Chitra M', 'NOT_FULL', { attended: 4, absent: 1 }), row('s4', 'Hari P', 'JOINED_LATER'),
      row('s5', 'Indu S', 'LEFT_EARLIER'), row('s6', 'Mohan T', 'NEEDS_REVIEW'), row('s7', 'Asha N', 'ALREADY_HAS'),
    ],
  })

  async function pick(user: ReturnType<typeof userEvent.setup>) {
    await user.click(await screen.findByRole('radio', { name: /100% Attendance/ }))
    await user.selectOptions(await screen.findByLabelText('Class and section'), 'sec-a')
    expect(screen.getByText(/Give both dates of the period/)).toBeInTheDocument()
    expect(api.fetchAttendanceCheck).not.toHaveBeenCalled()
    await user.type(screen.getByLabelText('From'), '2026-06-01')
    await user.type(screen.getByLabelText('To'), '2026-06-06')
  }

  it('shows N of M school days and where each stands; only 100% is tickable, and nothing is ticked for you', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchAttendanceCheck).mockResolvedValue(checked(false) as never)
    show()
    await pick(user)
    expect(await screen.findByText('5 of 5')).toBeInTheDocument()
    expect(screen.queryByText(/was not marked on/)).toBeNull()
    expect(api.fetchAttendanceCheck).toHaveBeenCalledWith('sec-a', '2026-06-01', '2026-06-06')
    expect(screen.getByText('Not 100% · 1 absent')).toBeInTheDocument()
    expect(screen.getByText('Joined later')).toBeInTheDocument()
    expect(screen.getByText('Left earlier')).toBeInTheDocument()
    expect(screen.getByText('Needs review: moved class in this period')).toBeInTheDocument()
    expect(screen.getByText('Already has it')).toBeInTheDocument()
    expect(screen.getByRole('checkbox', { name: /Asha Rao/ })).not.toBeChecked()
    for (const name of [/Chitra M/, /Hari P/, /Indu S/, /Mohan T/, /Asha N/]) {
      expect(screen.getByRole('checkbox', { name })).toBeDisabled()
    }
    await user.click(screen.getByRole('checkbox', { name: /Tick all/ }))
    expect(screen.getByText('2 chosen')).toBeInTheDocument()
  })

  it('warns when the register was marked on far fewer days than the school days', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchAttendanceCheck).mockResolvedValue(checked(true) as never)
    show()
    await pick(user)
    expect(await screen.findByText('5 of 11')).toBeInTheDocument()
    expect(screen.getByText(/The register was not marked on 6 school days/)).toBeInTheDocument()
  })

  it('issues only the ticked 100% students, with the period, after Confirm', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchAttendanceCheck).mockResolvedValue(checked(false) as never)
    vi.mocked(api.issueCertificates).mockResolvedValue([
      { id: 'c1', studentName: 'Asha Rao', kind: 'ATTENDANCE_100', title: '100% Attendance', serial: 'CERT-2026-0001' },
    ] as never)
    show()
    await pick(user)
    await user.click(await screen.findByRole('checkbox', { name: /Asha Rao/ }))
    await user.click(screen.getByRole('button', { name: 'Review 1 certificate' }))
    expect(api.issueCertificates).not.toHaveBeenCalled()
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Confirm and issue 1' }))
    await waitFor(() => expect(api.issueCertificates).toHaveBeenCalledWith([
      { studentId: 's1', kind: 'ATTENDANCE_100', title: undefined, reason: undefined, periodFrom: '2026-06-01', periodTo: '2026-06-06' },
    ]))
  })
})

/* Owner, 2026-12-15, step C4: toppers and the most improved from published results; the office ticks and confirms. */
describe('Issue certificates: from exam results', () => {
  const exams = [
    { id: 'hy', name: 'Half-Yearly', startDate: '2026-09-01', endDate: '2026-09-10', weightage: '40.00' },
    { id: 'fin', name: 'Final', startDate: '2026-09-21', endDate: '2026-09-25', weightage: '60.00' },
    { id: 'ut', name: 'Unit Test', startDate: '2026-10-05', endDate: '2026-10-05', weightage: '100.00' },
  ]
  const r = (studentId: string, studentName: string, standing: string, extra: object = {}) => ({
    studentId, studentName, admissionNumber: `ADM-${studentId}`, standing, percentage: '90.00', rank: 1, line: null, ...extra,
  })
  const toppers = {
    className: 'Grade 5 – A', exams: [exams[0]], from: '2026-09-01', to: '2026-09-10',
    students: [
      r('s1', 'Asha Rao', 'SUGGESTED', { line: 'for securing first place in class in the Half-Yearly' }),
      r('s2', 'Bala K', 'SUGGESTED', { line: 'for securing first place in class in the Half-Yearly' }),
      r('s3', 'Chitra M', 'NOT_SUGGESTED', { rank: 3, percentage: '50.00' }),
      r('s4', 'Deepa P', 'INCOMPLETE', { rank: null }),
    ],
  }

  beforeEach(() => {
    vi.mocked(api.fetchCertificateExams).mockResolvedValue(exams as never)
  })

  it('Academic Excellence: pick exams; first in class (ties shown) tickable, nothing ticked; confirm sends exams and their dates', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchToppers).mockResolvedValue(toppers as never)
    vi.mocked(api.issueCertificates).mockResolvedValue([
      { id: 'c1', studentName: 'Asha Rao', kind: 'ACADEMIC_EXCELLENCE', title: 'Academic Excellence', serial: 'CERT-2026-0001' },
    ] as never)
    show()
    await user.click(await screen.findByRole('radio', { name: /Academic Excellence/ }))
    await user.selectOptions(await screen.findByLabelText('Class and section'), 'sec-a')
    await user.click(await screen.findByRole('checkbox', { name: /Half-Yearly/ }))
    expect(await screen.findAllByText('First in class (tied) · 90.00%')).toHaveLength(2)
    expect(api.fetchToppers).toHaveBeenCalledWith('sec-a', ['hy'])
    expect(screen.getByText('Rank 3 · 50.00%')).toBeInTheDocument()
    expect(screen.getByText('Incomplete result')).toBeInTheDocument()
    expect(screen.getByRole('checkbox', { name: /Chitra M/ })).toBeDisabled()
    expect(screen.getByRole('checkbox', { name: /Deepa P/ })).toBeDisabled()
    expect(screen.getByRole('checkbox', { name: /Asha Rao/ })).not.toBeChecked()
    expect(screen.getByText('01-09-2026 to 10-09-2026')).toBeInTheDocument()
    await user.click(screen.getByRole('checkbox', { name: /Asha Rao/ }))
    expect(screen.getByLabelText('Own line for Asha Rao')).toHaveValue('for securing first place in class in the Half-Yearly')
    await user.click(screen.getByRole('button', { name: 'Review 1 certificate' }))
    expect(api.issueCertificates).not.toHaveBeenCalled()
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Confirm and issue 1' }))
    await waitFor(() => expect(api.issueCertificates).toHaveBeenCalledWith([{
      studentId: 's1', kind: 'ACADEMIC_EXCELLENCE', title: undefined,
      reason: 'for securing first place in class in the Half-Yearly',
      periodFrom: '2026-09-01', periodTo: '2026-09-10', examIds: ['hy'],
    }]))
  })

  it('Most Improved: exactly two exams; the biggest rise is tickable', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchMostImproved).mockResolvedValue({
      className: 'Grade 5 – A', exams: exams.slice(0, 2), from: '2026-09-01', to: '2026-09-25',
      students: [
        r('s3', 'Chitra M', 'SUGGESTED', { before: '50.00', percentage: '85.00', rise: '35.00', rank: null }),
        r('s1', 'Asha Rao', 'NOT_SUGGESTED', { before: '90.00', percentage: '80.00', rise: '-10.00', rank: null }),
      ],
    } as never)
    show()
    await user.click(await screen.findByRole('radio', { name: /Most Improved/ }))
    await user.selectOptions(await screen.findByLabelText('Class and section'), 'sec-a')
    await user.click(await screen.findByRole('checkbox', { name: /Half-Yearly/ }))
    expect(api.fetchMostImproved).not.toHaveBeenCalled()
    await user.click(screen.getByRole('checkbox', { name: /Final/ }))
    expect(screen.getByRole('checkbox', { name: /Unit Test/ })).toBeDisabled()
    expect(await screen.findByText('Most improved · 50.00% → 85.00%')).toBeInTheDocument()
    expect(api.fetchMostImproved).toHaveBeenCalledWith('sec-a', 'hy', 'fin')
    expect(screen.getByRole('checkbox', { name: /Asha Rao/ })).toBeDisabled()
    expect(screen.getByRole('checkbox', { name: /Chitra M/ })).toBeEnabled()
  })

  it('Student of the Class: the toppers are a hint only; anyone in the class can be ticked', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchToppers).mockResolvedValue({
      ...toppers, students: [r('s1', 'Asha Rao', 'SUGGESTED'), r('s3', 'Ravi K', 'NOT_SUGGESTED', { rank: 2 })],
    } as never)
    show()
    await screen.findByRole('option', { name: 'Grade 5 - A' })
    await user.selectOptions(screen.getByLabelText('Class and section'), 'sec-a')
    await user.click(await screen.findByRole('checkbox', { name: /Half-Yearly/ }))
    expect(await screen.findByText('First in class in these exams')).toBeInTheDocument()
    expect(screen.getByRole('checkbox', { name: /Ravi K/ })).toBeEnabled()
    expect(screen.getByRole('checkbox', { name: /Asha Rao/ })).not.toBeChecked()
  })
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

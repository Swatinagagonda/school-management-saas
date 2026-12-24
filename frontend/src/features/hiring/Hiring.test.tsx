import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as api from '@/api/endpoints/hiring'
import { CandidatePage } from './CandidatePage'
import { HiringPage } from './HiringPage'

vi.mock('@/api/endpoints/hiring', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/hiring')>()),
  fetchCandidates: vi.fn(), fetchStageCounts: vi.fn(), fetchCandidate: vi.fn(), addCandidate: vi.fn(),
  updateCandidate: vi.fn(), changeStage: vi.fn(), deleteCandidate: vi.fn(), addRound: vi.fn(), updateRound: vi.fn(),
  deleteRound: vi.fn(), setOfferedPay: vi.fn(), issueOffer: vi.fn(), fetchLetterPdf: vi.fn(), fetchJoinForm: vi.fn(),
  joinCandidate: vi.fn(), issueJoiningLetter: vi.fn(), fetchHiringNotice: vi.fn(), uploadResume: vi.fn(), removeResume: vi.fn(),
  fetchResume: vi.fn(), fetchQuestionPapers: vi.fn(),
}))
const perms = new Set(['hiring:manage', 'hiring:pay'])
vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: (p: string) => perms.has(p), user: { schoolName: 'Greenfield School' } }) }))
vi.mock('@/lib/printPdf', () => ({ printPdf: vi.fn() }))
// jsdom has no object URLs; the preview only needs one to show the PDF.
Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:preview'), revokeObjectURL: vi.fn() })
vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchCampuses: vi.fn().mockResolvedValue([]) }))
vi.mock('@/hooks/useDebounced', () => ({ useDebounced: <T,>(v: T) => v }))
const confirmed = vi.fn(() => Promise.resolve(true))
vi.mock('@/components/ui/ConfirmProvider', () => ({ useConfirm: () => confirmed }))

const candidate = (over: Partial<api.Candidate> = {}): api.Candidate => ({
  id: 'c1', firstName: 'Meena', lastName: 'Rao', fullName: 'Meena Rao', phone: '+919845000111', email: null,
  appliedFor: 'Mathematics teacher', staffType: 'TEACHING', appliedOn: '2026-12-01', stage: 'APPLIED',
  stageOn: '2026-12-01', nextStages: ['SHORTLISTED', 'INTERVIEW', 'SELECTED', 'OFFER_SENT', 'REJECTED', 'WITHDRAWN'],
  campusId: null, campusName: null, notes: null, version: 3, ...over,
})
const detail = (over: Partial<api.Candidate> = {}, rounds: api.Round[] = [], letters: api.Letter[] = []): api.CandidateDetail => ({ candidate: candidate(over), rounds, letters })

function show(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/hiring" element={<HiringPage />} />
          <Route path="/hiring/:id" element={<CandidatePage />} />
          <Route path="/staff/join/:id/documents" element={<p>Documents step</p>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  perms.clear()
  perms.add('hiring:manage')
  perms.add('hiring:pay')
  vi.mocked(api.fetchHiringNotice).mockResolvedValue({
    version: 'HIRING-NOTICE-2026-12', title: 'How Greenfield School uses your details',
    points: ['What we collect: your name.', 'You may also complain to the Data Protection Board of India.'], agreement: 'I am 18 or older.',
  })
  vi.mocked(api.uploadResume).mockResolvedValue(detail({ id: 'new' }))
  vi.mocked(api.fetchStageCounts).mockResolvedValue({
    byStage: { APPLIED: 2, SHORTLISTED: 0, INTERVIEW: 1, SELECTED: 0, OFFER_SENT: 0, JOINED: 0, REJECTED: 0, WITHDRAWN: 0 }, open: 3,
  })
})

/* Owner, 2026-12-15, step H1: candidates, stages and interview rounds. */
describe('Hiring', () => {
  it('lists candidates with their stage; stage chips with counts filter the list; search by name, phone or post', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchCandidates).mockResolvedValue({
      content: [candidate(), candidate({ id: 'c2', firstName: 'ಅನನ್ಯ', lastName: 'ರಾವ್', fullName: 'ಅನನ್ಯ ರಾವ್', stage: 'INTERVIEW' })],
      page: 0, size: 20, totalElements: 2, totalPages: 1, first: true, last: true,
    } as never)
    show('/hiring')
    expect(await screen.findByText('Meena Rao')).toBeInTheDocument()
    expect(screen.getByText('ಅನನ್ಯ ರಾವ್')).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'All (3)' })).toBeInTheDocument()
    await user.click(screen.getByRole('tab', { name: 'Interview (1)' }))
    await waitFor(() => expect(api.fetchCandidates).toHaveBeenLastCalledWith({ q: '', stage: 'INTERVIEW', page: 0 }))
    await user.type(screen.getByPlaceholderText('Name, phone or post'), 'maths')
    await waitFor(() => expect(api.fetchCandidates).toHaveBeenLastCalledWith({ q: 'maths', stage: 'INTERVIEW', page: 0 }))
  })

  it('adds a candidate (no Aadhaar field) and opens them', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchCandidates).mockResolvedValue({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0, first: true, last: true } as never)
    vi.mocked(api.addCandidate).mockResolvedValue(detail({ id: 'new' }))
    vi.mocked(api.fetchCandidate).mockResolvedValue(detail({ id: 'new' }))
    show('/hiring')
    await user.click(await screen.findByRole('button', { name: 'Add candidate' }))
    const dialog = screen.getByRole('dialog')
    expect(within(dialog).queryByText(/aadhaar/i)).toBeNull()
    const save = within(dialog).getByRole('button', { name: 'Add candidate' })
    expect(save).toBeDisabled()
    expect(within(dialog).getByText(/are compulsory/)).toBeInTheDocument()
    for (const label of ['First name', 'Last name', 'Phone', 'Applied for', 'Staff type', 'Applied on']) {
      expect(within(dialog).getByLabelText(label)).toHaveAttribute('aria-required', 'true')
    }
    expect(within(dialog).getByLabelText('Email (if any)')).not.toHaveAttribute('aria-required')
    await user.type(within(dialog).getByLabelText('First name'), 'Meena')
    await user.type(within(dialog).getByLabelText('Last name'), 'Rao')
    await user.type(within(dialog).getByLabelText('Phone'), '+919845000111')
    await user.type(within(dialog).getByLabelText('Applied for'), 'Mathematics teacher')
    // DPDP: not until the candidate's agreement is recorded.
    expect(await within(dialog).findByText(/Data Protection Board of India/)).toBeInTheDocument()
    expect(save).toBeDisabled()
    await user.selectOptions(within(dialog).getByLabelText('How did they agree?'), 'ON_PAPER')
    expect(save).toBeDisabled()
    await user.click(within(dialog).getByLabelText(/has been given this notice, and agreed/))
    await user.click(within(dialog).getByLabelText(/kept on file for future openings/))
    await user.type(within(dialog).getByLabelText('Qualification (if any)'), 'M.Sc., B.Ed.')
    await user.type(within(dialog).getByLabelText('Years of experience (if any)'), '4')
    await user.upload(within(dialog).getByLabelText('Resume (if any)'), new File(['%PDF-1.4'], 'Meena CV.pdf', { type: 'application/pdf' }))
    await user.click(save)
    await waitFor(() => expect(api.addCandidate).toHaveBeenCalledWith(expect.objectContaining({
      firstName: 'Meena', lastName: 'Rao', phone: '+919845000111', appliedFor: 'Mathematics teacher', staffType: 'TEACHING',
      consentHow: 'ON_PAPER', qualification: 'M.Sc., B.Ed.', experienceYears: 4, keepOnFile: true,
    })))
    await waitFor(() => expect(api.uploadResume).toHaveBeenCalledWith('new', expect.objectContaining({ name: 'Meena CV.pdf' })))
    expect(await screen.findByRole('link', { name: /Back to hiring/ })).toBeInTheDocument()
  })

  it('refuses a resume that is not a PDF or Word file, or over 5 MB, before saving', async () => {
    const user = userEvent.setup({ applyAccept: false })
    vi.mocked(api.fetchCandidates).mockResolvedValue({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0, first: true, last: true } as never)
    show('/hiring')
    await user.click(await screen.findByRole('button', { name: 'Add candidate' }))
    const dialog = screen.getByRole('dialog')
    await user.upload(within(dialog).getByLabelText('Resume (if any)'), new File(['x'], 'photo.png', { type: 'image/png' }))
    expect(within(dialog).getByText('Choose a PDF or a Word file (.docx).')).toBeInTheDocument()
    await user.upload(within(dialog).getByLabelText('Resume (if any)'), new File(['x'], 'old.doc', { type: 'application/msword' }))
    expect(within(dialog).getByText('Choose a PDF or a Word file (.docx).')).toBeInTheDocument()
    const big = new File(['x'], 'big.pdf', { type: 'application/pdf' })
    Object.defineProperty(big, 'size', { value: 5 * 1024 * 1024 + 1 })
    await user.upload(within(dialog).getByLabelText('Resume (if any)'), big)
    expect(within(dialog).getByText('A resume can be at most 5 MB.')).toBeInTheDocument()
  })

  it('shows the resume and the recorded agreement on the candidate page', async () => {
    vi.mocked(api.fetchCandidate).mockResolvedValue(detail({
      resume: { fileName: 'Meena CV.pdf', contentType: 'application/pdf', size: 1200 }, qualification: 'M.Sc., B.Ed.', experienceYears: 4,
      consentAt: '2026-12-16T06:30:00Z', consentHow: 'ON_PAPER', consentNotice: 'HIRING-NOTICE-2026-12', source: 'OFFICE',
    }))
    show('/hiring/c1')
    expect(await screen.findByRole('button', { name: 'Download the resume, Meena CV.pdf' })).toBeInTheDocument()
    expect(screen.getByText('M.Sc., B.Ed.')).toBeInTheDocument()
    expect(screen.getByText('4 years')).toBeInTheDocument()
    expect(screen.getByText('16 Dec 2026, signed on paper')).toBeInTheDocument()
    expect(screen.getByText('No')).toBeInTheDocument()
  })

  it('marks candidates from the apply link and filters to them', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchCandidates).mockResolvedValue({
      content: [candidate({ source: 'APPLY_LINK' }), candidate({ id: 'c2', fullName: 'Ravi Kumar', source: 'OFFICE' })],
      page: 0, size: 20, totalElements: 2, totalPages: 1, first: true, last: true,
    } as never)
    vi.mocked(api.fetchStageCounts).mockResolvedValue({
      byStage: { APPLIED: 2, SHORTLISTED: 0, INTERVIEW: 0, SELECTED: 0, OFFER_SENT: 0, JOINED: 0, REJECTED: 0, WITHDRAWN: 0 },
      open: 2, removingSoon: 0, fromApplyLink: 1,
    })
    show('/hiring')
    expect(await screen.findByText('Meena Rao')).toBeInTheDocument()
    expect(screen.getAllByText('Apply link', { selector: 'span' })).toHaveLength(1)
    const filter = await screen.findByRole('button', { name: /From apply link \(1\)/ })
    expect(filter).toHaveAttribute('aria-pressed', 'false')
    await user.click(filter)
    expect(filter).toHaveAttribute('aria-pressed', 'true')
    await waitFor(() => expect(api.fetchCandidates).toHaveBeenLastCalledWith(expect.objectContaining({ source: 'APPLY_LINK' })))
  })

  it("opens the question papers for the candidate's post from their page", async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchCandidate).mockResolvedValue(detail())
    vi.mocked(api.fetchQuestionPapers).mockResolvedValue([{
      id: 'p1', post: 'Mathematics teacher', title: 'Written test, Set A', fileName: 'set a.pdf', contentType: 'application/pdf',
      size: 2048, uploadedAt: '2026-12-17T05:00:00Z', version: 0,
    }])
    show('/hiring/c1')
    await user.click(await screen.findByRole('button', { name: 'Question papers' }))
    const dialog = screen.getByRole('dialog', { name: 'Question papers' })
    expect(await within(dialog).findByText('Written test, Set A')).toBeInTheDocument()
    expect(api.fetchQuestionPapers).toHaveBeenCalledWith('Mathematics teacher')
    expect(within(dialog).queryByRole('button', { name: /Remove/ })).toBeNull()
  })

  it('warns the hiring manager about applications removed within 30 days', async () => {
    vi.mocked(api.fetchCandidates).mockResolvedValue({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0, first: true, last: true } as never)
    vi.mocked(api.fetchStageCounts).mockResolvedValue({
      byStage: { APPLIED: 3, SHORTLISTED: 0, INTERVIEW: 0, SELECTED: 0, OFFER_SENT: 0, JOINED: 0, REJECTED: 0, WITHDRAWN: 0 },
      open: 3, removingSoon: 2,
    })
    show('/hiring')
    expect(await screen.findByText(/2 applications will be removed\s+in 30 days/)).toBeInTheDocument()
  })

  it('moves the stage with the version seen; Joined is never offered; Rejected asks first', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchCandidate).mockResolvedValue(detail())
    vi.mocked(api.changeStage).mockResolvedValue(detail({ stage: 'REJECTED', nextStages: [] }))
    show('/hiring/c1')
    const select = await screen.findByLabelText('Move to')
    expect(within(select).queryByRole('option', { name: 'Joined' })).toBeNull()
    await user.selectOptions(select, 'REJECTED')
    await user.click(screen.getByRole('button', { name: 'Move' }))
    expect(confirmed).toHaveBeenCalledWith(expect.objectContaining({ title: 'Mark Meena Rao as Rejected?' }))
    await waitFor(() => expect(api.changeStage).toHaveBeenCalledWith('c1', 'REJECTED', 3))
    await waitFor(() => expect(screen.queryByLabelText('Move to')).toBeNull())
    expect(screen.queryByRole('button', { name: 'Add round' })).toBeNull()
  })

  it('when someone else changed the candidate first: told to reload, with a Reload button', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchCandidate).mockResolvedValue(detail())
    vi.mocked(api.changeStage).mockRejectedValue(new ApiError(409, 'CONCURRENT_MODIFICATION' as never, 'changed', []))
    show('/hiring/c1')
    await user.selectOptions(await screen.findByLabelText('Move to'), 'SHORTLISTED')
    await user.click(screen.getByRole('button', { name: 'Move' }))
    expect(await screen.findByText('Someone else changed this candidate. Reload to see their changes.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Reload' }))
    await waitFor(() => expect(api.fetchCandidate).toHaveBeenCalledTimes(2))
  })

  it('records interview rounds as a simple list; delete asks first; a joined candidate has no Delete', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchCandidate).mockResolvedValue(detail())
    vi.mocked(api.addRound).mockResolvedValue(detail({}, [
      { id: 'r1', roundName: 'Demo lesson', interviewer: 'Principal', heldOn: '2026-12-02', result: 'PASSED', notes: null },
    ]))
    vi.mocked(api.deleteCandidate).mockResolvedValue()
    show('/hiring/c1')
    await user.click(await screen.findByRole('button', { name: 'Add round' }))
    const dialog = screen.getByRole('dialog')
    await user.type(within(dialog).getByLabelText('Round'), 'Demo lesson')
    await user.type(within(dialog).getByLabelText('Who interviewed'), 'Principal')
    await user.click(within(dialog).getByRole('button', { name: 'Add round' }))
    await waitFor(() => expect(api.addRound).toHaveBeenCalledWith('c1', expect.objectContaining({ roundName: 'Demo lesson', interviewer: 'Principal', result: 'PASSED' })))
    expect(await screen.findByText('Demo lesson · Passed')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Delete' }))
    expect(confirmed).toHaveBeenCalledWith(expect.objectContaining({ title: 'Delete Meena Rao?', tone: 'danger' }))
    await waitFor(() => expect(api.deleteCandidate).toHaveBeenCalledWith('c1'))
  })

  it('a joined candidate cannot be deleted or changed here', async () => {
    vi.mocked(api.fetchCandidate).mockResolvedValue(detail({ stage: 'JOINED', nextStages: [] }))
    show('/hiring/c1')
    expect(await screen.findByText('Joined')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Delete' })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Change details' })).toBeNull()
  })

  /* Owner, 2026-12-16, step H2: the offer letter; the pay only with hiring:pay. */
  it('with the pay permission: sets the pay, issues the offer letter with its optional lines, and opens it to check', async () => {
    const user = userEvent.setup()
    const offer: api.Letter = { id: 'l1', kind: 'OFFER', serial: 'OFFER-2026-0001', issuedOn: '2026-12-16', issuedBy: 'Meena Rao', joiningOn: '2027-01-05', canOpen: true }
    vi.mocked(api.fetchCandidate).mockResolvedValue(detail({ stage: 'SELECTED', nextStages: ['OFFER_SENT', 'REJECTED', 'WITHDRAWN'] }))
    vi.mocked(api.setOfferedPay).mockResolvedValue(detail({ stage: 'SELECTED', offeredPay: 45000, version: 4 }))
    vi.mocked(api.issueOffer).mockResolvedValue(detail({ stage: 'OFFER_SENT', offeredPay: 45000, version: 5 }, [], [offer]))
    vi.mocked(api.fetchLetterPdf).mockResolvedValue({ blob: new Blob(['%PDF']), fileName: 'Offer-letter-OFFER-2026-0001.pdf' })
    show('/hiring/c1')
    expect(await screen.findByText('Not set')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Set pay' }))
    const payDialog = screen.getByRole('dialog')
    await user.type(within(payDialog).getByLabelText(/Pay a month/), '45000')
    await user.click(within(payDialog).getByRole('button', { name: 'Save pay' }))
    await waitFor(() => expect(api.setOfferedPay).toHaveBeenCalledWith('c1', 45000, 3))
    expect(await screen.findByText(/₹45,000.00 a month/)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Issue offer letter' }))
    const dialog = screen.getByRole('dialog')
    await user.type(within(dialog).getByLabelText('Reporting to'), 'The Principal')
    await user.selectOptions(within(dialog).getByLabelText('Probation period'), '6')
    await user.click(within(dialog).getByRole('button', { name: 'Issue offer letter' }))
    await waitFor(() => expect(api.issueOffer).toHaveBeenCalledWith('c1', expect.objectContaining({
      reportingTo: 'The Principal', probation: '6 months', workingHours: undefined, note: undefined, version: 4,
    })))
    expect(await screen.findByText('OFFER-2026-0001')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Open OFFER-2026-0001' }))
    await waitFor(() => expect(api.fetchLetterPdf).toHaveBeenCalledWith('l1'))
    expect(await screen.findByRole('dialog', { name: 'Check before printing' })).toBeInTheDocument()
  })

  it('asks for the offered pay first, with a way straight to it', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchCandidate).mockResolvedValue(detail({ stage: 'SELECTED', nextStages: ['OFFER_SENT', 'REJECTED', 'WITHDRAWN'] }))
    show('/hiring/c1')
    await user.click(await screen.findByRole('button', { name: 'Issue offer letter' }))
    const dialog = screen.getByRole('dialog')
    expect(within(dialog).getByText('Set the offered pay first.')).toBeInTheDocument()
    expect(within(dialog).getByRole('button', { name: 'Issue offer letter' })).toBeDisabled()
    await user.click(within(dialog).getByRole('button', { name: 'Set pay' }))
    expect(await screen.findByLabelText(/Pay a month/)).toBeInTheDocument()
    expect(api.issueOffer).not.toHaveBeenCalled()
  })

  it('without the pay permission: no pay, no offer letter button, and an offer letter does not open', async () => {
    perms.delete('hiring:pay')
    vi.mocked(api.fetchCandidate).mockResolvedValue(detail({ stage: 'OFFER_SENT', nextStages: ['REJECTED', 'WITHDRAWN'] }, [], [
      { id: 'l1', kind: 'OFFER', serial: 'OFFER-2026-0001', issuedOn: '2026-12-16', issuedBy: 'Meena Rao', joiningOn: '2027-01-05', canOpen: false },
    ]))
    show('/hiring/c1')
    expect(await screen.findByText('OFFER-2026-0001')).toBeInTheDocument()
    expect(screen.queryByText('Offered pay')).toBeNull()
    expect(screen.queryByRole('button', { name: /offer letter/ })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Open OFFER-2026-0001' })).toBeNull()
    expect(screen.getByText('Opens with the offered pay permission')).toBeInTheDocument()
  })

  /* Owner, 2026-12-16, step H3: joining, only from Offer sent; the form comes filled; one save. */
  it('Mark as joined only for Offer sent and someone who adds staff; the form is filled; gender is needed; then the documents step', async () => {
    const user = userEvent.setup()
    perms.add('staff:create')
    perms.add('payroll:manage')
    vi.mocked(api.fetchCandidate).mockResolvedValue(detail({ stage: 'OFFER_SENT', nextStages: ['REJECTED', 'WITHDRAWN'], offeredPay: 45000 }))
    vi.mocked(api.fetchJoinForm).mockResolvedValue({
      firstName: 'Meena', lastName: 'Rao', phone: '+919845000111', email: null, designation: 'Mathematics teacher',
      staffType: 'TEACHING', campusId: null, joiningDate: '2027-01-05', basicSalary: 45000, version: 3,
    })
    vi.mocked(api.joinCandidate).mockResolvedValue(detail({ stage: 'JOINED', nextStages: [], staffId: 's9', staffNumber: 'EMP-0009' }))
    show('/hiring/c1')
    await user.click(await screen.findByRole('button', { name: 'Mark as joined' }))
    const dialog = await screen.findByRole('dialog')
    expect(await within(dialog).findByDisplayValue('Mathematics teacher')).toBeInTheDocument()
    expect(within(dialog).getByLabelText('Joining date')).toHaveValue('2027-01-05')
    expect(within(dialog).getByLabelText(/Basic salary/)).toHaveValue('45000')
    const save = within(dialog).getByRole('button', { name: 'Mark as joined' })
    expect(save).toBeDisabled()
    await user.selectOptions(within(dialog).getByLabelText('Gender'), 'FEMALE')
    await user.click(save)
    await waitFor(() => expect(api.joinCandidate).toHaveBeenCalledWith('c1', expect.objectContaining({
      firstName: 'Meena', lastName: 'Rao', gender: 'FEMALE', designation: 'Mathematics teacher', joiningDate: '2027-01-05', basicSalary: 45000,
    }), 3))
    expect(await screen.findByText('Documents step')).toBeInTheDocument()
  })

  it('no Mark as joined before Offer sent, or without the right to add staff; a joined candidate links to their staff record', async () => {
    vi.mocked(api.fetchCandidate).mockResolvedValue(detail({ stage: 'SELECTED', nextStages: ['OFFER_SENT', 'REJECTED', 'WITHDRAWN'] }))
    perms.add('staff:create')
    const first = show('/hiring/c1')
    await screen.findByText('Mathematics teacher', { exact: false })
    expect(screen.queryByRole('button', { name: 'Mark as joined' })).toBeNull()
    first.unmount()

    perms.delete('staff:create')
    vi.mocked(api.fetchCandidate).mockResolvedValue(detail({ stage: 'OFFER_SENT', nextStages: ['REJECTED', 'WITHDRAWN'] }))
    const second = show('/hiring/c1')
    await screen.findByText('Mathematics teacher', { exact: false })
    expect(screen.queryByRole('button', { name: 'Mark as joined' })).toBeNull()
    second.unmount()

    vi.mocked(api.fetchCandidate).mockResolvedValue(detail({ stage: 'JOINED', nextStages: [], staffId: 's9', staffNumber: 'EMP-0009' }))
    show('/hiring/c1')
    expect(await screen.findByRole('link', { name: 'EMP-0009' })).toHaveAttribute('href', '/staff/s9')
  })

  /* Owner, 2026-12-16, step H4: a joined candidate's joining letter, from their page. */
  it('a joined candidate: Joining letter issues for their staff record', async () => {
    const user = userEvent.setup()
    perms.add('staff:read')
    vi.mocked(api.fetchCandidate).mockResolvedValue(detail({ stage: 'JOINED', nextStages: [], staffId: 's9', staffNumber: 'EMP-0009' }))
    vi.mocked(api.issueJoiningLetter).mockResolvedValue([])
    show('/hiring/c1')
    await user.click(await screen.findByRole('button', { name: 'Joining letter' }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Issue joining letter' }))
    await waitFor(() => expect(api.issueJoiningLetter).toHaveBeenCalledWith('s9', { reportingTo: undefined, workingHours: undefined, note: undefined }))
  })

  /* Owner, 2026-12-16: a ready-to-send message after a round; the app sends nothing itself. */
  it('a round has Message: the text from the round, the post and the school, changeable; Copy, or open in WhatsApp', async () => {
    const user = userEvent.setup()
    const writeText = vi.fn().mockResolvedValue(undefined)
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true })
    vi.mocked(api.fetchCandidate).mockResolvedValue(detail({}, [
      { id: 'r1', roundName: 'Demo lesson', interviewer: 'Principal', heldOn: '2026-12-02', result: 'PASSED', notes: 'Strong on fractions' },
    ]))
    show('/hiring/c1')
    await user.click(await screen.findByRole('button', { name: 'Message about Demo lesson' }))
    const dialog = screen.getByRole('dialog')
    const box = within(dialog).getByLabelText('Message') as HTMLTextAreaElement
    expect(box.value).toContain('thank you for attending the Demo lesson for the post of Mathematics teacher at Greenfield School')
    expect(box.value).toContain('you have cleared this round')
    expect(box.value).not.toContain('Strong on fractions')
    const link = within(dialog).getByRole('link', { name: /Open in WhatsApp/ })
    expect(link.getAttribute('href')).toMatch(/^https:\/\/wa\.me\/919845000111\?text=Dear%20Meena/)
    await user.click(within(dialog).getByRole('button', { name: 'Copy' }))
    expect(writeText).toHaveBeenCalledWith(box.value)
    expect(await within(dialog).findByRole('button', { name: 'Copied' })).toBeInTheDocument()
  })
})

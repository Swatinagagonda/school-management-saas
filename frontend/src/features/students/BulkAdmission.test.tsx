import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as academics from '@/api/endpoints/academics'
import * as bulk from '@/api/endpoints/bulkAdmission'
import type { BulkPreview, BulkRow, SectionResponse } from '@/api/types'
import { BulkAdmissionPage } from './BulkAdmissionPage'

vi.mock('@/api/endpoints/academics', () => ({ fetchSections: vi.fn() }))
vi.mock('@/api/endpoints/bulkAdmission', () => ({
  downloadBulkSample: vi.fn(),
  previewBulkAdmission: vi.fn(),
  importBulkAdmission: vi.fn(),
}))

const SECTION: SectionResponse = {
  id: 's1', name: 'A', displayName: 'Grade 5 - A', classId: 'c1', className: 'Grade 5', capacity: 40, occupied: 12,
  classTeacherId: null,
} as SectionResponse

const row = (over: Partial<BulkRow>): BulkRow => ({
  row: 2, studentName: 'Meera Iyer', gender: 'Female', dateOfBirth: '15-06-2015', rollNumber: '1',
  parent1: 'Lata Iyer', parent2: null, errors: [], warnings: [], ...over,
})

const CLEAN: BulkPreview = {
  fileHash: 'abc123', sectionName: 'Grade 5 - A', studentCount: 2, fileProblems: [], ignoredColumns: [],
  rows: [row({}), row({ row: 3, studentName: 'Arjun Iyer', gender: 'Male', rollNumber: '2' })],
  parents: [
    {
      key: '9845011111', name: 'Lata Iyer', phone: '98450 11111', rows: [2, 3],
      matches: [{ guardianId: 'g1', name: 'Lata Iyer', phone: '98450 11111', children: ['Riya Iyer (ADM-2026-000004)'], sameName: true }],
    },
  ],
  errorCount: 0, warningCount: 0, canImport: true,
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter><BulkAdmissionPage /></MemoryRouter>
    </QueryClientProvider>,
  )
}

const xlsx = () => new File(['x'], 'grade5a.xlsx', { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' })

async function chooseAndCheck(user: ReturnType<typeof userEvent.setup>) {
  await screen.findByRole('option', { name: /Grade 5 - A/ })
  await user.selectOptions(screen.getByLabelText('Class and section'), 's1')
  await user.upload(screen.getByLabelText('Excel file (.xlsx)'), xlsx())
  await user.click(screen.getByRole('button', { name: 'Check the file' }))
}

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(academics.fetchSections).mockResolvedValue([SECTION])
})

describe('Admit from Excel', () => {
  it('downloads the sample file', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(screen.getByRole('button', { name: 'Download sample file' }))
    expect(bulk.downloadBulkSample).toHaveBeenCalled()
  })

  it('checks the chosen file for the chosen section, saving nothing, and shows how full the section is', async () => {
    vi.mocked(bulk.previewBulkAdmission).mockResolvedValue(CLEAN)
    const user = userEvent.setup()
    renderPage()

    expect(screen.getByRole('button', { name: 'Check the file' })).toBeDisabled()
    expect(await screen.findByRole('option', { name: 'Grade 5 - A (12 of 40)' })).toBeInTheDocument()
    await chooseAndCheck(user)

    const [file, sectionId, date] = vi.mocked(bulk.previewBulkAdmission).mock.calls[0]!
    expect(file.name).toBe('grade5a.xlsx')
    expect(sectionId).toBe('s1')
    expect(date).toMatch(/^\d{4}-\d{2}-\d{2}$/)
    expect(await screen.findByText('2 students ready to admit into Grade 5 - A')).toBeInTheDocument()
    expect(bulk.importBulkAdmission).not.toHaveBeenCalled()
  })

  it('a parent already on file with the same name is ticked as the same person; the import sends only chosen links', async () => {
    vi.mocked(bulk.previewBulkAdmission).mockResolvedValue(CLEAN)
    vi.mocked(bulk.importBulkAdmission).mockResolvedValue({
      sectionId: 's1', sectionName: 'Grade 5 - A', admitted: 2,
      students: [
        { row: 2, studentId: 'st1', name: 'Meera Iyer', admissionNumber: 'ADM-2026-000010' },
        { row: 3, studentId: 'st2', name: 'Arjun Iyer', admissionNumber: 'ADM-2026-000011' },
      ],
    })
    const user = userEvent.setup()
    renderPage()
    await chooseAndCheck(user)

    const same = await screen.findByRole('radio', { name: /The same person as Lata Iyer/ })
    expect(same).toBeChecked()
    expect(screen.getByText(/parent of Riya Iyer \(ADM-2026-000004\)/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Admit 2 students' }))
    expect(bulk.importBulkAdmission).toHaveBeenLastCalledWith(expect.any(File), 's1', expect.any(String), 'abc123', { '9845011111': 'g1' })

    // Done: the admission numbers, each student a link.
    expect(await screen.findByText('Admitted 2 students into Grade 5 - A')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Arjun Iyer' })).toHaveAttribute('href', '/students/st2')
    expect(screen.getByText('ADM-2026-000011')).toBeInTheDocument()
  })

  it('choosing "someone else" adds a new parent: no link is sent', async () => {
    vi.mocked(bulk.previewBulkAdmission).mockResolvedValue(CLEAN)
    vi.mocked(bulk.importBulkAdmission).mockRejectedValue(new ApiError(422, 'BUSINESS_RULE_VIOLATION', 'Row 3: Grade 5 - A is full. Nothing was saved.'))
    const user = userEvent.setup()
    renderPage()
    await chooseAndCheck(user)

    await user.click(await screen.findByRole('radio', { name: /Someone else: add Lata Iyer as a new parent/ }))
    await user.click(screen.getByRole('button', { name: 'Admit 2 students' }))
    expect(bulk.importBulkAdmission).toHaveBeenLastCalledWith(expect.any(File), 's1', expect.any(String), 'abc123', {})
    // A refused import says so, and why.
    const refused = await screen.findByRole('alert')
    expect(refused).toHaveTextContent('Nothing was admitted')
    expect(refused).toHaveTextContent('Row 3: Grade 5 - A is full')
  })

  it('problems: each row\'s by column, the file\'s own, and Admit stays off', async () => {
    vi.mocked(bulk.previewBulkAdmission).mockResolvedValue({
      ...CLEAN, canImport: false, errorCount: 2, warningCount: 1, parents: [],
      fileProblems: ['Grade 5 - A has room for 1 more (39 of 40 taken), and the file has 2 students.'],
      ignoredColumns: ['Fees paid'],
      rows: [
        row({ errors: [{ column: 'Date of birth', message: '"31-02-2015" is not a date.' }, { column: null, message: 'This is the sample file\'s example row. Delete it.' }] }),
        row({ row: 3, studentName: 'Arjun Iyer', warnings: [{ column: null, message: 'Rows 3, 4 look like the same child' }] }),
        row({ row: 4, studentName: 'Kabir Shah' }),
      ],
    })
    const user = userEvent.setup()
    renderPage()
    await chooseAndCheck(user)

    expect(await screen.findByText('The file has problems. Nothing has been saved.')).toBeInTheDocument()
    expect(screen.getByText(/has room for 1 more/)).toBeInTheDocument()
    expect(screen.getByText(/were ignored: Fees paid/)).toBeInTheDocument()
    const rows = screen.getAllByRole('row')
    const two = rows.find((r) => within(r).queryByText('Meera Iyer'))!
    expect(two).toHaveTextContent('Date of birth: "31-02-2015" is not a date.')
    expect(two).toHaveTextContent('example row')
    expect(rows.find((r) => within(r).queryByText('Arjun Iyer'))).toHaveTextContent('look like the same child')
    // Only rows with problems at first; all of them on request.
    expect(screen.queryByText('Kabir Shah')).not.toBeInTheDocument()
    await user.click(screen.getByRole('checkbox', { name: /Only rows with problems/ }))
    expect(screen.getByText('Kabir Shah')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Admit 2 students' })).toBeDisabled()
  })

  it('a file that cannot be read says why; choosing another file clears an old preview', async () => {
    vi.mocked(bulk.previewBulkAdmission)
      .mockRejectedValueOnce(new ApiError(422, 'BUSINESS_RULE_VIOLATION', 'This is not an Excel .xlsx file.'))
      .mockResolvedValueOnce(CLEAN)
    const user = userEvent.setup()
    renderPage()
    await chooseAndCheck(user)
    expect(await screen.findByRole('alert')).toHaveTextContent('This is not an Excel .xlsx file.')

    await user.click(screen.getByRole('button', { name: 'Check the file' }))
    expect(await screen.findByText(/ready to admit/)).toBeInTheDocument()
    await user.upload(screen.getByLabelText('Excel file (.xlsx)'), xlsx())
    expect(screen.queryByText(/ready to admit/)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^Admit \d/ })).not.toBeInTheDocument()
  })
})

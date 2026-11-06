import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as homeworkApi from '@/api/endpoints/homework'
import type { Homework, HomeworkLists, HomeworkPostOption } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { localToday } from '@/lib/dates'
import { HomeworkPage } from './HomeworkPage'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }),
}))

vi.mock('@/api/endpoints/homework', () => ({
  fetchHomeworkLists: vi.fn(),
  fetchHomeworkOptions: vi.fn(),
  fetchNextSchoolDay: vi.fn(),
  postHomework: vi.fn(),
  updateHomework: vi.fn(),
  repeatHomework: vi.fn(),
  deleteHomework: vi.fn(),
  uploadHomeworkFile: vi.fn(),
  removeHomeworkFile: vi.fn(),
  openHomeworkFile: vi.fn(),
  staffHomeworkFilePath: (id: string) => `/homework/files/${id}`,
}))

const api = vi.mocked(homeworkApi)

function day(offset: number): string {
  const d = new Date(`${localToday()}T00:00:00`)
  d.setDate(d.getDate() + offset)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

const OPTIONS: HomeworkPostOption[] = [
  { classId: 'c5', className: 'Grade 5', sectionId: 'sa', sectionName: 'A', subjectId: 'maths', subjectName: 'Mathematics' },
  { classId: 'c5', className: 'Grade 5', sectionId: 'sb', sectionName: 'B', subjectId: 'maths', subjectName: 'Mathematics' },
]

function homework(overrides: Partial<Homework> = {}): Homework {
  return {
    id: 'h-1', classId: 'c5', className: 'Grade 5', subjectId: 'maths', subjectName: 'Mathematics',
    sections: [{ id: 'sa', name: 'Grade 5 - A' }], body: 'Page 12, questions 1 to 5', dueOn: day(1),
    postedBy: 'Sana Teacher', mine: true, files: [], postedAt: '2026-11-06T08:00:00Z', sentNowAt: null,
    ...overrides,
  }
}

const EMPTY: HomeworkLists = { mine: [], myClassSections: [], myClass: [] }

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter initialEntries={['/homework']}>
            <HomeworkPage />
          </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  auth.permissions = ['homework:post', 'homework:read']
  api.fetchHomeworkLists.mockResolvedValue(EMPTY)
  api.fetchHomeworkOptions.mockResolvedValue(OPTIONS)
  api.fetchNextSchoolDay.mockResolvedValue(day(3))
})

describe('Homework, for staff', () => {
  it('fills in the class, subject and next school day, says so, and posts to every ticked section', async () => {
    const user = userEvent.setup()
    api.postHomework.mockResolvedValue(homework())
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Post homework' }))
    const dialog = await screen.findByRole('dialog')
    await waitFor(() => expect(within(dialog).getByLabelText('Due on')).toHaveValue(day(3)))
    expect(within(dialog).getByText('Your only class, filled in for you.')).toBeInTheDocument()
    expect(within(dialog).getByText('The only subject you teach in this class, filled in for you.')).toBeInTheDocument()
    expect(within(dialog).getByText('The next school day, filled in for you. You can change it.')).toBeInTheDocument()
    expect(within(dialog).getByLabelText('Subject')).toHaveValue('maths')

    // Two sections: none ticked for you.
    await user.click(within(dialog).getByLabelText('Section A'))
    await user.click(within(dialog).getByLabelText('Section B'))
    await user.type(within(dialog).getByLabelText('Homework'), 'Page 12')
    await user.click(within(dialog).getByRole('button', { name: 'Post homework' }))

    await waitFor(() =>
      expect(api.postHomework).toHaveBeenCalledWith({ sectionIds: ['sa', 'sb'], subjectId: 'maths', body: 'Page 12', dueOn: day(3) }),
    )
  })

  it('ticks the only section, and the filled-in day can be changed', async () => {
    const user = userEvent.setup()
    api.fetchHomeworkOptions.mockResolvedValue([OPTIONS[0]!])
    api.postHomework.mockResolvedValue(homework())
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Post homework' }))
    const dialog = await screen.findByRole('dialog')
    await waitFor(() => expect(within(dialog).getByLabelText('Section A')).toBeChecked())
    expect(within(dialog).getByText('Your only section for this subject, ticked for you.')).toBeInTheDocument()

    const due = within(dialog).getByLabelText('Due on')
    await waitFor(() => expect(due).toHaveValue(day(3)))
    await user.clear(due)
    await user.type(due, day(5))
    expect(within(dialog).queryByText(/filled in for you\. You can change it/)).not.toBeInTheDocument()
    await user.type(within(dialog).getByLabelText('Homework'), 'Learn table of 7')
    await user.click(within(dialog).getByRole('button', { name: 'Post homework' }))

    await waitFor(() => expect(api.postHomework).toHaveBeenCalledWith(expect.objectContaining({ sectionIds: ['sa'], dueOn: day(5) })))
  })

  it('refuses a file that is not a PDF or a photo, and sends a PDF after the homework is saved', async () => {
    const user = userEvent.setup({ applyAccept: false })
    api.fetchHomeworkOptions.mockResolvedValue([OPTIONS[0]!])
    api.postHomework.mockResolvedValue(homework({ id: 'h-new' }))
    api.uploadHomeworkFile.mockResolvedValue(homework({ id: 'h-new' }))
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Post homework' }))
    const dialog = await screen.findByRole('dialog')
    await waitFor(() => expect(within(dialog).getByLabelText('Section A')).toBeChecked())

    await user.upload(within(dialog).getByLabelText('Choose file'), new File(['hello'], 'notes.txt', { type: 'text/plain' }))
    expect(await within(dialog).findByText(/notes\.txt: Only a PDF or a photo/)).toBeInTheDocument()

    const pdf = new File(['%PDF-1.4'], 'sheet.pdf', { type: 'application/pdf' })
    await user.upload(within(dialog).getByLabelText('Choose file'), pdf)
    expect(await within(dialog).findByText('sheet.pdf')).toBeInTheDocument()

    await user.type(within(dialog).getByLabelText('Homework'), 'Do the sheet')
    await user.click(within(dialog).getByRole('button', { name: 'Post homework' }))
    await waitFor(() => expect(api.uploadHomeworkFile).toHaveBeenCalledWith('h-new', pdf, 'sheet.pdf'))
  })

  it('allows at most three attachments', async () => {
    const user = userEvent.setup()
    api.fetchHomeworkOptions.mockResolvedValue([OPTIONS[0]!])
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Post homework' }))
    const dialog = await screen.findByRole('dialog')
    const four = ['a', 'b', 'c', 'd'].map((n) => new File(['%PDF-1.4'], `${n}.pdf`, { type: 'application/pdf' }))
    await user.upload(within(dialog).getByLabelText('Choose file'), four)
    expect(await within(dialog).findByText('A homework can have at most 3 attachments.')).toBeInTheDocument()
  })

  it('my own homework can be changed, posted again and deleted; earlier homework is folded away', async () => {
    const user = userEvent.setup()
    api.fetchHomeworkLists.mockResolvedValue({
      ...EMPTY,
      mine: [homework(), homework({ id: 'h-old', body: 'Old work', dueOn: day(-2) })],
    })
    api.repeatHomework.mockResolvedValue(homework({ id: 'h-2' }))
    renderPage()

    const mine = await screen.findByRole('region', { name: 'Posted by me' })
    const card = within(mine).getAllByRole('article', { name: 'Mathematics homework' })[0]!
    expect(within(card).getByText('Due tomorrow')).toBeInTheDocument()
    expect(within(card).getByRole('button', { name: 'Change' })).toBeInTheDocument()
    expect(within(card).getByRole('button', { name: 'Delete' })).toBeInTheDocument()
    expect(within(mine).getByText('Earlier homework (1)')).toBeInTheDocument()

    await user.click(within(card).getByRole('button', { name: 'Post again' }))
    const dialog = await screen.findByRole('dialog')
    await waitFor(() => expect(within(dialog).getByLabelText('Due on')).toHaveValue(day(3)))
    await user.click(within(dialog).getByRole('button', { name: 'Post again' }))
    await waitFor(() => expect(api.repeatHomework).toHaveBeenCalledWith('h-1', day(3)))
  })

  it("a class teacher sees their class's homework from another teacher, without buttons", async () => {
    api.fetchHomeworkLists.mockResolvedValue({
      ...EMPTY,
      myClassSections: ['Grade 5 - A'],
      myClass: [homework({ id: 'h-9', subjectName: 'Science', postedBy: 'Tara Teacher', mine: false })],
    })
    renderPage()

    const myClass = await screen.findByRole('region', { name: 'My class: Grade 5 - A' })
    const card = within(myClass).getByRole('article', { name: 'Science homework' })
    expect(within(card).getByText(/Tara Teacher/)).toBeInTheDocument()
    expect(within(card).queryByRole('button', { name: 'Change' })).not.toBeInTheDocument()
    expect(within(card).queryByRole('button', { name: 'Delete' })).not.toBeInTheDocument()
  })

  it('deleting my own homework asks first', async () => {
    const user = userEvent.setup()
    api.fetchHomeworkLists.mockResolvedValue({ ...EMPTY, mine: [homework()] })
    api.deleteHomework.mockResolvedValue()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Delete' }))
    const confirm = await screen.findByRole('dialog')
    await user.click(within(confirm).getByRole('button', { name: 'Delete homework' }))
    await waitFor(() => expect(api.deleteHomework).toHaveBeenCalledWith('h-1'))
  })

  it('opens an attachment through the signed-in call', async () => {
    const user = userEvent.setup()
    api.fetchHomeworkLists.mockResolvedValue({
      ...EMPTY,
      mine: [homework({ files: [{ id: 'f-1', fileName: 'sheet.pdf', contentType: 'application/pdf', sizeBytes: 2048 }] })],
    })
    api.openHomeworkFile.mockResolvedValue()
    renderPage()

    await user.click(await screen.findByRole('button', { name: /sheet\.pdf/ }))
    expect(api.openHomeworkFile).toHaveBeenCalledWith('/homework/files/f-1', 'sheet.pdf')
  })
})

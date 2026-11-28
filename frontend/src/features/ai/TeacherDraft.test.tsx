import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as aiApi from '@/api/endpoints/ai'
import * as homeworkApi from '@/api/endpoints/homework'
import type { AiStatus, HomeworkLists, HomeworkPostOption } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { HomeworkPage } from '@/features/homework/HomeworkPage'
import { QUESTION_PAPER_KEY, splitAnswerKey } from './questionPaper'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }),
}))
vi.mock('@/api/endpoints/ai', () => ({ fetchAiStatus: vi.fn(), draftForTeacher: vi.fn() }))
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

const ai = vi.mocked(aiApi)
const homework = vi.mocked(homeworkApi)

const OPTIONS: HomeworkPostOption[] = [
  { classId: 'c5', className: 'Grade 5', sectionId: 'sa', sectionName: 'A', subjectId: 'maths', subjectName: 'Mathematics' },
]
const EMPTY: HomeworkLists = { mine: [], myClassSections: [], myClass: [] }
const ON: AiStatus = { inPlan: true, staffOn: true, studentHelperOn: false, simulated: true, remaining: 299 }
const MCQ_TEXT = '1. What is 1/2 + 1/2?\n(a) 1\n(b) 2\n(c) 1/4\n(d) 0\n\nAnswer key\n1. (a)'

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
  localStorage.clear()
  auth.permissions = ['homework:post', 'homework:read']
  homework.fetchHomeworkLists.mockResolvedValue(EMPTY)
  homework.fetchHomeworkOptions.mockResolvedValue(OPTIONS)
  homework.fetchNextSchoolDay.mockResolvedValue('2099-01-02')
  ai.draftForTeacher.mockResolvedValue({ kind: 'MCQ', className: 'Grade 5', subjectName: 'Mathematics', topic: 'Fractions', text: MCQ_TEXT })
})

describe('Draft with AI, for teachers', () => {
  it('is not offered while the school has AI off', async () => {
    ai.fetchAiStatus.mockResolvedValue({ ...ON, staffOn: false })
    renderPage()

    expect(await screen.findByRole('button', { name: 'Post homework' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Draft with AI' })).not.toBeInTheDocument()
  })

  it('sends only the class, subject and topic, and the edited draft becomes the homework text', async () => {
    ai.fetchAiStatus.mockResolvedValue(ON)
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Draft with AI' }))
    const dialog = await screen.findByRole('dialog', { name: 'Draft with AI' })
    expect(within(dialog).getByText(/Sample answers for now/)).toBeInTheDocument()
    await user.selectOptions(within(dialog).getByLabelText('What to draft'), 'MCQ')
    expect(await within(dialog).findByRole('option', { name: 'Mathematics' })).toBeInTheDocument()
    await user.type(within(dialog).getByLabelText('Topic'), 'Fractions')
    await user.clear(within(dialog).getByLabelText('How many'))
    await user.type(within(dialog).getByLabelText('How many'), '5')
    await user.click(within(dialog).getByRole('button', { name: 'Draft' }))

    expect(ai.draftForTeacher).toHaveBeenCalledWith({ kind: 'MCQ', classId: 'c5', subjectId: 'maths', topic: 'Fractions', count: 5 })
    const box = await within(dialog).findByLabelText('The draft')
    expect(box).toHaveValue(MCQ_TEXT)
    expect(within(dialog).getByText('AI can make mistakes. Check before you use it.')).toBeInTheDocument()
    await user.type(box, '\nExtra line')
    await user.click(within(dialog).getByRole('button', { name: 'Use as homework' }))

    const form = await screen.findByRole('dialog', { name: /homework/i })
    expect(within(form).getByDisplayValue(/Extra line/)).toBeInTheDocument()
    expect(homework.postHomework).not.toHaveBeenCalled()
  })

  it('hands the edited draft to the question-paper printout', async () => {
    ai.fetchAiStatus.mockResolvedValue(ON)
    const open = vi.spyOn(window, 'open').mockReturnValue(null)
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Draft with AI' }))
    const dialog = await screen.findByRole('dialog', { name: 'Draft with AI' })
    expect(await within(dialog).findByRole('option', { name: 'Mathematics' })).toBeInTheDocument()
    await user.type(within(dialog).getByLabelText('Topic'), 'Fractions')
    await user.click(within(dialog).getByRole('button', { name: 'Draft' }))
    await user.click(await within(dialog).findByRole('button', { name: 'Print as question paper' }))

    expect(open).toHaveBeenCalledWith('/print/question-paper', '_blank')
    expect(JSON.parse(localStorage.getItem(QUESTION_PAPER_KEY)!)).toMatchObject({
      className: 'Grade 5', subjectName: 'Mathematics', topic: 'Fractions', text: MCQ_TEXT,
    })
    open.mockRestore()
  })
})

describe('The question paper', () => {
  it('puts the answer key apart, for its own page', () => {
    expect(splitAnswerKey(MCQ_TEXT)).toEqual({ questions: '1. What is 1/2 + 1/2?\n(a) 1\n(b) 2\n(c) 1/4\n(d) 0', answers: '1. (a)' })
    expect(splitAnswerKey('1. Name two plants.')).toEqual({ questions: '1. Name two plants.', answers: null })
  })
})

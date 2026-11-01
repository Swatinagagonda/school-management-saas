import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academicsApi from '@/api/endpoints/academics'
import type { ClassSetupStatus } from '@/api/types'
import { ClassSetupGuide } from './ClassSetupGuide'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))
vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }) }))
vi.mock('@/api/endpoints/academics', () => ({ fetchClassSetup: vi.fn() }))

const status = (over: Partial<ClassSetupStatus> = {}): ClassSetupStatus => ({
  classes: 4, classesWithoutSections: 0, sectionsWithoutClassTeacher: 0, firstClassMissingSections: null,
  classesWithoutSubjects: 0, classesWithSubjectsUntaught: 0, firstClassMissingTeachers: null, studentsNotInAClass: 0, firstSection: 's-a',
  ...over,
})

function renderGuide(onAddClass = vi.fn()) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ClassSetupGuide onAddClass={onAddClass} />
      </MemoryRouter>
    </QueryClientProvider>,
  )
  return onAddClass
}

beforeEach(() => {
  vi.resetAllMocks()
  localStorage.clear()
  auth.permissions = ['academics:read', 'academics:manage', 'student:update']
})

describe('The class set-up guide', () => {
  it('ticks what is done, says what is missing at the first open step, and its Next step opens the right page', async () => {
    vi.mocked(academicsApi.fetchClassSetup).mockResolvedValue(status({ classesWithSubjectsUntaught: 2, firstClassMissingTeachers: 'c6', studentsNotInAClass: 5 }))
    renderGuide()
    const steps = within(await screen.findByRole('navigation', { name: 'Class setup steps' }))
    expect(steps.getAllByRole('listitem').map((li) => li.textContent)).toEqual(['Add classes', 'Sections and class teachers', '3Subjects & teachers', '4Students in classes'])
    expect(steps.getByText('Subjects & teachers').closest('[aria-current="step"]')).not.toBeNull()
    expect(screen.getByTestId('setup-missing')).toHaveTextContent('Subjects & teachers: 2 classes have subjects without a teacher.')
    expect(screen.getByRole('link', { name: 'Next step' })).toHaveAttribute('href', '/academics/classes/c6/curriculum')
  })

  it('a missing class teacher keeps step 2 open, and its Next step stays on this page', async () => {
    vi.mocked(academicsApi.fetchClassSetup).mockResolvedValue(status({ sectionsWithoutClassTeacher: 3, firstClassMissingSections: 'c5' }))
    renderGuide()
    expect(await screen.findByTestId('setup-missing')).toHaveTextContent('Sections and class teachers: 3 sections have no class teacher.')
    expect(screen.getByRole('button', { name: 'Next step' })).toBeInTheDocument()
  })

  it('with no classes, Next step opens the Add class form', async () => {
    vi.mocked(academicsApi.fetchClassSetup).mockResolvedValue(status({ classes: 0, firstSection: null }))
    const onAddClass = renderGuide()
    await userEvent.click(await screen.findByRole('button', { name: 'Next step' }))
    expect(onAddClass).toHaveBeenCalled()
  })

  it('all done, it folds to one line that opens again', async () => {
    vi.mocked(academicsApi.fetchClassSetup).mockResolvedValue(status())
    renderGuide()
    expect(await screen.findByTestId('setup-complete')).toHaveTextContent('Class setup complete ✓')
    expect(screen.queryByRole('navigation', { name: 'Class setup steps' })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Show steps' }))
    expect(screen.getByRole('navigation', { name: 'Class setup steps' })).toBeInTheDocument()
  })

  it('someone who can only place students sees the other steps greyed; a teacher sees no guide', async () => {
    auth.permissions = ['academics:read', 'student:update']
    vi.mocked(academicsApi.fetchClassSetup).mockResolvedValue(status({ sectionsWithoutClassTeacher: 3, firstClassMissingSections: 'c5', studentsNotInAClass: 2 }))
    renderGuide()
    const steps = within(await screen.findByRole('navigation', { name: 'Class setup steps' }))
    expect(steps.queryByRole('link', { name: /Sections and class teachers/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Next step/ })).not.toBeInTheDocument()
  })

  it('is not shown to a teacher', () => {
    auth.permissions = ['academics:read']
    renderGuide()
    expect(screen.queryByRole('navigation', { name: 'Class setup steps' })).not.toBeInTheDocument()
    expect(academicsApi.fetchClassSetup).not.toHaveBeenCalled()
  })
})

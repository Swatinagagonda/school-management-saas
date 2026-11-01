import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academicsApi from '@/api/endpoints/academics'
import * as staffApi from '@/api/endpoints/staff'
import type { SchoolClassResponse } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { ClassesPage } from './ClassesPage'

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { permissions: ['academics:read', 'academics:manage'] },
    can: () => true,
  }),
}))
vi.mock('@/api/endpoints/academics', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/api/endpoints/academics')>()),
  fetchClasses: vi.fn(),
  fetchClassSetup: vi.fn(),
}))
vi.mock('@/api/endpoints/staff', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/api/endpoints/staff')>()),
  fetchTeachers: vi.fn(),
}))

/**
 * The server leaves null fields out of its JSON, so a section with no limit
 * arrives with no `capacity` at all -- the case that used to print
 * "0 of undefined seats".
 */
const CLASS_5 = {
  id: 'c5', name: 'Class 5', numericLevel: 5, displayOrder: 5, campusId: null, campusName: null, totalStudents: 0,
  sections: [
    { id: 's-a', name: 'A', displayName: 'Class 5 - A', classId: 'c5', className: 'Class 5', occupied: 0,
      classTeacherId: null, classTeacherName: null },
  ],
} as unknown as SchoolClassResponse

describe('ClassesPage', () => {
  beforeEach(() => {
    vi.mocked(academicsApi.fetchClasses).mockResolvedValue([CLASS_5])
    vi.mocked(academicsApi.fetchClassSetup).mockResolvedValue({
      classes: 1, classesWithoutSections: 0, sectionsWithoutClassTeacher: 1, firstClassMissingSections: 'c5',
      classesWithoutSubjects: 1, classesWithSubjectsUntaught: 0, firstClassMissingTeachers: 'c5', studentsNotInAClass: 0, firstSection: 's-a',
    })
    vi.mocked(staffApi.fetchTeachers).mockResolvedValue([])
  })

  function renderPage() {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <ToastProvider>
          <ConfirmProvider>
            <MemoryRouter>
              <ClassesPage />
            </MemoryRouter>
          </ConfirmProvider>
        </ToastProvider>
      </QueryClientProvider>,
    )
  }

  it('says "no capacity limit" when the section has none, never "undefined"', async () => {
    renderPage()
    expect(await screen.findByText(/0 students · no capacity limit/)).toBeInTheDocument()
    expect(screen.queryByText(/undefined/)).not.toBeInTheDocument()
  })

  it('opens a section and its subjects with single links, not buttons inside links', async () => {
    renderPage()
    const roster = await screen.findByRole('link', { name: 'Class list' })
    expect(roster).toHaveAttribute('href', '/academics/sections/s-a')
    expect(roster.querySelector('button')).toBeNull()
    const subjects = screen.getAllByRole('link', { name: 'Subjects & teachers' }).find((link) => link.getAttribute('href')?.endsWith('/curriculum'))
    expect(subjects?.querySelector('button')).toBeNull()
  })

  it('opens the edit form with an empty capacity box, not the word "undefined"', async () => {
    renderPage()
    await screen.findByText('Section A')
    // Edit is in the section's "⋯" menu since 2026-11-02.
    await userEvent.click(screen.getByRole('button', { name: 'More for Class 5 Section A' }))
    await userEvent.click(await screen.findByRole('menuitem', { name: 'Edit section' }))
    expect(await screen.findByLabelText(/^Capacity/)).toHaveValue(null)
  })
})

describe('ClassesPage tidy-up', () => {
  beforeEach(() => {
    vi.mocked(academicsApi.fetchClasses).mockResolvedValue([{
      ...CLASS_5,
      sections: [{ ...CLASS_5.sections[0]!, id: 's-b', name: 'Section B', displayName: 'Class 5 - Section B' }],
    } as SchoolClassResponse])
    vi.mocked(staffApi.fetchTeachers).mockResolvedValue([])
    vi.mocked(academicsApi.fetchClassSetup).mockResolvedValue({
      classes: 1, classesWithoutSections: 0, sectionsWithoutClassTeacher: 1, firstClassMissingSections: 'c5',
      classesWithoutSubjects: 1, classesWithSubjectsUntaught: 0, firstClassMissingTeachers: 'c5', studentsNotInAClass: 0, firstSection: 's-b',
    })
  })

  it('shows a section named "Section B" once, not "Section Section B", and keeps Edit and Delete in its ⋯ menu', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <ToastProvider><ConfirmProvider><MemoryRouter><ClassesPage /></MemoryRouter></ConfirmProvider></ToastProvider>
      </QueryClientProvider>,
    )
    expect(await screen.findByText('Section B')).toBeInTheDocument()
    expect(screen.queryByText('Section Section B')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^Delete/ })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'More for Class 5 Section B' }))
    expect(screen.getByRole('menuitem', { name: 'Edit section' })).toBeInTheDocument()
    expect(screen.getByRole('menuitem', { name: 'Delete section' })).toBeInTheDocument()
  })
})

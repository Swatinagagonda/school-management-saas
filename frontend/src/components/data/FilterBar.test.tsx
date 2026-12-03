import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academicsApi from '@/api/endpoints/academics'
import * as schoolApi from '@/api/endpoints/schoolAdmin'
import type { Campus, SchoolClassResponse } from '@/api/types'
import { CampusScopeProvider } from '@/features/scope/CampusScope'
import { FilterBar } from './FilterBar'
import { NO_CLASS_FILTER, type ClassFilter } from './table'

const auth = vi.hoisted(() => ({ permissions: ['academics:read', 'school:read'], campusId: null as string | null }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { id: 'u-1', permissions: auth.permissions, campusId: auth.campusId },
    can: (p: string) => auth.permissions.includes(p),
  }),
}))
vi.mock('@/api/endpoints/academics', () => ({ fetchClasses: vi.fn() }))
vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchCampuses: vi.fn() }))

function campus(id: string, name: string): Campus {
  return { id, name, code: id, primary: id === 'main', active: true }
}

function schoolClass(id: string, name: string, campusId: string | null, sections: string[]): SchoolClassResponse {
  return {
    id, name, numericLevel: 1, displayOrder: 1, campusId, campusName: null, totalStudents: 0,
    sections: sections.map((s) => ({ id: `${id}-${s}`, name: s })) as SchoolClassResponse['sections'],
  }
}

const seen: ClassFilter[] = []

function Harness() {
  const [value, setValue] = useState<ClassFilter>(NO_CLASS_FILTER)
  return (
    <FilterBar
      value={value}
      onChange={(v) => {
        seen.push(v)
        setValue(v)
      }}
    />
  )
}

function renderBar() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <CampusScopeProvider>
        <Harness />
      </CampusScopeProvider>
    </QueryClientProvider>,
  )
}

describe('FilterBar', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    localStorage.clear()
    auth.campusId = null
    seen.length = 0
    vi.mocked(academicsApi.fetchClasses).mockResolvedValue([
      schoolClass('c5', 'Class 5', null, ['A', 'B']),
      schoolClass('c6', 'Class 6', 'north', ['A']),
    ])
  })

  it('offers a class’s sections, and clears the section when the class changes', async () => {
    vi.mocked(schoolApi.fetchCampuses).mockResolvedValue([campus('main', 'Main')])
    renderBar()

    const section = await screen.findByLabelText('Section')
    expect(section).toBeDisabled()

    await userEvent.selectOptions(screen.getByLabelText('Class'), 'c5')
    await userEvent.selectOptions(section, 'c5-B')
    expect(seen.at(-1)).toEqual({ classId: 'c5', sectionId: 'c5-B' })

    await userEvent.selectOptions(screen.getByLabelText('Class'), 'c6')
    expect(seen.at(-1)).toEqual({ classId: 'c6', sectionId: '' })
    // One campus: nothing to choose, so no picker.
    expect(screen.queryByLabelText('Campus')).not.toBeInTheDocument()
  })

  it('with several campuses, a campus narrows the classes and is remembered', async () => {
    vi.mocked(schoolApi.fetchCampuses).mockResolvedValue([campus('main', 'Main'), campus('north', 'North')])
    renderBar()

    await userEvent.selectOptions(await screen.findByLabelText('Campus'), 'north')
    const classOptions = Array.from((screen.getByLabelText('Class') as HTMLSelectElement).options).map((o) => o.text)
    // Class 5 belongs to every campus; Class 6 only to North.
    expect(classOptions).toEqual(['All classes', 'Class 5', 'Class 6'])
    expect(localStorage.getItem('sm.campus.u-1')).toBe('north')

    await userEvent.selectOptions(screen.getByLabelText('Campus'), 'main')
    const mainOptions = Array.from((screen.getByLabelText('Class') as HTMLSelectElement).options).map((o) => o.text)
    expect(mainOptions).toEqual(['All classes', 'Class 5'])
  })

  it("a branch admin (Admin of one campus, 2026-12-01) is fixed to their campus: no picker, whatever was remembered", async () => {
    vi.mocked(schoolApi.fetchCampuses).mockResolvedValue([campus('main', 'Main'), campus('north', 'North')])
    localStorage.setItem('sm.campus.u-1', 'main')
    auth.campusId = 'north'
    renderBar()

    await screen.findByLabelText('Class')
    await vi.waitFor(() => {
      const options = Array.from((screen.getByLabelText('Class') as HTMLSelectElement).options).map((o) => o.text)
      expect(options).toEqual(['All classes', 'Class 5', 'Class 6'])
    })
    expect(screen.queryByLabelText('Campus')).not.toBeInTheDocument()
  })
})

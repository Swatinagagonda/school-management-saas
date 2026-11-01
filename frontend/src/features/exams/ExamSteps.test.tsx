import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ExamSteps } from './ExamSteps'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))
vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }) }))

function renderSteps(node: React.ReactNode) {
  render(<MemoryRouter>{node}</MemoryRouter>)
  return within(screen.getByRole('navigation', { name: 'Exam steps' }))
}

beforeEach(() => {
  auth.permissions = ['exam:manage', 'marks:enter', 'result:read']
})

describe('The four exam steps', () => {
  it('shows all four in order, the current one marked, the others one click away', () => {
    const steps = renderSteps(<ExamSteps current={3} />)
    // Done steps show a tick (no number); the rest their number.
    expect(steps.getAllByRole('listitem').map((li) => li.textContent)).toEqual(['Create exam', 'Schedule papers', '3Enter marks', '4Release results'])
    expect(steps.getByText('Enter marks').closest('[aria-current="step"]')).not.toBeNull()
    expect(steps.getByRole('link', { name: /Create exam/ })).toHaveAttribute('href', '/exams')
    expect(steps.getByRole('link', { name: /Release results/ })).toHaveAttribute('href', '/exams/results')
  })

  it("a teacher sees the steps that are not theirs greyed, with no link; nothing is newly allowed", () => {
    auth.permissions = ['marks:enter', 'result:read']
    const steps = renderSteps(<ExamSteps current={3} />)
    expect(steps.queryByRole('link', { name: /Create exam/ })).not.toBeInTheDocument()
    expect(steps.queryByRole('link', { name: /Schedule papers/ })).not.toBeInTheDocument()
    expect(steps.getByText('Create exam').closest('[title="Not part of your role"]')).not.toBeNull()
    expect(steps.getByRole('link', { name: /Release results/ })).toBeInTheDocument()
  })

  it('a "Next step" button carries what is already chosen', () => {
    render(
      <MemoryRouter>
        <ExamSteps current={3} next={{ label: 'Release results', to: '/exams/results?examId=x1&sectionId=a5' }} />
      </MemoryRouter>,
    )
    expect(screen.getByRole('link', { name: /Next step: Release results/ })).toHaveAttribute('href', '/exams/results?examId=x1&sectionId=a5')
  })
})

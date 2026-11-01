import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import type { PaperToMark } from '@/api/types'
import { MarksToEnterCard, PapersToMarkCard } from './PapersToMark'

const paper = (subject: string, section: string, entered: number, total = 40): PaperToMark => ({
  examId: 'x1', examName: 'Half Yearly', scheduleId: `p-${subject}`, subjectName: subject, className: 'Grade 5',
  sectionId: `s-${section}`, sectionName: section, examDate: '2026-12-07', entered, total,
})

function renderIt(node: React.ReactNode) {
  render(<MemoryRouter>{node}</MemoryRouter>)
}

describe('Papers to mark (marks page)', () => {
  it('lists the teacher\'s papers, unfinished first, each one click to open with exam, paper and section chosen', () => {
    renderIt(<PapersToMarkCard papers={[paper('English', 'A', 40), paper('English', 'B', 12)]} />)
    const card = within(screen.getByTestId('papers-to-mark'))
    expect(card.getByText('1 of yours still to finish')).toBeInTheDocument()
    const links = card.getAllByRole('link')
    expect(links[0]).toHaveTextContent('English · Grade 5 B')
    expect(links[0]).toHaveTextContent('12 of 40 entered')
    expect(links[0]).toHaveAttribute('href', '/exams/marks?examId=x1&scheduleId=p-English&sectionId=s-B')
    expect(links[1]).toHaveTextContent('All 40 entered')
  })

  it('marks the paper being entered, and shows the rest one click away when there are many', async () => {
    const many = Array.from({ length: 8 }, (_, i) => paper(`Subject ${i + 1}`, 'A', 0))
    renderIt(<PapersToMarkCard papers={many} currentScheduleId="p-Subject 2" currentSectionId="s-A" />)
    const card = within(screen.getByTestId('papers-to-mark'))
    expect(card.getAllByRole('link')).toHaveLength(6)
    expect(card.getAllByRole('link')[1]).toHaveAttribute('aria-current', 'true')
    await userEvent.click(card.getByRole('button', { name: 'Show all 8' }))
    expect(card.getAllByRole('link')).toHaveLength(8)
  })
})

describe('Marks to enter (dashboard)', () => {
  it('shows only the papers still missing marks, at most five, with a link to them all', () => {
    const papers = [paper('Maths', 'A', 40), ...Array.from({ length: 6 }, (_, i) => paper(`Subject ${i}`, 'A', 3))]
    renderIt(<MarksToEnterCard papers={papers} />)
    const card = within(screen.getByTestId('marks-to-enter'))
    expect(card.getByText('6 papers still to finish')).toBeInTheDocument()
    const rows = card.getAllByRole('link').filter((l) => l.textContent !== 'All')
    expect(rows).toHaveLength(5)
    expect(card.queryByText(/Maths/)).not.toBeInTheDocument()
    expect(card.getByRole('link', { name: 'All' })).toHaveAttribute('href', '/exams/marks')
  })

  it('is not shown when every paper has its marks', () => {
    renderIt(<MarksToEnterCard papers={[paper('Maths', 'A', 40)]} />)
    expect(screen.queryByTestId('marks-to-enter')).not.toBeInTheDocument()
  })
})

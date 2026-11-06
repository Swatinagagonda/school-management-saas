import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as portalApi from '@/api/endpoints/portal'
import { localToday } from '@/lib/dates'
import { HomeworkDueCard } from './HomeworkDueCard'

vi.mock('@/api/endpoints/portal', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/api/endpoints/portal')>()),
  fetchHomeworkDueNext: vi.fn(),
}))

const api = vi.mocked(portalApi)

function day(offset: number): string {
  const d = new Date(`${localToday()}T00:00:00`)
  d.setDate(d.getDate() + offset)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

function renderCard(student = false) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <HomeworkDueCard student={student} />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
})

describe('Homework due card', () => {
  it('lists each child with something due tomorrow, opening their Homework tab', async () => {
    api.fetchHomeworkDueNext.mockResolvedValue({
      dueOn: day(1),
      children: [{ childId: 'st-1', childName: 'Asha Rao', items: [{ subjectName: 'Mathematics', firstLine: 'Page 12' }] }],
    })
    renderCard()

    expect(await screen.findByRole('heading', { name: 'Homework due tomorrow' })).toBeInTheDocument()
    expect(screen.getByText('Asha Rao')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Mathematics: Page 12/ })).toHaveAttribute('href', '/portal/children/st-1/homework')
  })

  it('names the day when the next school day is not tomorrow (a Friday shows Monday)', async () => {
    api.fetchHomeworkDueNext.mockResolvedValue({
      dueOn: day(3),
      children: [{ childId: 'me', childName: 'Asha Rao', items: [{ subjectName: 'English', firstLine: 'Essay' }] }],
    })
    renderCard(true)

    const heading = await screen.findByRole('heading', { name: /^Homework due \w{3}, \d{1,2} \w{3}$/ })
    expect(heading).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /English: Essay/ })).toHaveAttribute('href', '/portal/me/homework')
    expect(screen.queryByText('Asha Rao')).not.toBeInTheDocument()
  })

  it('shows nothing when nothing is due', async () => {
    api.fetchHomeworkDueNext.mockResolvedValue({ dueOn: day(1), children: [] })
    const { container } = renderCard()
    await vi.waitFor(() => expect(api.fetchHomeworkDueNext).toHaveBeenCalled())
    expect(container).toBeEmptyDOMElement()
  })
})

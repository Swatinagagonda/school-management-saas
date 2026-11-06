import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as homeworkApi from '@/api/endpoints/homework'
import * as portalApi from '@/api/endpoints/portal'
import type { Homework } from '@/api/types'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { localToday } from '@/lib/dates'
import { PortalHomeworkPage } from './PortalHomeworkPage'

vi.mock('@/api/endpoints/portal', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/api/endpoints/portal')>()),
  fetchHomework: vi.fn(),
}))

vi.mock('@/api/endpoints/homework', () => ({ openHomeworkFile: vi.fn() }))

const portal = vi.mocked(portalApi)
const files = vi.mocked(homeworkApi)

function day(offset: number): string {
  const d = new Date(`${localToday()}T00:00:00`)
  d.setDate(d.getDate() + offset)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

function homework(overrides: Partial<Homework>): Homework {
  return {
    id: 'h-1', classId: 'c5', className: 'Grade 5', subjectId: 'maths', subjectName: 'Mathematics',
    sections: [{ id: 'sa', name: 'Grade 5 - A' }], body: 'Page 12', dueOn: day(1), postedBy: 'Sana Teacher',
    mine: false, files: [], postedAt: '2026-11-06T08:00:00Z', sentNowAt: null, ...overrides,
  }
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <MemoryRouter initialEntries={['/portal/children/st-1/homework']}>
          <Routes>
            <Route path="/portal/children/:childId/homework" element={<PortalHomeworkPage />} />
          </Routes>
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
})

describe('Homework in the portal', () => {
  it('shows what is due soonest first, folds earlier homework away, and has no buttons to hand in', async () => {
    portal.fetchHomework.mockResolvedValue([
      homework({ id: 'h-3', subjectName: 'Science', dueOn: day(4) }),
      homework({ id: 'h-1', subjectName: 'Mathematics', dueOn: day(0) }),
      homework({ id: 'h-0', subjectName: 'English', dueOn: day(-3) }),
    ])
    renderPage()

    const cards = await screen.findAllByRole('article')
    expect(cards.map((c) => c.getAttribute('aria-label'))).toEqual([
      'Mathematics homework', 'Science homework', 'English homework',
    ])
    expect(screen.getByText('Due today')).toBeInTheDocument()
    expect(screen.getByText('Earlier homework (1)')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Delete|Change|Done/ })).not.toBeInTheDocument()
    expect(portal.fetchHomework).toHaveBeenCalledWith({ kind: 'child', childId: 'st-1' })
  })

  it('opens an attachment by the child’s own address', async () => {
    const user = userEvent.setup()
    portal.fetchHomework.mockResolvedValue([
      homework({ files: [{ id: 'f-1', fileName: 'board.jpg', contentType: 'image/jpeg', sizeBytes: 300_000 }] }),
    ])
    files.openHomeworkFile.mockResolvedValue()
    renderPage()

    await user.click(await screen.findByRole('button', { name: /board\.jpg/ }))
    expect(files.openHomeworkFile).toHaveBeenCalledWith('/portal/children/st-1/homework/files/f-1', 'board.jpg')
  })

  it('says so when there is no homework yet', async () => {
    portal.fetchHomework.mockResolvedValue([])
    renderPage()
    expect(await screen.findByText('No homework yet')).toBeInTheDocument()
  })
})

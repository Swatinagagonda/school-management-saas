import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as studentsApi from '@/api/endpoints/students'
import type { StudentDetail } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { StudentPhotoCard } from './StudentPhotoCard'

vi.mock('@/api/endpoints/students', () => ({ uploadStudentPhoto: vi.fn(), removeStudentPhoto: vi.fn() }))

const ASHA = { id: 's1', firstName: 'Asha', fullName: 'Asha Rao', photoUrl: undefined } as unknown as StudentDetail

function renderCard(canEdit = true) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <StudentPhotoCard student={ASHA} canEdit={canEdit} />
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

describe('StudentPhotoCard', () => {
  beforeEach(() => vi.resetAllMocks())

  it('uploads a JPEG', async () => {
    vi.mocked(studentsApi.uploadStudentPhoto).mockResolvedValue(ASHA)
    renderCard()
    const file = new File([new Uint8Array([0xff, 0xd8, 0xff])], 'asha.jpg', { type: 'image/jpeg' })
    await userEvent.upload(document.getElementById('student-photo-file') as HTMLInputElement, file)
    await waitFor(() => expect(studentsApi.uploadStudentPhoto).toHaveBeenCalledWith('s1', file))
  })

  it('refuses an SVG before sending it', async () => {
    renderCard()
    const svg = new File(['<svg/>'], 'x.svg', { type: 'image/svg+xml' })
    await userEvent.upload(document.getElementById('student-photo-file') as HTMLInputElement, svg, { applyAccept: false })
    expect(await screen.findByText('Choose a PNG, JPEG or WebP image.')).toBeInTheDocument()
    expect(studentsApi.uploadStudentPhoto).not.toHaveBeenCalled()
  })

  it('shows initials and no upload controls to someone who cannot edit', () => {
    renderCard(false)
    expect(screen.getByText('AR')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /upload photo/i })).not.toBeInTheDocument()
  })
})

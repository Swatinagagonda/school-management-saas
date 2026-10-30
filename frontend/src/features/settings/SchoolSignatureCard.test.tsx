import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as client from '@/api/client'
import * as schoolApi from '@/api/endpoints/schoolAdmin'
import { SchoolSignatureCard } from './SchoolSignatureCard'

const toast = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => toast }))
vi.mock('@/components/ui/ConfirmProvider', () => ({ useConfirm: () => () => Promise.resolve(true) }))
vi.mock('@/api/endpoints/schoolAdmin', () => ({ uploadSchoolSignature: vi.fn(), removeSchoolSignature: vi.fn() }))
vi.mock('@/api/client', async (original) => ({
  ...(await original<typeof import('@/api/client')>()),
  fetchImageDataUrl: vi.fn(),
}))

function renderCard(signatureUrl?: string) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={queryClient}>
      <SchoolSignatureCard signatureUrl={signatureUrl} />
    </QueryClientProvider>,
  )
}

beforeEach(() => vi.clearAllMocks())

describe("The principal's signature", () => {
  it('no signature yet: says so and offers an upload, which saves the file', async () => {
    const user = userEvent.setup()
    vi.mocked(schoolApi.uploadSchoolSignature).mockResolvedValue({} as never)
    renderCard()

    expect(screen.getByLabelText('No signature yet')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Remove' })).not.toBeInTheDocument()
    const file = new File(['png'], 'signature.png', { type: 'image/png' })
    await user.upload(screen.getByLabelText('Choose a signature file'), file)

    await waitFor(() => expect(schoolApi.uploadSchoolSignature).toHaveBeenCalled())
    expect(vi.mocked(schoolApi.uploadSchoolSignature).mock.calls[0]![0]).toBe(file)
    expect(toast.success).toHaveBeenCalledWith('Signature updated. It prints on every ID card.')
  })

  it('a file that is not a picture is refused before uploading', async () => {
    const user = userEvent.setup({ applyAccept: false })
    renderCard()
    await user.upload(screen.getByLabelText('Choose a signature file'), new File(['x'], 'sig.pdf', { type: 'application/pdf' }))
    expect(await screen.findByText('Choose a PNG, JPEG or WebP image.')).toBeInTheDocument()
    expect(schoolApi.uploadSchoolSignature).not.toHaveBeenCalled()
  })

  it('a signature on file: shown on white, with Replace and Remove', async () => {
    const user = userEvent.setup()
    vi.mocked(client.fetchImageDataUrl).mockResolvedValue('data:image/png;base64,AAAA')
    vi.mocked(schoolApi.removeSchoolSignature).mockResolvedValue({} as never)
    renderCard('/settings/school/signature?v=1')

    expect(await screen.findByRole('img', { name: "Principal's signature" })).toHaveAttribute('src', 'data:image/png;base64,AAAA')
    expect(client.fetchImageDataUrl).toHaveBeenCalledWith('/settings/school/signature?v=1')
    expect(screen.getByRole('button', { name: 'Replace signature' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Remove' }))
    await waitFor(() => expect(schoolApi.removeSchoolSignature).toHaveBeenCalled())
    expect(toast.success).toHaveBeenCalledWith('Signature removed.')
  })
})

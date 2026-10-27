import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as client from '@/api/client'
import { SchoolMark } from './SchoolMark'
import { Sidebar } from './Sidebar'

const auth = vi.hoisted(() => ({ user: {} as Record<string, unknown> }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ user: auth.user, can: () => false }),
}))
vi.mock('@/api/client', async (original) => ({
  ...(await original<typeof import('@/api/client')>()),
  fetchImageDataUrl: vi.fn(),
}))

const LOGO = 'data:image/png;base64,iVBORw0KGgo='

function renderIt(node: React.ReactNode) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter>{node}</MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  auth.user = { schoolName: 'Green Valley Public School', permissions: [] }
})

describe("The school's mark beside its name", () => {
  it('without a logo uploaded: the graduation cap, and nothing is fetched', () => {
    renderIt(<SchoolMark />)
    expect(screen.queryByTestId('school-logo')).not.toBeInTheDocument()
    expect(client.fetchImageDataUrl).not.toHaveBeenCalled()
  })

  it('with a logo: the logo, from its versioned address, fitted inside a white circle and never stretched', async () => {
    auth.user = { ...auth.user, schoolLogoUrl: '/settings/school/logo?v=7f3a9c' }
    vi.mocked(client.fetchImageDataUrl).mockResolvedValue(LOGO)
    renderIt(<SchoolMark />)

    const logo = await screen.findByTestId('school-logo')
    expect(client.fetchImageDataUrl).toHaveBeenCalledWith('/settings/school/logo?v=7f3a9c')
    expect(logo).toHaveAttribute('src', LOGO)
    // Until it has loaded and been measured, object-contain keeps the logo's own shape inside the circle.
    expect(logo).toHaveClass('size-full', 'object-contain')
    expect(logo.parentElement).toHaveClass('rounded-full', 'overflow-hidden', 'bg-white', 'p-1.5')
    // The school's name is shown beside it, so the picture itself says nothing more.
    expect(logo).toHaveAttribute('alt', '')
  })

  it('a logo close to square, such as a photo, fills its circle like a profile picture; a wide or tall one stays fitted', async () => {
    auth.user = { ...auth.user, schoolLogoUrl: '/settings/school/logo?v=7f3a9c' }
    vi.mocked(client.fetchImageDataUrl).mockResolvedValue(LOGO)
    renderIt(<SchoolMark />)
    const logo = await screen.findByTestId('school-logo')

    /** The picture finishes loading at this size. */
    function loads(width: number, height: number) {
      Object.defineProperty(logo, 'naturalWidth', { configurable: true, value: width })
      Object.defineProperty(logo, 'naturalHeight', { configurable: true, value: height })
      fireEvent.load(logo)
    }

    for (const [width, height] of [[400, 400], [300, 400], [450, 300], [300, 450]] as const) {
      loads(width, height)
      expect(logo, `${width}x${height}`).toHaveAttribute('data-fit', 'fill')
      expect(logo).toHaveClass('object-cover')
      // Edge to edge: no white margin inside the circle.
      expect(logo.parentElement).not.toHaveClass('p-1.5')
    }
    for (const [width, height] of [[480, 160], [160, 480], [460, 300]] as const) {
      loads(width, height)
      expect(logo, `${width}x${height}`).toHaveAttribute('data-fit', 'fit')
      expect(logo).toHaveClass('object-contain')
      expect(logo.parentElement).toHaveClass('p-1.5')
    }
  })

  it('a logo that cannot be fetched falls back to the cap', async () => {
    auth.user = { ...auth.user, schoolLogoUrl: '/settings/school/logo?v=gone' }
    vi.mocked(client.fetchImageDataUrl).mockRejectedValue(new Error('404'))
    renderIt(<SchoolMark />)
    await vi.waitFor(() => expect(client.fetchImageDataUrl).toHaveBeenCalled())
    expect(screen.queryByTestId('school-logo')).not.toBeInTheDocument()
  })

  it('in the collapsed menu, where the name is hidden, the logo is named after the school', async () => {
    auth.user = { ...auth.user, schoolLogoUrl: '/settings/school/logo?v=7f3a9c' }
    vi.mocked(client.fetchImageDataUrl).mockResolvedValue(LOGO)
    renderIt(<Sidebar collapsed onToggleCollapsed={() => {}} />)
    const logo = await screen.findByTestId('school-logo')
    expect(logo).toHaveAttribute('src', LOGO)
    expect(screen.getByRole('img', { name: 'Green Valley Public School' })).toBe(logo)
  })

  it('in the open menu, beside the name', async () => {
    auth.user = { ...auth.user, schoolLogoUrl: '/settings/school/logo?v=7f3a9c' }
    vi.mocked(client.fetchImageDataUrl).mockResolvedValue(LOGO)
    renderIt(<Sidebar />)
    expect(await screen.findByTestId('school-logo')).toBeInTheDocument()
    expect(screen.getByText('Green Valley Public School')).toBeInTheDocument()
  })
})

import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as client from '@/api/client'
import { MyPhoto } from './MyPhoto'
import { PersonPhoto } from './PersonPhoto'

vi.mock('@/api/client', async (original) => ({
  ...(await original<typeof import('@/api/client')>()),
  fetchImageDataUrl: vi.fn(),
}))

// Three shapes of upload. The circle must not depend on which one it is.
const SHAPES = {
  square: 'data:image/png;base64,c3F1YXJl',
  wide: 'data:image/png;base64,d2lkZQ==',
  tall: 'data:image/png;base64,dGFsbA==',
}

function renderIt(node: React.ReactNode) {
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>{node}</QueryClientProvider>,
  )
}

beforeEach(() => vi.resetAllMocks())

describe('People\'s photos are full circles', () => {
  it.each(Object.entries(SHAPES))('a %s upload fills a fixed circle from the centre, cropped by it, never stretched', async (_shape, data) => {
    vi.mocked(client.fetchImageDataUrl).mockResolvedValue(data)
    renderIt(<PersonPhoto name="Asha Rao" photoUrl="/students/x/photo?v=1" size="lg" />)
    const img = await screen.findByTestId('person-photo')
    expect(img).toHaveAttribute('src', data)
    // object-cover: the picture keeps its proportions and fills the circle.
    expect(img).toHaveClass('size-full', 'object-cover', 'object-center')
    // The circle is the wrapper: a fixed square, fully rounded, cropping what spills over.
    expect(img.parentElement).toHaveClass('size-12', 'rounded-full', 'overflow-hidden')
  })

  it('no photo: the initials in a circle', () => {
    renderIt(<PersonPhoto name="Asha Rao" size="sm" />)
    const initials = screen.getByText('AR')
    expect(initials).toHaveClass('rounded-full', 'size-8')
    expect(screen.queryByTestId('person-photo')).not.toBeInTheDocument()
  })
})

describe('The top bar shows my own photo', () => {
  it.each(Object.entries(SHAPES))('a %s photo of me, as a full circle', async (_shape, data) => {
    vi.mocked(client.fetchImageDataUrl).mockResolvedValue(data)
    renderIt(<MyPhoto name="Priya Nair" size="sm" />)
    const img = await screen.findByTestId('my-photo')
    expect(client.fetchImageDataUrl).toHaveBeenCalledWith('/me/photo')
    expect(img).toHaveClass('size-full', 'object-cover')
    expect(img.parentElement).toHaveClass('size-8', 'rounded-full', 'overflow-hidden')
  })

  it('no photo of me (a parent, say): my initials in a circle', async () => {
    vi.mocked(client.fetchImageDataUrl).mockRejectedValue(new Error('404'))
    renderIt(<MyPhoto name="Lata Rao" />)
    await vi.waitFor(() => expect(client.fetchImageDataUrl).toHaveBeenCalled())
    expect(screen.getByText('LR')).toHaveClass('rounded-full')
    expect(screen.queryByTestId('my-photo')).not.toBeInTheDocument()
  })
})

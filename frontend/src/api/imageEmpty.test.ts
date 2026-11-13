import { afterEach, describe, expect, it, vi } from 'vitest'
import { apiClient, fetchImageDataUrl } from './client'

/**
 * No photo comes back as an empty answer (204) since 2026-11-13, not a 404,
 * so the browser logs no error on every page. It reads as "no picture".
 */
describe('fetchImageDataUrl', () => {
  afterEach(() => vi.restoreAllMocks())

  it('turns an empty answer into "" so the initials show instead', async () => {
    vi.spyOn(apiClient, 'get').mockResolvedValue({ data: new Blob([]) })
    expect(await fetchImageDataUrl('/me/photo')).toBe('')
  })

  it('still turns a real picture into a data address', async () => {
    vi.spyOn(apiClient, 'get').mockResolvedValue({ data: new Blob(['png'], { type: 'image/png' }) })
    expect(await fetchImageDataUrl('/me/photo')).toMatch(/^data:image\/png;base64,/)
  })
})

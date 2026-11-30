import { AxiosError, AxiosHeaders, type InternalAxiosRequestConfig } from 'axios'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError, apiClient } from '@/api/client'
import {
  downloadAdmissionReceipt,
  fetchSectionIdCards,
  fetchSectionIdCardsPreview,
  fetchStudentIdCard,
  fetchStudentIdCardPreview,
} from './studentPdfs'
import * as reports from './reports'

vi.mock('./reports', async (original) => ({ ...(await original<typeof import('./reports')>()), saveBlob: vi.fn() }))

const realAdapter = apiClient.defaults.adapter

/** Answers every request the way the server would, without a network. */
function answer(reply: (config: InternalAxiosRequestConfig) => unknown) {
  apiClient.defaults.adapter = async (config) => reply(config) as never
}

beforeEach(() => vi.clearAllMocks())
afterEach(() => {
  apiClient.defaults.adapter = realAdapter
})

describe('Student PDFs', () => {
  it("one child's ID card: the PDF and the name the server gives it", async () => {
    const pdf = new Blob(['%PDF-1.7'], { type: 'application/pdf' })
    answer((config) => {
      expect(config.url).toBe('/students/st-1/id-card')
      expect(config.responseType).toBe('blob')
      return { data: pdf, status: 200, statusText: 'OK', config,
        headers: new AxiosHeaders({ 'content-disposition': 'attachment; filename="id-card-ADM-2026-000001.pdf"' }) }
    })
    expect(await fetchStudentIdCard('st-1')).toEqual({ blob: pdf, fileName: 'id-card-ADM-2026-000001.pdf' })
  })

  it('a section: its own address, and a sensible name if the server gives none', async () => {
    answer((config) => {
      expect(config.url).toBe('/academics/sections/sec-a/id-cards')
      return { data: new Blob(['%PDF']), status: 200, statusText: 'OK', config, headers: new AxiosHeaders() }
    })
    expect((await fetchSectionIdCards('sec-a')).fileName).toBe('id-cards.pdf')
  })

  it('a section in a look picked on the Print tab asks for that look; none asks for the saved one (2026-11-30)', async () => {
    const urls: string[] = []
    answer((config) => {
      urls.push(config.url!)
      return { data: new Blob(['%PDF']), status: 200, statusText: 'OK', config, headers: new AxiosHeaders() }
    })
    await fetchSectionIdCards('sec-a', 'MODERN_SIDEWAYS')
    await fetchSectionIdCards('sec-a')
    expect(urls).toEqual(['/academics/sections/sec-a/id-cards?look=MODERN_SIDEWAYS', '/academics/sections/sec-a/id-cards'])
  })

  it('previews: a picture ready for an <img>, with the totals the server sends', async () => {
    answer((config) => {
      const section = config.url === '/academics/sections/sec-a/id-cards/preview'
      expect([section, config.url === '/students/st-1/id-card/preview']).toContain(true)
      return { data: new Blob(['png'], { type: 'image/png' }), status: 200, statusText: 'OK', config,
        headers: new AxiosHeaders(section ? { 'x-cards': '10', 'x-pages': '2' } : { 'x-cards': '1', 'x-pages': '1' }) }
    })
    const one = await fetchStudentIdCardPreview('st-1')
    expect(one.image).toMatch(/^data:image\/png;base64,/)
    expect([one.cards, one.pages]).toEqual([1, 1])
    const section = await fetchSectionIdCardsPreview('sec-a')
    expect([section.cards, section.pages]).toEqual([10, 2])
  })

  it('the admission receipt is saved straight away under its name', async () => {
    answer((config) => {
      expect(config.url).toBe('/students/st-1/admission-receipt')
      return { data: new Blob(['%PDF']), status: 200, statusText: 'OK', config,
        headers: new AxiosHeaders({ 'content-disposition': 'attachment; filename="admission-receipt-ADM-2026-000001.pdf"' }) }
    })
    await downloadAdmissionReceipt('st-1')
    expect(reports.saveBlob).toHaveBeenCalledWith(expect.any(Blob), 'admission-receipt-ADM-2026-000001.pdf')
  })

  it("a refusal shows the server's own reason, though it came back packed as a file", async () => {
    const body = { status: 422, error: 'BUSINESS_RULE_VIOLATION',
      message: 'Only a student who is studying here gets an ID card. Gone Away has left the school.' }
    answer((config) => {
      const response = { data: new Blob([JSON.stringify(body)], { type: 'application/json' }), status: 422,
        statusText: 'Unprocessable', config, headers: new AxiosHeaders() }
      throw new AxiosError('422', 'ERR_BAD_REQUEST', config, null, response)
    })
    const refused = await fetchStudentIdCardPreview('st-9').catch((e: unknown) => e)
    expect(refused).toBeInstanceOf(ApiError)
    expect((refused as ApiError).message).toBe(body.message)
  })
})

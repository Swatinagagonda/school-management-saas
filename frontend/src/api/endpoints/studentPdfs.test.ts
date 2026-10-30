import { AxiosError, AxiosHeaders, type InternalAxiosRequestConfig } from 'axios'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError, apiClient } from '@/api/client'
import { downloadAdmissionReceipt, downloadSectionIdCards, downloadStudentIdCard } from './studentPdfs'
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

describe('Student PDF downloads', () => {
  it("saves one child's PDF under the name the server gives", async () => {
    const pdf = new Blob(['%PDF-1.7'], { type: 'application/pdf' })
    answer((config) => {
      expect(config.url).toBe('/students/st-1/id-card')
      expect(config.responseType).toBe('blob')
      return { data: pdf, status: 200, statusText: 'OK', config,
        headers: new AxiosHeaders({ 'content-disposition': 'attachment; filename="id-card-ADM-2026-000001.pdf"' }) }
    })
    await downloadStudentIdCard('st-1')
    expect(reports.saveBlob).toHaveBeenCalledWith(pdf, 'id-card-ADM-2026-000001.pdf')
  })

  it('a section: its own address, and a sensible name if the server gives none', async () => {
    answer((config) => {
      expect(config.url).toBe('/academics/sections/sec-a/id-cards')
      return { data: new Blob(['%PDF']), status: 200, statusText: 'OK', config, headers: new AxiosHeaders() }
    })
    await downloadSectionIdCards('sec-a')
    expect(reports.saveBlob).toHaveBeenCalledWith(expect.any(Blob), 'id-cards.pdf')
  })

  it("a refusal shows the server's own reason, though it came back packed as a file", async () => {
    const body = { status: 422, error: 'BUSINESS_RULE_VIOLATION',
      message: 'Only a student who is studying here gets an ID card. Gone Away has left the school.' }
    answer((config) => {
      const response = { data: new Blob([JSON.stringify(body)], { type: 'application/json' }), status: 422,
        statusText: 'Unprocessable', config, headers: new AxiosHeaders() }
      throw new AxiosError('422', 'ERR_BAD_REQUEST', config, null, response)
    })
    const refused = await downloadStudentIdCard('st-9').catch((e: unknown) => e)
    expect(refused).toBeInstanceOf(ApiError)
    expect((refused as ApiError).message).toBe(body.message)
    expect(reports.saveBlob).not.toHaveBeenCalled()
  })
  it('the admission receipt: its own address and file name', async () => {
    answer((config) => {
      expect(config.url).toBe('/students/st-1/admission-receipt')
      return { data: new Blob(['%PDF']), status: 200, statusText: 'OK', config,
        headers: new AxiosHeaders({ 'content-disposition': 'attachment; filename="admission-receipt-ADM-2026-000001.pdf"' }) }
    })
    await downloadAdmissionReceipt('st-1')
    expect(reports.saveBlob).toHaveBeenCalledWith(expect.any(Blob), 'admission-receipt-ADM-2026-000001.pdf')
  })
})

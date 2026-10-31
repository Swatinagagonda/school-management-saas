import { chromium, expect, test, type APIRequestContext, type Page } from '@playwright/test'
import { writeFileSync } from 'node:fs'
import { crc32 } from 'node:zlib'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import QRCode from 'qrcode'

/** Menu groups fold on a long menu: open this one, as a person would, unless it is open already. */
async function openMenuGroup(page: Page, group: string) {
  const heading = page.getByRole('button', { name: group, exact: true }).locator('visible=true').first()
  if ((await heading.getAttribute('aria-expanded')) === 'false') await heading.click()
}

/**
 * STEP 2E: staff check-in by QR card, the real flow.
 *
 * Twenty staff, twenty ID cards. Chromium is given a fake camera: a video
 * that holds the twenty cards up one after another, like an administrator at
 * the gate. The scan screen must mark all twenty present with nobody touching
 * it -- no button, no navigation -- in well under a minute, and a card seen a
 * second time (the video loops) must come back as "already marked".
 *
 * The school checks location, and the browser reports a position inside the
 * gate, so the proxy-attendance check is exercised on every scan.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `gate+${run}@e2e.test`, password: 'Checkin-Pass-2026' }
const SCHOOL = { latitude: 12.3052, longitude: 76.6551 }
const STAFF = 20

async function call<T>(api: APIRequestContext, method: 'get' | 'post' | 'put', path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api[method](API + path, {
    data,
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  expect(response.ok(), `${method.toUpperCase()} ${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

/** A PNG with a text note inserted after its header, the way metadata rides along in a file. */
function withTextChunk(png: Buffer, text: string): Buffer {
  const data = Buffer.concat([Buffer.from('Comment\0', 'latin1'), Buffer.from(text, 'latin1')])
  const type = Buffer.from('tEXt', 'latin1')
  const length = Buffer.alloc(4)
  length.writeUInt32BE(data.length)
  const crc = Buffer.alloc(4)
  crc.writeUInt32BE(crc32(Buffer.concat([type, data])))
  const afterHeader = 8 + 25   // signature, then the IHDR chunk
  const marked = Buffer.concat([png.subarray(0, afterHeader), length, type, data, crc, png.subarray(afterHeader)])
  expect(marked.includes(Buffer.from('76.6551E'))).toBe(true)
  return marked
}

/**
 * A YUV4MPEG2 video Chromium can play as a camera: each card for 0.8 s, then
 * 0.4 s of blank, at 10 frames a second. Grey only, so the colour planes are flat.
 */
function cardsVideo(payloads: string[]): string {
  const W = 640
  const H = 480
  const blank = Buffer.alloc(W * H, 235)
  const chroma = Buffer.alloc((W / 2) * (H / 2) * 2, 128)
  const frames: Buffer[] = []
  const frame = (luma: Buffer) => frames.push(Buffer.from('FRAME\n'), luma, chroma)

  for (const payload of payloads) {
    const qr = QRCode.create(payload, { errorCorrectionLevel: 'M' })
    const n = qr.modules.size
    const scale = Math.floor(320 / (n + 8))
    const size = (n + 8) * scale
    const left = Math.floor((W - size) / 2)
    const top = Math.floor((H - size) / 2)
    const luma = Buffer.from(blank)
    for (let y = 0; y < size; y++) {
      for (let x = 0; x < size; x++) {
        const row = Math.floor(y / scale) - 4
        const col = Math.floor(x / scale) - 4
        const dark = row >= 0 && col >= 0 && row < n && col < n && qr.modules.get(row, col)
        luma[(top + y) * W + left + x] = dark ? 16 : 250
      }
    }
    for (let i = 0; i < 8; i++) frame(luma)
    for (let i = 0; i < 4; i++) frame(blank)
  }

  const file = join(tmpdir(), `staff-cards-${run}.y4m`)
  writeFileSync(file, Buffer.concat([Buffer.from(`YUV4MPEG2 W${W} H${H} F10:1 Ip A1:1 C420jpeg\n`), ...frames]))
  return file
}

test('an administrator marks twenty staff present in well under a minute, without touching the screen', async ({ request }) => {
  test.setTimeout(240_000)

  // ------------------------------------------------------------ the school
  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Check-in School ${run}`, subdomain: `checkin-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: token } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)

  const hired: { id: string }[] = []
  for (let i = 1; i <= STAFF; i++) {
    hired.push(await call<{ id: string }>(request, 'post', '/staff', token, {
      firstName: `Staff${String(i).padStart(2, '0')}`, lastName: 'Kumar', gender: 'FEMALE', phone: `+9190000000${String(i).padStart(2, '0')}`,
      designation: 'Teacher', staffType: 'TEACHING', joiningDate: '2024-06-01',
    }))
  }

  // A photo carrying a location note, as a phone's picture would: it is
  // stored re-saved as a JPEG, with the note gone (Phase 16 review, finding 4).
  const photo = await QRCode.toBuffer('Staff01 photo', { type: 'png', width: 120 })
  const upload = await request.post(`${API}/staff/${hired[0]!.id}/photo`, {
    headers: { Authorization: `Bearer ${token}` },
    multipart: { file: { name: 'staff01.png', mimeType: 'image/png', buffer: withTextChunk(photo, 'GPS 12.3052N 76.6551E home') } },
  })
  expect(upload.ok(), await upload.text()).toBe(true)
  const stored = await request.get(`${API}/staff/${hired[0]!.id}/photo`, { headers: { Authorization: `Bearer ${token}` } })
  const storedBytes = await stored.body()
  expect(stored.headers()['content-type']).toBe('image/jpeg')
  expect(storedBytes.includes(Buffer.from('76.6551E'))).toBe(false)
  // Late only at the end of the day, so every scan in this run is on time.
  await call(request, 'put', '/staff-attendance/settings', token, {
    lateAfter: '23:59', requireLocation: true, latitude: SCHOOL.latitude, longitude: SCHOOL.longitude,
    radiusMeters: 200, requireNetwork: false, allowedNetworks: null,
  })
  const cards = await call<{ qrPayload: string }[]>(request, 'get', '/staff/checkin-cards', token)
  expect(cards).toHaveLength(STAFF)
  const video = cardsVideo(cards.map((card) => card.qrPayload))

  // ------------------------------------------------ a phone at the gate
  const browser = await chromium.launch({
    args: [
      '--use-fake-ui-for-media-stream',
      '--use-fake-device-for-media-stream',
      `--use-file-for-fake-video-capture=${video}`,
    ],
  })
  const context = await browser.newContext({
    baseURL: 'http://localhost:5173',
    viewport: { width: 390, height: 844 },
    geolocation: { latitude: SCHOOL.latitude + 0.0003, longitude: SCHOOL.longitude, accuracy: 15 },
    permissions: ['geolocation', 'camera'],
  })
  const page = await context.newPage()
  page.on('pageerror', (e) => console.log('[pageerror]', e.message))

  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  // From the menu: Staff attendance, then its Scan attendance tab; the camera opens straight away.
  await page.goto('/')
  await page.getByRole('button', { name: 'Open navigation' }).click()
  await openMenuGroup(page, 'Staff')
  await page.getByRole('link', { name: 'Staff attendance' }).first().click()
  await page.getByRole('navigation', { name: 'Staff attendance sections' }).getByRole('link', { name: 'Scan attendance' }).click()
  await expect(page).toHaveURL(/\/scan$/)
  const started = Date.now()

  await expect(page.getByText('Location ready')).toBeVisible()
  await expect(page.getByText(`${STAFF} marked present today`)).toBeVisible({ timeout: 60_000 })
  const seconds = (Date.now() - started) / 1000
  console.log(`${STAFF} staff marked present in ${seconds.toFixed(1)} s`)
  expect(seconds).toBeLessThan(60)
  // Still on the scan screen: nothing was clicked, nothing navigated.
  await expect(page).toHaveURL(/\/scan$/)

  // The video loops, so the first card comes round again: a different, clear answer.
  await expect(page.getByRole('status').filter({ hasText: 'Already marked' })).toBeVisible({ timeout: 40_000 })
  await expect(page.getByText(`${STAFF} marked present today`)).toBeVisible()

  // The register agrees: all twenty in, each by a scan.
  const board = await call<{ atSchool: number; notMarked: number; staff: { source?: string }[] }>(
    request, 'get', '/staff-attendance/day', token)
  expect(board.atSchool).toBe(STAFF)
  expect(board.notMarked).toBe(0)
  expect(board.staff.every((entry) => entry.source === 'QR')).toBe(true)

  await browser.close()
})

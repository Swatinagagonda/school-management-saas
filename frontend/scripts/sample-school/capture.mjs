// Captures the homepage's product screenshots from the Sample School that
// seed.mjs built, as small WebP files in public/home/screens/. Chromium does
// the WebP encoding, so no image tool is needed.
//
//   node scripts/sample-school/capture.mjs      (backend :8080, Vite :5173)
//
// The file names match src/features/home/media.ts. Replace any of them with a
// better picture of the same name and size, and the page picks it up.

import { chromium } from '@playwright/test'
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs'

const APP = process.env.APP ?? 'http://localhost:5173'
const sample = JSON.parse(readFileSync(new URL('./.sample-school.json', import.meta.url)))
const out = new URL('../../public/home/screens/', import.meta.url)
mkdirSync(out, { recursive: true })

/** Picks the n-th real choice (after the "Choose..." placeholder) of a labelled select. */
const choose = (label, n) => async (page) => {
  const select = page.getByLabel(label, { exact: true })
  const values = await select.locator('option').evaluateAll((options) => options.map((o) => o.value).filter(Boolean))
  await select.selectOption(values[Math.min(n, values.length - 1)])
}
const both = (...steps) => async (page) => { for (const step of steps) await step(page) }

/** [file, who signs in, path, viewport, output width, what to do before the picture] */
const DESKTOP = { width: 1280, height: 800 }
const PHONE = { width: 390, height: 844 }
// A recent receipt of the Sample School, to show as printed.
const API = APP.replace(':5173', ':8080') + '/api/v1'
const adminToken = (await (await fetch(API + '/auth/login', {
  method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(sample.admin),
})).json()).accessToken
const receipts = await (await fetch(API + '/finance/payments?page=0&size=1', { headers: { Authorization: `Bearer ${adminToken}` } })).json()
const receiptId = receipts.content[0].id

const RECEIPT = { width: 900, height: 900 }
const SHOTS = [
  ['dashboard', 'admin', '/', DESKTOP, 1440],
  ['receipt', 'admin', `/print/receipt/${receiptId}`, RECEIPT, 900],
  ['phone-parent', 'parent', '/portal', PHONE, 640],
  ['phone-attendance', 'teacher', '/attendance/mark', PHONE, 640,
    both(choose('Section', 0), (page) => page.getByRole('button', { name: 'All present' }).waitFor())],
]

const browser = await chromium.launch()
const encoder = await (await browser.newContext()).newPage()

async function toWebp(png, width) {
  return encoder.evaluate(async ({ b64, width }) => {
    const img = new Image()
    img.src = `data:image/png;base64,${b64}`
    await img.decode()
    const canvas = document.createElement('canvas')
    canvas.width = width
    canvas.height = Math.round(img.height * (width / img.width))
    const g = canvas.getContext('2d')
    g.imageSmoothingQuality = 'high'
    g.drawImage(img, 0, 0, canvas.width, canvas.height)
    return { data: canvas.toDataURL('image/webp', 0.8).split(',')[1], height: canvas.height }
  }, { b64: png.toString('base64'), width })
}

const sessions = new Map()
async function pageFor(who, viewport) {
  const key = `${who}:${viewport.width}`
  if (sessions.has(key)) return sessions.get(key)
  const context = await browser.newContext({ viewport, deviceScaleFactor: 2, locale: 'en-IN', timezoneId: 'Asia/Kolkata' })
  const page = await context.newPage()
  const { email, password } = sample[who]
  const door = who === 'parent' || who === 'student' ? '/portal/login' : '/login'
  await page.goto(APP + door)
  await page.getByLabel('Email').fill(email)
  await page.getByLabel('Password').fill(password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await page.waitForURL((url) => !url.pathname.endsWith('/login'))
  sessions.set(key, page)
  return page
}

const sizes = []
for (const [file, who, path, viewport, width, prepare] of SHOTS) {
  const page = await pageFor(who, viewport)
  await page.goto(APP + path)
  await page.waitForLoadState('networkidle')
  if (prepare) {
    await prepare(page)
    await page.waitForLoadState('networkidle')
  }
  // Spinners and skeletons gone, fonts in.
  await page.waitForFunction(() => !document.querySelector('[aria-busy="true"], .animate-pulse'), null, { timeout: 15000 }).catch(() => {})
  await page.evaluate(() => document.fonts.ready)
  await page.waitForTimeout(400)
  const png = await page.screenshot({ type: 'png' })
  const { data, height } = await toWebp(png, width)
  const bytes = Buffer.from(data, 'base64')
  writeFileSync(new URL(`${file}.webp`, out), bytes)
  sizes.push(`${file}.webp ${width}x${height} ${Math.round(bytes.length / 1024)} KB`)
  // A smaller copy for cards and phones (srcset): enough for a phone's
  // screen at its pixel density, so it never needs the big one.
  const smallWidth = viewport === PHONE ? 480 : 720
  const small = await toWebp(png, smallWidth)
  const smallBytes = Buffer.from(small.data, 'base64')
  writeFileSync(new URL(`${file}-sm.webp`, out), smallBytes)
  sizes.push(`${file}-sm.webp ${smallWidth}x${small.height} ${Math.round(smallBytes.length / 1024)} KB`)
}
await browser.close()
console.log(sizes.join('\n'))

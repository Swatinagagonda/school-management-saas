/// <reference lib="dom" />
import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type Page } from '@playwright/test'

/**
 * The public homepage, its privacy and terms drafts, in a real browser.
 *
 * <p>What unit tests cannot check: the doors reach the right sign-in page;
 * booking a demo reaches the server; it all works from the keyboard; every
 * picture loads within its size budget; nothing shifts while loading;
 * motion stops when reduced motion is asked for; the phone's sticky button
 * appears only once the hero's has gone; nothing overflows at 360 px; and an
 * automatic accessibility check (axe, WCAG A and AA) of each page.
 */

const run = Date.now().toString(36)
const H1 = 'Less paperwork. More teaching.'

const DOORS = [
  { title: 'Principal', door: '/login', heading: 'Principal sign-in' },
  { title: 'Staff', door: '/login', heading: 'Staff sign-in' },
  { title: 'Parent', door: '/portal/login', heading: 'Parent sign-in' },
  { title: 'Student', door: '/portal/login', heading: 'Student sign-in' },
]

/** Waits for the (lazily loaded) page, then scrolls through it so every lazy picture is fetched. */
async function loadEverything(page: Page) {
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
  await page.evaluate(async () => {
    for (let y = 0; y < document.documentElement.scrollHeight; y += 400) {
      window.scrollTo(0, y)
      await new Promise((r) => setTimeout(r, 50))
    }
    window.scrollTo(0, 0)
  })
  await page.waitForLoadState('networkidle')
  // Scroll-in fades take 0.7 s; let the last ones finish.
  await page.waitForTimeout(900)
}

async function axe(page: Page) {
  // The pages load lazily: scan only once the content is there, or the scan
  // checks a near-empty page and passes for nothing.
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
  expect(await page.locator('main h2, main section').count()).toBeGreaterThan(0)
  const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
  return results.violations.map((v) => `${v.impact} ${v.id}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}`)
}

test('the homepage sends each visitor to their own sign-in door', async ({ page }) => {
  await page.setViewportSize({ width: 1366, height: 768 })
  for (const door of DOORS) {
    await page.goto('/')
    await page.getByRole('link', { name: `Sign in as ${door.title}` }).click()
    await expect(page).toHaveURL(new RegExp(`${door.door.replace('/', '\\/')}\\?as=`))
    await expect(page.getByRole('heading', { name: door.heading })).toBeVisible()
    await page.getByRole('link', { name: /Back to all portals/ }).click()
    await expect(page.getByRole('heading', { level: 1, name: H1 })).toBeVisible()
  }
})

test('the wrong door still signs you in, and the refusal never says which', async ({ page }) => {
  await page.setViewportSize({ width: 1366, height: 768 })
  await page.goto('/login?as=principal')
  await page.getByLabel('Email').fill(`nobody+${run}@example.com`)
  await page.getByLabel('Password').fill('Definitely-Wrong-2026')
  await page.getByRole('button', { name: /sign in/i }).click()
  const alert = page.getByRole('alert')
  await expect(alert).toBeVisible()
  await expect(alert).not.toContainText(/parent|staff|portal|account type|wrong page/i)
})

test('works from the keyboard: skip to content, then book a free demo, which reaches the server', async ({ page }) => {
  await page.setViewportSize({ width: 1366, height: 768 })
  await page.goto('/')
  await expect(page.getByRole('heading', { level: 1, name: H1 })).toBeVisible()

  await page.keyboard.press('Tab')
  const skip = page.getByRole('link', { name: 'Skip to content' })
  await expect(skip).toBeFocused()
  await expect(skip).toBeVisible()
  await page.keyboard.press('Enter')
  await expect(page).toHaveURL(/#main$/)

  const book = page.locator('main').getByRole('button', { name: 'Book a free demo' }).first()
  await book.focus()
  // The focus ring is visible: an outline is drawn.
  expect(await book.evaluate((el) => getComputedStyle(el).outlineStyle)).not.toBe('none')
  await page.keyboard.press('Enter')
  const dialog = page.getByRole('dialog')
  await expect(dialog).toBeVisible()
  await page.keyboard.press('Escape')
  await expect(dialog).toBeHidden()

  await book.click()
  await dialog.getByLabel('Your name', { exact: true }).fill('Meena Rao')
  await dialog.getByLabel('School name', { exact: true }).fill(`Green Valley ${run}`)
  await dialog.getByLabel('City', { exact: true }).fill('Bengaluru')
  await dialog.getByLabel('Phone', { exact: true }).fill('+91 98450 12345')
  await dialog.getByLabel('Email', { exact: true }).fill(`meena+${run}@example.com`)
  await dialog.getByRole('button', { name: 'Request a demo' }).click()
  await expect(dialog.getByText(/tick the box/i)).toBeVisible()
  await dialog.getByRole('checkbox').check()
  const [response] = await Promise.all([
    page.waitForResponse((r) => r.url().includes('/api/v1/public/demo-requests') && r.request().method() === 'POST'),
    dialog.getByRole('button', { name: 'Request a demo' }).click(),
  ])
  expect(response.status()).toBe(201)
  const body = await response.text()
  expect(body).not.toContain('Meena')
  expect(body).not.toContain('98450')
  await expect(page.getByRole('heading', { name: 'Thank you' })).toBeVisible()
})

test('the Principal, Teacher and Parent tabs switch with the arrow keys; a key screen opens full size', async ({ page }) => {
  await page.setViewportSize({ width: 1366, height: 768 })
  await page.goto('/')
  await page.getByRole('tab', { name: 'Principal' }).click()
  await page.keyboard.press('ArrowRight')
  await expect(page.getByRole('tab', { name: 'Teacher' })).toBeFocused()
  await expect(page.getByRole('tabpanel')).toContainText('Take the register from the classroom')
  await expect(page.getByRole('tabpanel').getByRole('img', { name: /Taking attendance on a phone/ })).toBeVisible()
  await page.keyboard.press('ArrowRight')
  await expect(page.getByRole('tabpanel')).toContainText('Every family kept in the loop')

  await page.getByRole('button', { name: /A printed fee receipt/ }).click()
  const big = page.getByRole('dialog', { name: 'A printed fee receipt' })
  await expect(big.getByRole('img', { name: /A fee receipt ready to print/ })).toBeVisible()
  await expect(big.getByText('Sample data')).toBeVisible()
  await page.keyboard.press('Escape')

  await page.getByRole('button', { name: 'Try demo school' }).click()
  await expect(page.getByRole('dialog', { name: 'The demo school is being prepared' })).toBeVisible()
})

test('the section links scroll to their sections, and the header gains a shadow', async ({ page }) => {
  await page.setViewportSize({ width: 1366, height: 768 })
  await page.goto('/')
  const header = page.locator('header').first()
  expect(await header.evaluate((el) => getComputedStyle(el).boxShadow)).toBe('none')
  const nav = page.getByRole('navigation', { name: 'Sections' })
  for (const [label, heading] of [
    ['Product', 'The real app, not a mock-up'],
    ['Features', 'Everything a school runs on'],
    ['How it works', 'From demo to your first day'],
    ['Security', 'Built to keep children’s records safe'],
    ['About', 'Made for the way Indian schools work'],
    ['FAQ', 'Questions schools ask'],
  ] as const) {
    await nav.getByRole('link', { name: label }).click()
    await expect(page.getByRole('heading', { level: 2, name: heading })).toBeInViewport()
  }
  await expect.poll(() => header.evaluate((el) => getComputedStyle(el).boxShadow)).not.toBe('none')
})

test('every picture loads, is described, stays under 150 KB, and nothing shifts while loading', async ({ page }) => {
  await page.setViewportSize({ width: 1366, height: 768 })
  const sizes: Record<string, number> = {}
  page.on('response', async (r) => {
    if (r.request().resourceType() === 'image') sizes[new URL(r.url()).pathname] = (await r.body().catch(() => Buffer.alloc(0))).length
  })
  await page.addInitScript(() => {
    ;(window as unknown as { __cls: number }).__cls = 0
    new PerformanceObserver((list) => {
      for (const entry of list.getEntries() as (PerformanceEntry & { value: number; hadRecentInput: boolean })[]) {
        if (!entry.hadRecentInput) (window as unknown as { __cls: number }).__cls += entry.value
      }
    }).observe({ type: 'layout-shift', buffered: true })
  })
  await page.goto('/')
  await loadEverything(page)

  const images = await page.locator('img').evaluateAll((imgs) =>
    (imgs as HTMLImageElement[]).map((i) => ({ src: i.currentSrc, alt: i.alt, loaded: i.complete && i.naturalWidth > 0 })))
  expect(images.length).toBeGreaterThanOrEqual(4)
  for (const img of images) {
    expect(img.loaded, img.src).toBe(true)
    expect(img.alt.length, img.src).toBeGreaterThan(20)
    expect(img.src.endsWith('.webp'), img.src).toBe(true)
  }
  for (const [path, bytes] of Object.entries(sizes)) expect(bytes, path).toBeLessThan(150_000)
  expect(Object.values(sizes).reduce((a, b) => a + b, 0)).toBeLessThan(400_000)
  // The drawings are inline SVG: no download at all.
  await expect(page.getByRole('img', { name: /A drawing of a school building/ })).toBeVisible()

  const cls = await page.evaluate(() => (window as unknown as { __cls: number }).__cls)
  expect(cls).toBeLessThan(0.05)
})

test('with reduced motion, nothing floats, pulses or fades, and the figures show at once', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await page.setViewportSize({ width: 1366, height: 768 })
  await page.goto('/')
  await expect(page.getByRole('heading', { level: 1, name: H1 })).toBeVisible()
  const preview = page.getByRole('group', { name: 'Sample figures from the Sample School' })
  await expect(preview).toContainText('83%')
  await expect(preview).toContainText('₹2,06,450')
  expect(await page.locator('.reveal-armed').count()).toBe(0)
  const moving = await page.evaluate(() => [...document.querySelectorAll('.efs-float, .efs-pulse, .animate-float, .animate-float-slow')]
    .map((el) => getComputedStyle(el))
    .filter((s) => s.animationName !== 'none' && parseFloat(s.animationDuration) > 0.01).length)
  expect(moving).toBe(0)
})

test('privacy and terms open from the footer, marked as drafts, and lead back home', async ({ page }) => {
  await page.setViewportSize({ width: 1366, height: 768 })
  await page.goto('/')
  const footer = page.getByRole('navigation', { name: 'Legal and contact' })
  await footer.getByRole('link', { name: 'Privacy notice (draft)' }).click()
  await expect(page).toHaveURL(/\/privacy$/)
  await expect(page.getByRole('heading', { level: 1, name: 'Privacy notice' })).toBeVisible()
  await expect(page.getByRole('note')).toContainText('Draft, to be reviewed by a lawyer')
  await expect(page).toHaveTitle('Privacy notice (draft) · EasyFlowSchool')
  await page.getByRole('navigation', { name: 'Legal' }).getByRole('link', { name: 'Terms of use' }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'Terms of use' })).toBeVisible()
  await page.getByRole('link', { name: 'Home', exact: true }).first().click()
  await expect(page.getByRole('heading', { level: 1, name: H1 })).toBeVisible()
})

test('at 360 px: nothing overflows, large doors two a row, taps are big enough, and the sticky demo button comes and goes', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 780 })
  await page.goto('/')
  await loadEverything(page)

  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)

  const tops = await Promise.all(DOORS.map(async (d) =>
    Math.round((await page.getByRole('link', { name: `Sign in as ${d.title}` }).boundingBox())!.y)))
  expect(new Set(tops).size).toBe(2)

  // Every button and link in the page's main actions is at least 44 px tall.
  const small = await page.locator('main button, header button, main a[href^="/"]').evaluateAll((els) =>
    els.filter((el) => (el as HTMLElement).offsetParent !== null)
      .map((el) => ({ text: el.textContent?.trim().slice(0, 30), h: el.getBoundingClientRect().height }))
      .filter((b) => b.h < 44))
  expect(small).toEqual([])

  // At the top, the hero's own buttons are on screen: the sticky one stays away.
  const sticky = page.getByTestId('sticky-demo')
  await page.evaluate(() => window.scrollTo(0, 0))
  await expect(sticky).toHaveAttribute('aria-hidden', 'true')
  // Further down it comes up, and opens the demo form.
  await page.getByRole('heading', { name: 'Everything a school runs on' }).scrollIntoViewIfNeeded()
  await expect(sticky).toHaveAttribute('aria-hidden', 'false')
  await sticky.getByRole('button', { name: 'Book a demo' }).click()
  await expect(page.getByRole('dialog')).toBeVisible()
  await page.keyboard.press('Escape')

  for (const path of ['/privacy', '/terms']) {
    await page.goto(path)
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
    expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)
  }
})

test('the homepage, privacy and terms pass an automatic accessibility check', async ({ page }) => {
  await page.setViewportSize({ width: 1366, height: 768 })
  for (const path of ['/', '/privacy', '/terms']) {
    await page.goto(path)
    await loadEverything(page)
    expect(await axe(page), path).toEqual([])
  }
  await page.setViewportSize({ width: 360, height: 780 })
  await page.goto('/')
  await loadEverything(page)
  expect(await axe(page), '/ at 360 px').toEqual([])
})

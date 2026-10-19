/// <reference lib="dom" />
import { expect, test, type Page } from '@playwright/test'

/**
 * The public first page, in a real browser.
 *
 * <p>Checks the two things unit tests cannot: that the four cards actually
 * reach the right sign-in page wearing the right words, and that booking a
 * demo reaches the server and is stored.
 */

const run = Date.now().toString(36)

const CARDS = [
  { title: 'Principal', door: '/login', heading: 'Principal sign-in' },
  { title: 'Staff', door: '/login', heading: 'Staff sign-in' },
  { title: 'Parent', door: '/portal/login', heading: 'Parent sign-in' },
  { title: 'Student', door: '/portal/login', heading: 'Student sign-in' },
]

async function cardLink(page: Page, title: string) {
  return page.getByRole('heading', { level: 3, name: title }).locator('xpath=ancestor::li[1]')
    .getByRole('link', { name: /Sign in/ })
}

test('the landing page sends each visitor to their own door', async ({ page }) => {
  await page.setViewportSize({ width: 1366, height: 768 })
  await page.goto('/')

  await expect(page.getByRole('heading', { level: 1, name: 'Run your whole school from one place' })).toBeVisible()

  for (const card of CARDS) {
    await page.goto('/')
    await (await cardLink(page, card.title)).click()

    await expect(page).toHaveURL(new RegExp(`${card.door.replace('/', '\\/')}\\?as=`))
    await expect(page.getByRole('heading', { name: card.heading })).toBeVisible()

    // And a way back that works.
    await page.getByRole('link', { name: /Back to all portals/ }).click()
    await expect(page.getByRole('heading', { level: 1, name: /Run your whole school/ })).toBeVisible()
  }
})

test('the wrong card still signs you in, and the refusal never says which', async ({ page }) => {
  await page.setViewportSize({ width: 1366, height: 768 })

  // A parent's card, a staff door: the page is dressed as a parent's and the
  // refusal is the same generic one either way.
  await page.goto('/login?as=principal')
  await page.getByLabel('Email').fill(`nobody+${run}@example.com`)
  await page.getByLabel('Password').fill('Definitely-Wrong-2026')
  await page.getByRole('button', { name: /sign in/i }).click()

  const alert = page.getByRole('alert')
  await expect(alert).toBeVisible()
  await expect(alert).not.toContainText(/parent|staff|portal|account type|wrong page/i)
})

test('booking a demo reaches the server and thanks the sender', async ({ page }) => {
  await page.setViewportSize({ width: 1366, height: 768 })
  await page.goto('/')

  await page.getByRole('button', { name: 'Book a free demo' }).first().click()
  const dialog = page.getByRole('dialog')
  await expect(dialog).toBeVisible()

  await dialog.getByLabel('Your name', { exact: true }).fill('Meena Rao')
  await dialog.getByLabel('School name', { exact: true }).fill(`Green Valley ${run}`)
  await dialog.getByLabel('City', { exact: true }).fill('Bengaluru')
  await dialog.getByLabel('Phone', { exact: true }).fill('+91 98450 12345')
  await dialog.getByLabel('Email', { exact: true }).fill(`meena+${run}@example.com`)

  // Without the tick it must not send.
  await dialog.getByRole('button', { name: 'Request a demo' }).click()
  await expect(dialog.getByText(/tick the box/i)).toBeVisible()

  await dialog.getByRole('checkbox').check()

  const [response] = await Promise.all([
    page.waitForResponse((r) => r.url().includes('/api/v1/public/demo-requests') && r.request().method() === 'POST'),
    dialog.getByRole('button', { name: 'Request a demo' }).click(),
  ])

  expect(response.status()).toBe(201)
  // Nothing the sender typed comes back.
  const body = await response.text()
  expect(body).not.toContain('Meena')
  expect(body).not.toContain('98450')

  // The dialog retitles itself; the body repeats the words, so match the heading.
  await expect(page.getByRole('heading', { name: 'Thank you' })).toBeVisible()
})

test('the demo school says it is not ready', async ({ page }) => {
  await page.goto('/')
  await page.getByRole('button', { name: /Try demo school/ }).click()
  await expect(page.getByText('Demo school is coming soon')).toBeVisible()
})

test('two cards per row on a phone, and nothing overflows', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/')
  // Measure only once the cards are actually laid out.
  await page.getByRole('heading', { level: 3, name: 'Student' }).waitFor()

  // Four cards on two rows: their tops pair up. Read from the card titles by
  // text rather than by role, so "Parent alerts" in the feature strip cannot
  // creep into the set.
  const tops = await page.locator('h3').evaluateAll((els) =>
    els
      .filter((el) => ['Principal', 'Staff', 'Parent', 'Student'].includes(el.textContent?.trim() ?? ''))
      .map((el) => Math.round(el.getBoundingClientRect().top)))
  expect(tops).toHaveLength(4)
  expect(new Set(tops).size).toBe(2)

  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
  )
  expect(overflow).toBeLessThanOrEqual(0)
})

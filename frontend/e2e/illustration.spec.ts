import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * The artwork stays on the doors in.
 *
 * <p>The landing page and the public sign-in pages wear the drawn paper and
 * books; every screen behind a sign-in keeps a plain background, so staff and
 * families look at their work. Each piece of artwork carries
 * {@code data-illustration}, which is what this counts.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `art+${run}@e2e.test`, password: 'Artwork-Admin-2026' }
const parent = { email: `art.p+${run}@e2e.test`, first: 'First-Pass-2026' }

async function call<T>(api: APIRequestContext, method: 'get' | 'post' | 'put', path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api[method](API + path, {
    data,
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  expect(response.ok(), `${method.toUpperCase()} ${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

const art = (page: Page) => page.locator('[data-illustration]:visible')

async function signIn(page: Page, door: string, email: string, password: string) {
  await page.goto(door)
  await page.evaluate(() => localStorage.clear())
  await page.goto(door)
  // The family page opens on "Phone number"; these accounts have an email.
  if (door.startsWith('/portal')) await page.getByRole('tab', { name: 'Email and password' }).click()
  // Exact names: the panel around them is "Email and password".
  await page.getByLabel('Email', { exact: true }).fill(email)
  await page.getByLabel('Password', { exact: true }).fill(password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)
}

const PUBLIC = [
  { url: '/', heading: /Less paperwork/ },
  { url: '/login?as=staff', heading: 'Staff sign-in' },
  { url: '/portal/login?as=parent', heading: 'Parent sign-in' },
  { url: '/register', heading: 'Register your school' },
  { url: '/forgot-password', heading: /password/i },
  { url: '/reset-password?token=example', heading: /password/i },
]

test('the landing page and the public sign-in pages show the artwork', async ({ page }) => {
  await page.setViewportSize({ width: 1366, height: 768 })
  for (const { url, heading } of PUBLIC) {
    await page.goto(url)
    await expect(page.getByRole('heading', { level: 1, name: heading })).toBeVisible()
    expect(await art(page).count(), url).toBeGreaterThan(0)
  }

  // On a phone the sign-in form stands alone: the panel holding the artwork is not shown.
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/login?as=staff')
  await expect(page.getByRole('heading', { name: 'Staff sign-in' })).toBeVisible()
  await expect(art(page)).toHaveCount(0)

  // The privacy notice and terms are reading pages: plain, like the app.
  await page.setViewportSize({ width: 1366, height: 768 })
  for (const [url, heading] of [['/privacy', 'Privacy notice'], ['/terms', 'Terms of use']]) {
    await page.goto(url)
    await expect(page.getByRole('heading', { level: 1, name: heading })).toBeVisible()
    await expect(art(page), url).toHaveCount(0)
  }
})

test('every screen behind a sign-in keeps a plain background', async ({ page, request }) => {
  await page.setViewportSize({ width: 1366, height: 768 })
  const today = new Date().toISOString().slice(0, 10)

  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Artwork School ${run}`, subdomain: `art-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)
  const grade = await call<{ id: string }>(request, 'post', '/academics/classes', t, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, 'post', `/academics/classes/${grade.id}/sections`, t, { name: 'A', capacity: 40 })
  const kid = await call<{ id: string; guardians: { id: string }[] }>(request, 'post', '/students', t, {
    firstName: 'Asha', lastName: 'Rao', dateOfBirth: '2015-06-01', gender: 'FEMALE', admissionDate: today, sectionId: section.id,
    guardians: [{ firstName: 'Lata', lastName: 'Rao', phone: '+919845000201', relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })
  const lata = kid.guardians[0].id
  await call(request, 'post', `/portal-accounts/guardians/${lata}`, t, { email: parent.email, initialPassword: parent.first, linkExistingAccount: false })
  await call(request, 'put', `/portal-accounts/links/${kid.id}/${lata}`, t, { portalAccess: true })

  // The office: the dashboard (the same address as the landing page, once signed in) and a few everyday screens.
  await signIn(page, '/login', admin.email, admin.password)
  for (const path of ['/', '/students', '/staff', '/change-password']) {
    await page.goto(path)
    await expect(page.getByRole('heading', { level: 1 }).first()).toBeVisible()
    await expect(art(page), path).toHaveCount(0)
  }

  // A parent on a temporary password is sent to choose their own: still plain.
  await signIn(page, '/portal/login', parent.email, parent.first)
  await expect(page).toHaveURL(/\/change-password/)
  await expect(page.getByRole('heading', { name: 'Choose your own password' })).toBeVisible()
  await expect(art(page)).toHaveCount(0)

  // Once they have, the portal home is plain too.
  await page.getByLabel(/^Current password/).fill(parent.first)
  await page.getByLabel(/^New password/).fill('Mother-Own-2026')
  await page.getByLabel(/^Confirm new password/).fill('Mother-Own-2026')
  await page.getByRole('button', { name: 'Save password' }).click()
  await expect(page).toHaveURL(/\/portal/)
  await expect(page.getByRole('heading', { level: 1 }).first()).toBeVisible()
  await expect(art(page)).toHaveCount(0)
})

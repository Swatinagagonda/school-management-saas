import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * STEP 2B-d: a student's admission form, printed from their page.
 *
 * Meera is admitted into Grade 5 A with roll number 7, her mother and father
 * on file, and a photo; the school has a logo. The office opens her page,
 * presses Print admission form, and the printout in the new tab carries the
 * school's header and logo, her photo, her details, her class and both
 * parents -- and on paper, nothing of the app around it.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `form+${run}@e2e.test`, password: 'Admission-Form-2026' }
const schoolName = `Form School ${run}`

async function call<T>(api: APIRequestContext, method: 'get' | 'post', path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api[method](API + path, {
    data,
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  expect(response.ok(), `${method.toUpperCase()} ${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

async function picture(page: Page, width: number, height: number, colour: string): Promise<Buffer> {
  await page.setContent(`<div id="p" style="width:${width}px;height:${height}px;background:${colour}"></div>`)
  return page.locator('#p').screenshot()
}

async function upload(api: APIRequestContext, path: string, token: string, png: Buffer) {
  const response = await api.post(API + path, {
    headers: { Authorization: `Bearer ${token}` },
    multipart: { file: { name: 'picture.png', mimeType: 'image/png', buffer: png } },
  })
  expect(response.ok(), `${path}: ${await response.text()}`).toBe(true)
}

const pad = (n: number) => String(n).padStart(2, '0')

test('print a student\'s admission form from their page, with the school\'s header and logo', async ({ page, context, request }) => {
  const now = new Date()
  const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`

  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName, subdomain: `form-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)
  const grade = await call<{ id: string }>(request, 'post', '/academics/classes', t, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, 'post', `/academics/classes/${grade.id}/sections`, t, { name: 'A', capacity: 40 })
  const meera = await call<{ id: string; admissionNumber: string }>(request, 'post', '/students', t, {
    firstName: 'Meera', lastName: 'Iyer', dateOfBirth: '2015-06-15', gender: 'FEMALE', admissionDate: today,
    previousSchool: 'Little Flower Nursery', sectionId: section.id, rollNumber: '7',
    guardians: [
      { firstName: 'Lata', lastName: 'Iyer', phone: '+91 98450 11111', occupation: 'Teacher', relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true },
      { firstName: 'Ravi', lastName: 'Iyer', phone: '+91 98450 22222', relationship: 'FATHER', primary: false, emergencyContact: false, canPickup: true },
    ],
  })
  await upload(request, '/settings/school/logo', t, await picture(page, 480, 160, '#0f766e'))
  await upload(request, `/students/${meera.id}/photo`, t, await picture(page, 300, 380, '#93c5fd'))

  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await page.setViewportSize({ width: 1366, height: 900 })
  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  // ------------------------------------------- from the student's page, a new tab
  await page.goto(`/students/${meera.id}`)
  const [printout] = await Promise.all([
    context.waitForEvent('page'),
    page.getByRole('link', { name: 'Print admission form' }).click(),
  ])
  printout.on('pageerror', (e) => errors.push(e.message))
  await expect(printout).toHaveURL(new RegExp(`/print/admission-form/${meera.id}$`))

  const form = printout.getByRole('region', { name: 'Admission form for Meera Iyer' })
  await expect(form).toBeVisible()
  await expect(form).toContainText(schoolName)
  await expect(form).toContainText(meera.admissionNumber)
  await expect(form).toContainText('15/06/2015')
  await expect(form).toContainText('Grade 5, Section A')
  await expect(form).toContainText('Little Flower Nursery')
  await expect(form.getByRole('row', { name: /Mother Lata Iyer/ })).toContainText('Primary contact')
  await expect(form.getByRole('row', { name: /Father Ravi Iyer/ })).toBeVisible()
  await expect(form).toContainText('Signature of parent or guardian')

  // The logo and the photo both arrived as real pictures, not broken boxes.
  const loaded = form.locator('img')
  await expect(loaded).toHaveCount(2)
  for (const img of await loaded.all()) {
    await expect.poll(() => img.evaluate((el) => (el as HTMLImageElement).naturalWidth)).toBeGreaterThan(0)
  }
  await expect(form.getByText('Paste a passport photo')).toHaveCount(0)

  // Outside the app: no menu, no top bar, no artwork.
  await expect(printout.getByRole('navigation')).toHaveCount(0)
  await expect(printout.getByRole('complementary')).toHaveCount(0)
  await expect(printout.locator('[data-illustration]')).toHaveCount(0)

  // On paper, the toolbar with Print and Back disappears.
  await expect(printout.getByRole('button', { name: 'Print' })).toBeVisible()
  await printout.emulateMedia({ media: 'print' })
  await expect(printout.getByRole('button', { name: 'Print' })).toBeHidden()
  await expect(form).toBeVisible()

  expect(errors).toEqual([])
})

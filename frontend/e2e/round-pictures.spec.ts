/// <reference lib="dom" />
import { expect, test, type APIRequestContext, type Locator, type Page } from '@playwright/test'

/**
 * Round pictures, measured in a real browser with a square, a wide and a
 * tall upload: people's photos are full circles filled from the centre
 * (lists, profiles, the top bar, the parent portal), initials stay in a
 * circle, and the school's logo sits in a white circle, never stretched:
 * a wide one fitted inside, a square one filling it like a profile photo.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `circles+${run}@e2e.test`, password: 'Circles-Pass-2026' }
const teacher = { email: `circles.t+${run}@e2e.test`, first: 'First-Pass-2026', own: 'Teacher-Own-2026' }
const mother = { email: `circles.m+${run}@e2e.test`, first: 'First-Pass-2026', own: 'Mother-Own-2026' }

async function call<T>(api: APIRequestContext, method: 'get' | 'post' | 'put', path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api[method](API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `${method.toUpperCase()} ${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

/** A picture of this shape, drawn in the browser. */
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

/** The picture's frame as drawn: its size, how round, whether it crops, and how the picture fits it. */
async function frame(img: Locator) {
  await expect(img).toBeVisible()
  await expect.poll(() => img.evaluate((el) => (el as HTMLImageElement).complete && (el as HTMLImageElement).naturalWidth > 0)).toBe(true)
  return img.evaluate((el) => {
    const box = el.parentElement!
    const rect = box.getBoundingClientRect()
    const style = getComputedStyle(box)
    return {
      width: rect.width,
      height: rect.height,
      radius: parseFloat(style.borderTopLeftRadius),
      overflow: style.overflow,
      background: style.backgroundColor,
      fit: getComputedStyle(el).objectFit,
      natural: (el as HTMLImageElement).naturalWidth / (el as HTMLImageElement).naturalHeight,
    }
  })
}

async function expectFullCircle(img: Locator, fit: 'cover' | 'contain') {
  const f = await frame(img)
  expect(Math.abs(f.width - f.height)).toBeLessThan(0.5)
  expect(f.radius).toBeGreaterThanOrEqual(f.width / 2)
  expect(f.overflow).toBe('hidden')
  expect(f.fit).toBe(fit)
  return f
}

async function signIn(page: Page, email: string, password: string) {
  await page.evaluate(() => localStorage.clear()).catch(() => undefined)
  await page.goto('/login')
  await page.getByLabel('Email').fill(email)
  await page.getByLabel('Password').fill(password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)
}

test('pictures are full circles, whatever the shape uploaded; the logo fits inside its circle', async ({ page, request }) => {
  const now = new Date()
  const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Circles School ${run}`, subdomain: `circles-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)
  const grade = await call<{ id: string }>(request, 'post', '/academics/classes', t, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, 'post', `/academics/classes/${grade.id}/sections`, t, { name: 'A', capacity: 40 })
  const kid = (first: string, phone: string) => call<{ id: string; guardians: { id: string }[] }>(request, 'post', '/students', t, {
    firstName: first, lastName: 'Rao', dateOfBirth: '2015-06-01', gender: 'FEMALE', admissionDate: today, sectionId: section.id,
    guardians: [{ firstName: 'Lata', lastName: first, phone, relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })
  const kids = { square: await kid('Square', '+919845000811'), wide: await kid('Wide', '+919845000812'), tall: await kid('Tall', '+919845000813') }
  await kid('Nophoto', '+919845000814')

  await page.setViewportSize({ width: 1366, height: 900 })
  await upload(request, `/students/${kids.square.id}/photo`, t, await picture(page, 300, 300, '#93c5fd'))
  await upload(request, `/students/${kids.wide.id}/photo`, t, await picture(page, 480, 200, '#86efac'))
  await upload(request, `/students/${kids.tall.id}/photo`, t, await picture(page, 200, 480, '#f9a8d4'))
  // A wide logo: three times as wide as it is tall.
  await upload(request, '/settings/school/logo', t, await picture(page, 480, 160, '#0f766e'))
  const priya = await call<{ id: string }>(request, 'post', '/staff', t, {
    firstName: 'Priya', lastName: 'Nair', gender: 'FEMALE', phone: '+919845012399', designation: 'Class teacher',
    staffType: 'TEACHING', joiningDate: '2024-06-01', basicSalary: '30000.00',
    login: { email: teacher.email, initialPassword: teacher.first, roleCode: 'TEACHER' },
  })
  await upload(request, `/staff/${priya.id}/photo`, t, await picture(page, 200, 480, '#c4b5fd'))
  const first = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, { email: teacher.email, password: teacher.first })
  await call(request, 'post', '/auth/change-password', first.accessToken, { currentPassword: teacher.first, newPassword: teacher.own })
  const lata = kids.tall.guardians[0]!.id
  await call(request, 'post', `/portal-accounts/guardians/${lata}`, t, { email: mother.email, initialPassword: mother.first, linkExistingAccount: false })
  await call(request, 'put', `/portal-accounts/links/${kids.tall.id}/${lata}`, t, { portalAccess: true })
  const mum = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, { email: mother.email, password: mother.first })
  await call(request, 'post', '/auth/change-password', mum.accessToken, { currentPassword: mother.first, newPassword: mother.own })

  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))

  // The office: the list, each profile, the staff list and profile.
  await signIn(page, admin.email, admin.password)
  await page.goto('/students')
  for (const name of ['Square Rao', 'Wide Rao', 'Tall Rao']) {
    await expectFullCircle(page.getByRole('row', { name: new RegExp(name) }).getByTestId('person-photo'), 'cover')
  }
  // No photo: the initials, in a circle of the same size.
  const initials = page.getByRole('row', { name: /Nophoto Rao/ }).getByText('NR')
  const box = await initials.evaluate((el) => {
    const r = el.getBoundingClientRect()
    return { w: r.width, h: r.height, radius: parseFloat(getComputedStyle(el).borderTopLeftRadius) }
  })
  expect(Math.abs(box.w - box.h)).toBeLessThan(0.5)
  expect(box.radius).toBeGreaterThanOrEqual(box.w / 2)

  for (const shape of ['square', 'wide', 'tall'] as const) {
    await page.goto(`/students/${kids[shape].id}`)
    const f = await expectFullCircle(page.getByTestId('person-photo'), 'cover')
    expect(f.width).toBeGreaterThanOrEqual(90)
  }
  await page.goto('/staff')
  await expectFullCircle(page.getByRole('row', { name: /Priya Nair/ }).getByTestId('person-photo'), 'cover')
  await page.goto(`/staff/${priya.id}`)
  await expectFullCircle(page.getByTestId('person-photo'), 'cover')

  // The logo: a white circle, the wide logo fitted inside (contain), never stretched.
  await page.goto('/')
  const logo = await expectFullCircle(page.getByTestId('school-logo').first(), 'contain')
  expect(logo.natural).toBeCloseTo(3, 0)
  expect(logo.background).toBe('rgb(255, 255, 255)')
  await page.getByRole('button', { name: 'Collapse navigation' }).click()
  // The collapsed rail's logo; the dashboard banner shows the logo as well.
  await expectFullCircle(page.getByRole('complementary').getByRole('img', { name: `Circles School ${run}` }), 'contain')
  await page.getByRole('button', { name: 'Expand navigation' }).click()

  // A square logo, such as a photo, fills the circle edge to edge instead, with no white margin.
  await upload(request, '/settings/school/logo', t, await picture(page, 300, 300, '#0f766e'))
  await signIn(page, admin.email, admin.password)
  const square = page.getByTestId('school-logo').first()
  await expect(square).toHaveAttribute('data-fit', 'fill')
  const filled = await expectFullCircle(square, 'cover')
  expect(filled.natural).toBeCloseTo(1, 1)
  expect(await square.evaluate((el) => getComputedStyle(el.parentElement!).paddingTop)).toBe('0px')

  // A teacher: her own (tall) photo in the top bar, round.
  await signIn(page, teacher.email, teacher.own)
  await expectFullCircle(page.getByTestId('my-photo').first(), 'cover')

  // The parent portal: her child's photo through the portal's own route, and the logo.
  await signIn(page, mother.email, mother.own)
  await expect(page).toHaveURL(/\/portal/)
  const portalPhoto = page.waitForResponse((r) => r.url().includes(`/portal/children/${kids.tall.id}/photo`) && r.status() === 200)
  await page.goto('/portal')
  await portalPhoto
  await expectFullCircle(page.getByTestId('person-photo').first(), 'cover')
  // The square logo by now, so it fills its circle here too.
  await expectFullCircle(page.getByTestId('school-logo').first(), 'cover')
  await page.goto(`/portal/children/${kids.tall.id}/attendance`)
  await expectFullCircle(page.getByTestId('person-photo').first(), 'cover')
  // A parent has no photo of her own: her initials in the top bar.
  await expect(page.getByTestId('my-photo')).toHaveCount(0)

  expect(errors).toEqual([])
})

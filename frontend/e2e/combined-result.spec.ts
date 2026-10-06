import { expect, test, type APIRequestContext } from '@playwright/test'

/**
 * STEP 2F-b: the combined result card, from the results screen.
 *
 * Grade 5 A: Ravi, Asha, Kiran. The Half-Yearly (counts 40%) sets Maths and
 * Science out of 100; the Final (counts 60%) sets Maths out of 100, Science
 * out of 50 and English out of 100. A draft Unit Test is not offered.
 *
 *          HY Maths  HY Sci  F Maths  F Sci/50  F Eng
 * Ravi        72       30      81       48        70
 * Asha        30       90      35       45        80
 * Kiran     Absent     50      90       30        60
 *
 * Ravi: Maths 77.40, Science 69.60 (failed in the Half-Yearly, passed
 * combined), English 70.00 over the Final alone: 72.33%, Pass, 1st. Asha:
 * Maths 33.00 below 40: Fail, 2nd. Kiran: Incomplete, no position. Only Ravi
 * and Asha are in the register, on one day.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `combined+${run}@e2e.test`, password: 'Combined-Pass-2026' }

async function call<T>(api: APIRequestContext, method: 'get' | 'post' | 'put', path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api[method](API + path, {
    data,
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  expect(response.ok(), `${method.toUpperCase()} ${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

const pad = (n: number) => String(n).padStart(2, '0')
const iso = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`

test('combine the Half-Yearly and the Final by weightage, and print the result cards', async ({ page, request }) => {
  const now = new Date()
  const ago = (n: number) => new Date(now.getFullYear(), now.getMonth(), now.getDate() - n)
  const daysAgo = (n: number) => iso(ago(n))

  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Combined School ${run}`, subdomain: `combined-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: token } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)

  const grade = await call<{ id: string }>(request, 'post', '/academics/classes', token, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, 'post', `/academics/classes/${grade.id}/sections`, token, { name: 'A', capacity: 40 })
  const subject = async (name: string, code: string) => {
    const s = await call<{ id: string }>(request, 'post', '/academics/subjects', token, { name, code, subjectType: 'CORE' })
    await call(request, 'post', `/academics/classes/${grade.id}/subjects`, token, { subjectId: s.id, maxMarks: 100, passingMarks: 40, elective: false })
    return s
  }
  const maths = await subject('Mathematics', 'MATH')
  const science = await subject('Science', 'SCI')
  const english = await subject('English', 'ENG')

  const admit = (firstName: string, roll: string, phone: string) => call<{ id: string }>(request, 'post', '/students', token, {
    firstName, lastName: 'Rao', dateOfBirth: '2015-06-01', gender: 'FEMALE', admissionDate: daysAgo(40),
    sectionId: section.id, rollNumber: roll,
    guardians: [{ firstName: 'Lata', lastName: 'Rao', phone, relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })
  const ravi = await admit('Ravi', '1', '+919845000501')
  const asha = await admit('Asha', '2', '+919845000502')
  const kiran = await admit('Kiran', '3', '+919845000503')

  const exam = (name: string, weightage: string, from: number, to: number) => call<{ id: string }>(request, 'post', '/exams', token, {
    name, examType: 'MIDTERM', weightage, startDate: daysAgo(from), endDate: daysAgo(to),
  })
  const paper = (examId: string, subjectId: string, date: string, max: string, pass: string) =>
    call<{ id: string }>(request, 'post', `/exams/${examId}/schedules`, token, {
      classId: grade.id, subjectId, examDate: date, maxMarks: max, passingMarks: pass,
    })
  const marks = (scheduleId: string, entries: [{ id: string }, string | null][]) =>
    call(request, 'post', `/results/marks?sectionId=${section.id}`, token, {
      scheduleId,
      marks: entries.map(([s, m]) => (m == null ? { studentId: s.id, absent: true } : { studentId: s.id, marksObtained: m, absent: false })),
    })

  const hy = await exam('Half-Yearly', '40.00', 20, 15)
  await marks((await paper(hy.id, maths.id, daysAgo(20), '100.00', '40.00')).id, [[ravi, '72'], [asha, '30'], [kiran, null]])
  await marks((await paper(hy.id, science.id, daysAgo(19), '100.00', '40.00')).id, [[ravi, '30'], [asha, '90'], [kiran, '50']])

  const final = await exam('Final', '60.00', 5, 1)
  await marks((await paper(final.id, maths.id, daysAgo(5), '100.00', '40.00')).id, [[ravi, '81'], [asha, '35'], [kiran, '90']])
  await marks((await paper(final.id, science.id, daysAgo(4), '50.00', '20.00')).id, [[ravi, '48'], [asha, '45'], [kiran, '30']])
  await marks((await paper(final.id, english.id, daysAgo(3), '100.00', '40.00')).id, [[ravi, '70'], [asha, '80'], [kiran, '60']])

  const draft = await exam('Unit Test 3', '20.00', 2, 2)
  await paper(draft.id, maths.id, daysAgo(2), '20.00', '8.00')

  await call(request, 'post', '/attendance/mark', token, {
    // A working day inside the Final: two days ago, or three if that was a Sunday.
    sectionId: section.id, date: ago(2).getDay() === 0 ? daysAgo(3) : daysAgo(2), override: true,
    records: [ravi, asha].map((s) => ({ studentId: s.id, status: 'PRESENT' })),
  })
  await call(request, 'post', `/exams/${hy.id}/publish`, token)
  await call(request, 'post', `/exams/${final.id}/publish`, token)
  await call(request, 'put', '/exam-prints/settings', token, { showPositionOnMarksheet: true })

  // ------------------------------------------------------------ the screens
  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  await page.goto(`/exams/results?examId=${final.id}&sectionId=${section.id}`)
  await page.getByRole('button', { name: 'Combined result' }).click()
  const dialog = page.getByRole('dialog', { name: 'Combined result · Grade 5 A' })

  // The two published exams, ticked; the draft is not offered.
  await expect(dialog.getByRole('checkbox', { name: /Half-Yearly/ })).toBeChecked()
  await expect(dialog.getByRole('checkbox', { name: /Final/ })).toBeChecked()
  await expect(dialog.getByRole('checkbox', { name: /Unit Test 3/ })).toHaveCount(0)
  await expect(dialog.getByRole('status')).toHaveText('The weightages add up to 100.')

  const [cards] = await Promise.all([
    page.context().waitForEvent('page'),
    dialog.getByRole('link', { name: 'Print result cards' }).click(),
  ])
  await expect(cards.getByRole('region', { name: /^Result card for/ })).toHaveCount(3)

  // Ravi: each exam's mark, then combined.
  const raviCard = cards.getByRole('region', { name: 'Result card for Ravi Rao' })
  const cells = (row: string) => raviCard.getByRole('row', { name: new RegExp(row) }).getByRole('cell')
  await expect(cells('Mathematics')).toHaveText(['Mathematics', '72.00 / 100.00', '81.00 / 100.00', '77.40', '100.00', '40.00', /.*/, /.*/, 'Pass'])
  await expect(cells('Science')).toHaveText(['Science', '30.00 / 100.00', '48.00 / 50.00', '69.60', '100.00', '40.00', /.*/, /.*/, 'Pass'])
  await expect(cells('English')).toHaveText(['English', 'Not set', '70.00 / 100.00', '70.00', '100.00', '40.00', /.*/, /.*/, 'Pass'])
  await expect(raviCard).toContainText('English was not set in Half-Yearly; it is combined over the exams that had it.')
  await expect(raviCard).not.toContainText('weighted average')
  await expect(raviCard).toContainText('72.33%')
  await expect(raviCard).toContainText('Position in section1 of 3')
  await expect(raviCard).toContainText('1 present of 1 recorded days')
  await expect(raviCard.getByRole('img', { name: /^Combined marks out of 100: Mathematics 77.40/ })).toBeVisible()

  // Asha fails Maths combined, so the result; Kiran missed a paper.
  const ashaCard = cards.getByRole('region', { name: 'Result card for Asha Rao' })
  await expect(ashaCard.getByRole('row', { name: /Mathematics/ })).toContainText('33.00')
  await expect(ashaCard).toContainText('Final resultFail')
  await expect(ashaCard).toContainText('Position in section2 of 3')
  const kiranCard = cards.getByRole('region', { name: 'Result card for Kiran Rao' })
  await expect(kiranCard.getByRole('row', { name: /Mathematics/ }).getByRole('cell').nth(1)).toHaveText('Absent')
  await expect(kiranCard).toContainText('Final resultIncomplete')
  await expect(kiranCard).not.toContainText('Position in section')
  await expect(kiranCard).toContainText('Attendance not recorded')
  await cards.close()

  // The Half-Yearly alone, for Ravi: weightages of 40 make a weighted average, and it says so.
  await dialog.getByRole('checkbox', { name: /Final/ }).uncheck()
  await expect(dialog.getByRole('status')).toContainText('add up to 40, not 100')
  await dialog.getByLabel('For').selectOption({ label: 'Ravi Rao' })
  const [one] = await Promise.all([
    page.context().waitForEvent('page'),
    dialog.getByRole('link', { name: 'Print result card' }).click(),
  ])
  const alone = one.getByRole('region', { name: 'Result card for Ravi Rao' })
  await expect(one.getByRole('region', { name: /^Result card for/ })).toHaveCount(1)
  await expect(alone).toContainText("The chosen exams' weightages add up to 40, not 100, so each subject is a weighted average of them.")
  await expect(alone.getByRole('row', { name: /Mathematics/ }).getByRole('cell').nth(2)).toHaveText('72.00')
  await one.close()

  expect(errors).toEqual([])
})

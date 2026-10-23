// Builds "Greenfield Public School (Sample)" on a running dev backend, with
// enough made-up data that no screen the homepage shows reads zero: eight
// sections of students, three months of fees and payments, expenses, staff
// with sign-ins, salary, staff and student attendance, two published exams,
// a timetable, notices, enquiries and a parent and a student login.
//
// Every person here is invented, and the school is named "Sample" so no
// screenshot can be taken for a real one. Random choices use a fixed seed,
// so each run gives the same figures.
//
//   node scripts/sample-school/seed.mjs            (backend on :8080)
//
// Writes the sign-ins to scripts/sample-school/.sample-school.json (ignored
// by git), which capture.mjs reads.

import { writeFileSync } from 'node:fs'

const API = process.env.API ?? 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const pad = (n) => String(n).padStart(2, '0')
const iso = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
const today = new Date()
const todayIso = iso(today)

// ------------------------------------------------------------ helpers

let seed = 20261023
function random() {
  seed = (seed * 1103515245 + 12345) % 2147483648
  return seed / 2147483648
}
const pick = (list) => list[Math.floor(random() * list.length)]
const between = (low, high) => Math.round(low + random() * (high - low))

async function call(method, path, token, body) {
  const res = await fetch(API + path, {
    method,
    headers: { ...(token ? { Authorization: `Bearer ${token}` } : {}), ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}) },
    body: body !== undefined ? JSON.stringify(body) : undefined,
  })
  const text = await res.text()
  if (!res.ok) throw new Error(`${method} ${path} -> ${res.status} ${text.slice(0, 300)}`)
  return text ? JSON.parse(text) : null
}
const login = async (email, password) => (await call('POST', '/auth/login', undefined, { email, password })).accessToken

/** Every working day (Monday to Saturday) from `from` to `to`, inclusive. */
function workingDays(from, to) {
  const days = []
  for (let d = new Date(from); d <= to; d.setDate(d.getDate() + 1)) {
    if (d.getDay() !== 0) days.push(new Date(d))
  }
  return days
}

// --------------------------------------------------------- the people

const GIRLS = ['Aanya', 'Diya', 'Ishita', 'Kavya', 'Meera', 'Nisha', 'Pooja', 'Riya', 'Saanvi', 'Tanvi', 'Anika', 'Lakshmi', 'Sneha', 'Priya', 'Divya', 'Aditi']
const BOYS = ['Aarav', 'Arjun', 'Dev', 'Ishaan', 'Kabir', 'Manav', 'Nikhil', 'Rohan', 'Sahil', 'Vihaan', 'Aditya', 'Karthik', 'Rahul', 'Siddharth', 'Varun', 'Yash']
const SURNAMES = ['Sharma', 'Iyer', 'Reddy', 'Nair', 'Patel', 'Gupta', 'Rao', 'Menon', 'Joshi', 'Kulkarni', 'Das', 'Singh', 'Pillai', 'Verma', 'Bhat', 'Kapoor']
const MOTHERS = ['Anita', 'Sunita', 'Kavitha', 'Lata', 'Rekha', 'Shalini', 'Geeta', 'Usha', 'Padma', 'Radha']
const FATHERS = ['Suresh', 'Ramesh', 'Vijay', 'Anand', 'Prakash', 'Mahesh', 'Rajesh', 'Srinivas', 'Ashok', 'Mohan']

let phoneCounter = 0
const phone = () => `+91 98450 ${String(10000 + phoneCounter++).padStart(5, '0')}`

// ------------------------------------------------------------- start

const admin = { email: `office+${run}@greenfield-sample.example`, password: 'Sample-Admin-2026' }
await call('POST', '/auth/register-school', undefined, {
  schoolName: 'Greenfield Public School (Sample)', subdomain: `greenfield-sample-${run}`,
  adminFirstName: 'Office', adminLastName: 'Admin', adminEmail: admin.email, password: admin.password,
})
const t = await login(admin.email, admin.password)
console.log('school registered')

// The school's own details, as they print on receipts. Made up.
const profile = await call('GET', '/settings/school', t)
const KEYS = ['name', 'email', 'phone', 'address', 'city', 'country', 'timezone', 'currency', 'locale', 'settings']
await call('PUT', '/settings/school', t, {
  ...Object.fromEntries(KEYS.filter((k) => k in profile).map((k) => [k, profile[k]])),
  email: 'office@greenfield-sample.example', phone: '+91 80 4000 0000',
  address: '12, Sample Road, Jayanagar', city: 'Bengaluru', country: 'India',
})

// Attendance on Monday to Saturday; an absence does not text anyone.
await call('PUT', '/attendance/settings', t, {
  workingDays: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY'],
  minimumPercentage: '75.00', notifyGuardianOnAbsence: false, allowHolidayOverride: true,
})

// -------------------------------------------------- classes, subjects

const SUBJECTS = [['English', 'ENG'], ['Hindi', 'HIN'], ['Mathematics', 'MATH'], ['Science', 'SCI'], ['Social Studies', 'SST']]
const subjects = []
for (const [name, code] of SUBJECTS) {
  subjects.push(await call('POST', '/academics/subjects', t, { name, code, subjectType: 'CORE' }))
}

const classes = []
for (const level of [5, 6, 7, 8]) {
  const grade = await call('POST', '/academics/classes', t, { name: `Grade ${level}`, numericLevel: level })
  for (const s of subjects) {
    await call('POST', `/academics/classes/${grade.id}/subjects`, t, { subjectId: s.id, maxMarks: 100, passingMarks: 33, elective: false })
  }
  const sections = []
  for (const name of ['A', 'B']) {
    sections.push(await call('POST', `/academics/classes/${grade.id}/sections`, t, { name, capacity: 40 }))
  }
  classes.push({ level, grade, sections })
}
console.log('classes and subjects')

// ------------------------------------------------------------ staff

const STAFF = [
  ['Usha', 'Krishnan', 'FEMALE', 'Principal', 'ADMIN', 85000, 'PRINCIPAL'],
  ['Ramesh', 'Iyer', 'MALE', 'Accountant', 'NON_TEACHING', 38000, 'ACCOUNTANT'],
  ['Farida', 'Shaikh', 'FEMALE', 'Office clerk', 'NON_TEACHING', 26000, 'OFFICE_CLERK'],
  ['Kavitha', 'Rao', 'FEMALE', 'English teacher', 'TEACHING', 42000, 'TEACHER'],
  ['Amit', 'Verma', 'MALE', 'Hindi teacher', 'TEACHING', 40000, 'TEACHER'],
  ['Deepa', 'Menon', 'FEMALE', 'Mathematics teacher', 'TEACHING', 45000, 'TEACHER'],
  ['Sanjay', 'Kulkarni', 'MALE', 'Science teacher', 'TEACHING', 44000, 'TEACHER'],
  ['Neha', 'Joshi', 'FEMALE', 'Social Studies teacher', 'TEACHING', 41000, 'TEACHER'],
  ['Arvind', 'Pillai', 'MALE', 'Physical education teacher', 'TEACHING', 36000, null],
  ['Meenakshi', 'Bhat', 'FEMALE', 'Librarian', 'NON_TEACHING', 28000, null],
  ['Gopal', 'Das', 'MALE', 'Office assistant', 'NON_TEACHING', 18000, null],
]
const logins = {}
const staff = []
for (const [first, last, gender, designation, type, salary, role] of STAFF) {
  const email = `${first.toLowerCase()}+${run}@greenfield-sample.example`
  const body = {
    firstName: first, lastName: last, gender, phone: phone(), designation, staffType: type,
    joiningDate: '2023-06-01', basicSalary: `${salary}.00`,
    ...(role ? { login: { email, initialPassword: 'First-Pass-2026', roleCode: role } } : {}),
  }
  const hired = await call('POST', '/staff', t, body)
  staff.push({ ...hired, first, designation })
  if (role) {
    const own = `Sample-${first}-2026`
    await call('POST', '/auth/change-password', await login(email, 'First-Pass-2026'), { currentPassword: 'First-Pass-2026', newPassword: own })
    logins[role.toLowerCase()] ??= { email, password: own }
  }
}
const teacherFor = Object.fromEntries(SUBJECTS.map(([name], i) => [name, staff[3 + i]]))
console.log('staff')

// ---------------------------------------------------------- students

const admissionDate = '2026-04-06'
const students = [] // { id, guardianId, sectionId, classIndex }
let roll = 0
for (const [ci, c] of classes.entries()) {
  for (const section of c.sections) {
    roll = 0
    for (let i = 0; i < 9; i++) {
      const girl = random() < 0.5
      const first = girl ? pick(GIRLS) : pick(BOYS)
      const last = pick(SURNAMES)
      const s = await call('POST', '/students', t, {
        firstName: first, lastName: last, dateOfBirth: `${2021 - c.level}-${pad(between(1, 12))}-${pad(between(1, 28))}`,
        gender: girl ? 'FEMALE' : 'MALE', admissionDate, sectionId: section.id, rollNumber: String(++roll),
        guardians: [
          { firstName: pick(MOTHERS), lastName: last, phone: phone(), relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true },
          { firstName: pick(FATHERS), lastName: last, phone: phone(), relationship: 'FATHER', primary: false, emergencyContact: false, canPickup: true },
        ],
      })
      students.push({ id: s.id, guardianId: s.guardians[0].id, sectionId: section.id, classIndex: ci, name: `${first} ${last}` })
    }
  }
}
console.log(`${students.length} students`)

// ---------------------------------------------------- teacher subjects

for (const c of classes) {
  for (const section of c.sections) {
    for (const s of subjects) {
      const name = SUBJECTS[subjects.indexOf(s)][0]
      await call('POST', '/teacher-assignments', t, { staffId: teacherFor[name].id, sectionId: section.id, subjectId: s.id })
    }
  }
}

// --------------------------------------------------------- timetable

const SLOTS = [
  [1, 'Period 1', '08:30', '09:15', false], [2, 'Period 2', '09:15', '10:00', false], [3, 'Period 3', '10:00', '10:45', false],
  [4, 'Short break', '10:45', '11:00', true], [5, 'Period 4', '11:00', '11:45', false], [6, 'Period 5', '11:45', '12:30', false],
  [7, 'Lunch', '12:30', '13:10', true], [8, 'Period 6', '13:10', '13:55', false],
]
const slots = []
for (const [periodNumber, label, startTime, endTime, breakSlot] of SLOTS) {
  slots.push(await call('POST', '/timetable/period-slots', t, { periodNumber, label, startTime, endTime, breakSlot }))
}
const teaching = slots.filter((s, i) => !SLOTS[i][4])
for (const c of classes) {
  for (const [si, section] of c.sections.entries()) {
    for (let day = 1; day <= 6; day++) {
      for (const [pi, slot] of teaching.entries()) {
        const k = (day + pi + si * 2 + c.level) % subjects.length
        const name = SUBJECTS[k][0]
        try {
          await call('POST', '/timetable/entries', t, {
            sectionId: section.id, dayOfWeek: day, periodSlotId: slot.id, subjectId: subjects[k].id,
            staffId: teacherFor[name].id, room: `${c.level}${['A', 'B'][si]}`,
          })
        } catch {
          // That teacher is in another section then (one teacher per subject
          // here): the period stays free, as in a real timetable.
        }
      }
    }
  }
}
console.log('timetable')

// -------------------------------------------------- student attendance

const attendanceFrom = new Date(today.getFullYear(), today.getMonth() - 1, 1)
for (const day of workingDays(attendanceFrom, today)) {
  const isToday = iso(day) === todayIso
  for (const [ci, c] of classes.entries()) {
    for (const [si, section] of c.sections.entries()) {
      // Today, a believable morning: in each section one or two away, the
      // odd one on leave or late. Other days, about 1 in 15 away.
      const records = students.filter((s) => s.sectionId === section.id).map((s, i) => ({
        studentId: s.id,
        status: isToday
          ? (i === (ci + si) % 9 ? 'ABSENT' : i === (ci + si + 4) % 9 && si === 0 ? 'EXCUSED' : i === 7 && ci % 2 ? 'LATE' : 'PRESENT')
          : random() < 0.935 ? 'PRESENT' : random() < 0.4 ? 'LATE' : random() < 0.5 ? 'EXCUSED' : 'ABSENT',
      }))
      await call('POST', '/attendance/mark', t, { sectionId: section.id, date: iso(day), override: true, records })
    }
  }
}
console.log('student attendance')

// ------------------------------------------------------------- fees

const tuition = await call('POST', '/fees/heads', t, { name: 'Tuition fee', code: 'TUITION', headType: 'RECURRING', defaultAmount: '3500.00', refundable: false, displayOrder: 0 })
const lab = await call('POST', '/fees/heads', t, { name: 'Computer lab', code: 'LAB', headType: 'RECURRING', defaultAmount: '400.00', refundable: false, displayOrder: 1 })
for (const c of classes) {
  const base = 3000 + c.level * 150
  await call('POST', '/fees/structures', t, {
    name: `Grade ${c.level} fees`, classId: c.grade.id,
    items: [
      { feeHeadId: tuition.id, amount: `${base}.00`, frequency: 'MONTHLY', dueDayOfMonth: 10 },
      { feeHeadId: lab.id, amount: '400.00', frequency: 'MONTHLY', dueDayOfMonth: 10 },
    ],
  })
}
const months = [3, 2, 1, 0].map((back) => new Date(today.getFullYear(), today.getMonth() - back, 1))
for (const m of months) {
  const period = `${m.getFullYear()}-${pad(m.getMonth() + 1)}`
  await call('POST', '/fees/invoices/generate', t, { billingPeriod: period, issueDate: iso(m) })
}
// Most families pay each month within its first fortnight; this month,
// about two thirds have paid so far.
const owesThisMonth = new Set()
for (const [mi, m] of months.entries()) {
  const current = mi === months.length - 1
  for (const s of students) {
    if (random() > (current ? 0.65 : 0.92)) {
      if (current) owesThisMonth.add(s.id)
      continue
    }
    const level = classes[s.classIndex].level
    const amount = 3000 + level * 150 + 400
    const day = current ? Math.min(between(1, 12), today.getDate()) : between(2, 14)
    const method = pick(['CASH', 'CASH', 'ONLINE', 'BANK_TRANSFER', 'CHEQUE'])
    await call('POST', '/finance/payments', t, {
      studentId: s.id, amount: `${amount}.00`, method,
      paymentDate: iso(new Date(m.getFullYear(), m.getMonth(), day)),
      // Made up, as everything here: non-cash payments need one.
      referenceNumber: method === 'CASH' ? undefined : `${method === 'CHEQUE' ? 'CHQ' : 'TXN'}-${between(100000, 999999)}`,
    })
  }
}
console.log('fees and payments')

for (const [mi, m] of months.entries()) {
  const last = mi === months.length - 1 ? today.getDate() : 26
  const spend = [
    ['Utilities', 'Electricity bill', between(14000, 19000)],
    ['Utilities', 'Water and internet', between(4000, 6000)],
    ['Supplies', 'Stationery and chalk', between(3000, 7000)],
    ['Maintenance', 'Classroom repairs', between(5000, 12000)],
  ]
  for (const [i, [category, description, amount]] of spend.entries()) {
    await call('POST', '/finance/expenses', t, {
      category, description, amount: `${amount}.00`, paymentMethod: pick(['CASH', 'BANK_TRANSFER']),
      expenseDate: iso(new Date(m.getFullYear(), m.getMonth(), Math.min(5 + i * 6, last))),
    })
  }
}
console.log('expenses')

// ---------------------------------------------------- staff attendance

for (const day of workingDays(attendanceFrom, today)) {
  await call('PUT', '/staff-attendance/day', t, {
    date: iso(day),
    entries: staff.map((s) => ({ staffId: s.id, status: random() < 0.95 ? 'PRESENT' : 'ABSENT' })),
  })
}
console.log('staff attendance')

// ------------------------------------------------------------ salary

const lastMonth = new Date(today.getFullYear(), today.getMonth() - 1, 1)
const salaryPeriod = `${lastMonth.getFullYear()}-${pad(lastMonth.getMonth() + 1)}`
try {
  await call('POST', '/payroll/generate', t, { period: salaryPeriod })
  await call('POST', '/payroll/issue-all', t, { period: salaryPeriod })
  const month = await call('GET', `/payroll/months/${salaryPeriod}`, t)
  for (const slip of month.slips ?? []) {
    await call('POST', `/payroll/slips/${slip.id}/pay`, t, {
      paidOn: iso(new Date(today.getFullYear(), today.getMonth(), 1)), method: 'BANK_TRANSFER', reference: `NEFT-${between(100000, 999999)}`,
    })
  }
  console.log('salary')
} catch (e) {
  console.warn('salary skipped:', e.message)
}

// ------------------------------------------------------------- exams

// The CBSE 9-point scale, so results carry grades.
await call('POST', '/exams/grade-bands/presets/CBSE', t)

const exams = [
  ['Unit Test 1', 'TEST', new Date(today.getFullYear(), 6, 14)],
  ['Half-Yearly Examination', 'MIDTERM', new Date(today.getFullYear(), 8, 15)],
]
for (const [name, examType, start] of exams) {
  const end = new Date(start); end.setDate(end.getDate() + 6)
  const exam = await call('POST', '/exams', t, { name, examType, weightage: '50.00', startDate: iso(start), endDate: iso(end) })
  for (const c of classes) {
    for (const [i, s] of subjects.entries()) {
      const date = new Date(start); date.setDate(date.getDate() + i + (i >= 5 ? 1 : 0))
      if (date.getDay() === 0) date.setDate(date.getDate() + 1)
      const paper = await call('POST', `/exams/${exam.id}/schedules`, t, {
        classId: c.grade.id, subjectId: s.id, examDate: iso(date), startTime: '09:30', endTime: '12:30',
        maxMarks: '100.00', passingMarks: '33.00', room: `Hall ${c.level}`,
      })
      for (const section of c.sections) {
        const marks = students.filter((st) => st.sectionId === section.id).map((st) => ({
          studentId: st.id, marksObtained: String(between(46, 98)), absent: false,
        }))
        await call('POST', `/results/marks?sectionId=${section.id}`, t, { scheduleId: paper.id, marks })
      }
    }
  }
  await call('POST', `/exams/${exam.id}/publish`, t)
}
console.log('exams')

// ------------------------------------------------------------ notices

const in2days = new Date(today); in2days.setDate(today.getDate() + 2)
const NOTICES = [
  ['Parent-teacher meeting on Saturday', 'Class teachers will meet parents of Grades 5 to 8 from 9:30 am to 12:30 pm. Report cards for the half-yearly examination will be shared.', 'PARENTS', true],
  ['Diwali holidays', 'The school will remain closed for Diwali. Classes resume on the following Monday. Wishing all families a safe and happy festival.', 'ALL', false],
  ['Annual sports day practice', 'Students taking part in sports day will practise after the last period on Tuesdays and Thursdays. Please send sports shoes.', 'STUDENTS', false],
  ['Staff meeting', 'All teachers to meet in the library at 2:15 pm on Friday to plan the second term.', 'STAFF', false],
]
for (const [title, content, audience, pinned] of NOTICES) {
  const notice = await call('POST', '/notices', t, { title, content, audience, pinned })
  await call('POST', `/notices/${notice.id}/publish`, t)
}
console.log('notices')

// --------------------------------------------------------- enquiries

const ENQUIRIES = [
  ['Aarohi', 'Mehta', 'Swati', 'MOTHER', 'WALK_IN', null],
  ['Vivaan', 'Chopra', 'Rakesh', 'FATHER', 'PHONE', 'CONTACTED'],
  ['Myra', 'Saxena', 'Pallavi', 'MOTHER', 'REFERRAL', 'VISIT_BOOKED'],
  ['Reyansh', 'Agarwal', 'Nitin', 'FATHER', 'WEBSITE', null],
  ['Kiara', 'Bose', 'Moumita', 'MOTHER', 'SOCIAL_MEDIA', 'CONTACTED'],
  ['Atharv', 'Desai', 'Hemant', 'FATHER', 'NEWSPAPER', 'VISIT_BOOKED'],
  ['Navya', 'Hegde', 'Shruti', 'MOTHER', 'WALK_IN', 'CLOSED'],
]
for (const [child, last, parent, relationship, source, status] of ENQUIRIES) {
  const enquiry = await call('POST', '/enquiries', t, {
    childFirstName: child, childLastName: last, parentFirstName: parent, parentLastName: last, relationship,
    phone: phone(), source, classId: pick(classes).grade.id, notes: 'Sample enquiry',
  })
  if (status === 'CONTACTED') await call('POST', `/enquiries/${enquiry.id}/status`, t, { status })
  if (status === 'VISIT_BOOKED') await call('POST', `/enquiries/${enquiry.id}/status`, t, { status, visitOn: iso(in2days), visitTime: '11:00' })
  if (status === 'CLOSED') await call('POST', `/enquiries/${enquiry.id}/status`, t, { status, reason: 'Chose a school nearer home' })
}
console.log('enquiries')

// ------------------------------------------------- parent and student

// A Grade 7 child with this month's fee still to pay, so the parent's
// screens show a balance and a Pay button, not a row of zeros.
const child = students.find((s) => s.classIndex === 2 && owesThisMonth.has(s.id)) ?? students.find((s) => s.classIndex === 2)
const parent = { email: `parent+${run}@greenfield-sample.example`, password: 'Sample-Parent-2026' }
await call('POST', `/portal-accounts/guardians/${child.guardianId}`, t, { email: parent.email, initialPassword: 'First-Pass-2026', linkExistingAccount: false })
await call('PUT', `/portal-accounts/links/${child.id}/${child.guardianId}`, t, { portalAccess: true })
await call('POST', '/auth/change-password', await login(parent.email, 'First-Pass-2026'), { currentPassword: 'First-Pass-2026', newPassword: parent.password })

const pupil = { email: `student+${run}@greenfield-sample.example`, password: 'Sample-Student-2026' }
await call('POST', `/portal-accounts/students/${child.id}`, t, { email: pupil.email, initialPassword: 'First-Pass-2026' })
await call('POST', '/auth/change-password', await login(pupil.email, 'First-Pass-2026'), { currentPassword: 'First-Pass-2026', newPassword: pupil.password })

const out = {
  createdOn: todayIso, admin, ...logins, parent, student: pupil,
  child: { id: child.id, name: child.name },
  // Someone else with this month's fee due, for the fee counter's screenshot.
  owing: students.find((s) => owesThisMonth.has(s.id) && s.id !== child.id)?.name ?? students[0].name,
}
writeFileSync(new URL('./.sample-school.json', import.meta.url), JSON.stringify(out, null, 2))
console.log('done: sign-ins in scripts/sample-school/.sample-school.json')

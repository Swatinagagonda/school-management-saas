import {
  BarChart3,
  BookOpenCheck,
  CalendarCheck2,
  GraduationCap,
  IndianRupee,
  MessagesSquare,
  UserCog,
  type LucideIcon,
} from 'lucide-react'

/**
 * The homepage's words, kept apart from its layout so they can be checked
 * against what the product really does.
 *
 * RULE: "now" means built and working in the app today. "testing" means
 * built, but not yet connected to a live provider. "next" means planned in
 * docs/IMPLEMENTATION_PLAN.md and not built. Never move an item up a level
 * until it is true.
 */
export type Availability = 'now' | 'testing' | 'next'

export interface Feature {
  title: string
  blurb: string
  status: Availability
}

export interface FeatureGroup {
  key: string
  title: string
  icon: LucideIcon
  /** Icon tile colour. */
  tint: string
  features: Feature[]
}

export const FEATURE_GROUPS: FeatureGroup[] = [
  {
    key: 'admissions',
    title: 'Admissions and students',
    icon: GraduationCap,
    tint: 'bg-violet-600',
    features: [
      { title: 'Admission enquiries', blurb: 'Track each family from first call to visit to admission, and admit them in one step.', status: 'now' },
      { title: 'Admit a student', blurb: 'Student details, photo, both parents, who may collect the child, and the class and roll number.', status: 'now' },
      { title: 'Bulk admission from Excel', blurb: 'Fill in the sample file and upload it; every problem is shown before anything is saved.', status: 'now' },
      { title: 'Printable admission form', blurb: 'One A4 page with the child’s details, parents and signature lines, and an admission receipt.', status: 'now' },
      { title: 'Documents received', blurb: 'Tick off the school’s own list of documents at admission, note the originals given back, and print a receipt for the family.', status: 'now' },
      { title: 'ID cards', blurb: 'Printable ID cards for students and staff, one at a time or a whole class at once.', status: 'now' },
      { title: 'Promotion to the next session', blurb: 'Move a section up into the next school year, keeping each student’s history.', status: 'now' },
      { title: 'Former and passed-out students', blurb: 'Students who left or finished school stay on record, with their history, apart from the current list.', status: 'now' },
    ],
  },
  {
    key: 'attendance',
    title: 'Attendance and timetable',
    icon: CalendarCheck2,
    tint: 'bg-emerald-600',
    features: [
      { title: 'Daily register', blurb: 'Present, absent, late, half day or excused, by section, from a phone or a computer.', status: 'now' },
      { title: 'Monthly attendance', blurb: 'Every day of the month for a section, with each student’s percentage.', status: 'now' },
      { title: 'Holidays and working days', blurb: 'Your own working week and holiday list, so percentages are fair.', status: 'now' },
      { title: 'Timetable', blurb: 'Each section’s week and each teacher’s, built from your own period timings.', status: 'now' },
    ],
  },
  {
    key: 'exams',
    title: 'Exams and results',
    icon: BookOpenCheck,
    tint: 'bg-amber-500',
    features: [
      { title: 'Exams, date sheets and admit cards', blurb: 'Plan each exam’s papers and print the date sheet and admit cards.', status: 'now' },
      { title: 'Marks and grades', blurb: 'Teachers enter marks; grades follow your scale, such as CBSE’s 9-point scale.', status: 'now' },
      { title: 'Marksheets and result register', blurb: 'Printable marksheets, the result register and position holders.', status: 'now' },
      { title: 'Report cards', blurb: 'Several exams weighted into one report card for the year, ready to print.', status: 'now' },
      { title: 'Corrections with a record', blurb: 'A mark changed after results are published needs a reason, and every change is kept.', status: 'now' },
      { title: 'Combined result for parents', blurb: 'The year’s combined result card in the parent portal.', status: 'next' },
    ],
  },
  {
    key: 'fees',
    title: 'Fees and finance',
    icon: IndianRupee,
    tint: 'bg-brand-700',
    features: [
      { title: 'Fee structures and fee bills', blurb: 'Fee heads per class, monthly or one-time, with fee bills made in one click.', status: 'now' },
      { title: 'Fee counter and receipts', blurb: 'Find a family, take cash, cheque, transfer or card, and print the receipt.', status: 'now' },
      { title: 'Concessions and late fees', blurb: 'Concessions per student, late fees added on their own, and fines waived with a reason.', status: 'now' },
      { title: 'Defaulters and day-end cash', blurb: 'Who still owes, and what the counter took today, by method.', status: 'now' },
      { title: 'Fee reminders', blurb: 'Reminders to families with fees due, sent as parent alerts.', status: 'testing' },
      { title: 'Expenses', blurb: 'Record what the school spends, next to what it collects.', status: 'now' },
      { title: 'Online payment by UPI', blurb: 'Parents pay through your school’s own Razorpay account, and each payment becomes a receipt.', status: 'testing' },
    ],
  },
  {
    key: 'staff',
    title: 'Staff, salary and access',
    icon: UserCog,
    tint: 'bg-pink-600',
    features: [
      { title: 'Staff joining', blurb: 'Add a teacher or staff member in a few steps, with photo, role, salary, documents and a staff ID card.', status: 'now' },
      { title: 'Staff QR check-in', blurb: 'For staff only: they scan the QR code on their ID card at the gate; the school can require its location or network.', status: 'now' },
      { title: 'Staff attendance reports', blurb: 'Who came, who was late, month by month.', status: 'now' },
      { title: 'Salary slips', blurb: 'Monthly slips worked out from attendance; each staff member can see and print their own.', status: 'now' },
      { title: 'Roles and sign-ins', blurb: 'School admin, principal, office clerk, accountant, teacher and staff, each seeing only their part.', status: 'now' },
    ],
  },
  {
    key: 'families',
    title: 'Parents, students and messages',
    icon: MessagesSquare,
    tint: 'bg-teal-600',
    features: [
      { title: 'Parent portal', blurb: 'Attendance, results, fees and notices for each of their children, on any phone.', status: 'now' },
      { title: 'Student portal', blurb: 'A student’s own timetable, attendance and results.', status: 'now' },
      { title: 'Homework', blurb: 'Teachers post homework for their classes; parents and students see it on their phone, soonest due first.', status: 'now' },
      { title: 'Notice board', blurb: 'Notices for everyone, for staff, for parents or for one class.', status: 'now' },
      { title: 'Parent alerts', blurb: 'The school chooses which alerts go to parents by SMS or WhatsApp: absence, fee reminders and payment receipts.', status: 'testing' },
    ],
  },
  {
    key: 'reports',
    title: 'Dashboards and reports',
    icon: BarChart3,
    tint: 'bg-slate-700',
    features: [
      { title: 'Dashboards', blurb: 'For the office, the principal and the clerk: today’s attendance, money and what needs attention.', status: 'now' },
      // AI for three portals (owner, 2026-11-28): in testing until schools use it with their own key.
      { title: 'AI helpers', blurb: 'On the Standard and Premium plans: question and lesson plan drafts for teachers, a daily summary for the principal, and a study helper for students that stays off until the school switches it on. No student records are sent, and a person always checks.', status: 'testing' },
      { title: 'Report hub', blurb: 'Admissions, attendance, dues, collections and more, in Excel or printed.', status: 'now' },
      { title: 'Formal printouts', blurb: 'Reports, receipts and marksheets printed on your school’s letterhead, with its name, logo and signature.', status: 'now' },
      { title: 'Stock and inventory', blurb: 'What the school owns and where it is.', status: 'next' },
    ],
  },
]

export const AVAILABILITY_LABEL: Record<Availability, string> = {
  now: 'Available now',
  testing: 'In testing',
  next: 'Coming next',
}

/** Why schools choose us (owner, 2026-11-09): six things that are true today. */
export const WHY_POINTS = [
  { key: 'india', title: 'Made for Indian schools', blurb: 'Rupees, dates written the Indian way, CBSE-style grading, and printouts that follow the forms schools already use.' },
  { key: 'phone', title: 'Works on any phone', blurb: 'Nothing to install. Teachers, parents and the office use it in the browser of the phones and computers they already have.' },
  { key: 'parents', title: 'Parents stay in the loop', blurb: 'Attendance, homework, results, fee bills and receipts for their own child, in one place.' },
  { key: 'private', title: 'Your data stays private', blurb: 'Each school’s data is kept apart by the database itself, and each person sees only what their role needs.' },
  { key: 'together', title: 'Set up together', blurb: 'We set up your classes, fees and student list with you. You are not left to work it out alone.' },
  { key: 'pay', title: 'Pay monthly or yearly', blurb: 'Choose the plan that fits your school’s size, and pay monthly or yearly.' },
] as const

/** Who it is for (owner, 2026-11-09): what each person does with it, all available now. */
export const AUDIENCES = [
  { key: 'owners', title: 'Owners and principals', blurb: 'The whole school at a glance: who is present, fees collected and owed, results and staff.' },
  { key: 'office', title: 'Office and accounts', blurb: 'Admissions, fee bills, receipts, salary slips and the day’s collection, without registers.' },
  { key: 'teachers', title: 'Teachers', blurb: 'Take the register, enter marks and post homework from a phone, and see their own timetable.' },
  { key: 'parents', title: 'Parents', blurb: 'Their child’s attendance, homework, results and fees, and the school’s notices, on their phone.' },
] as const

export const STEPS = [
  { title: 'Book a consultation', blurb: 'Tell us about your school. We call to find a time and show you the system with classes and fees like yours.' },
  { title: 'Set up together', blurb: 'We set up your classes, sections, subjects and fees with you, and bring in your student list from Excel.' },
  { title: 'Invite your people', blurb: 'Staff get their sign-ins for their role; parents and students get theirs for the portal.' },
  { title: 'Run the school', blurb: 'Attendance, fees, exams and notices from day one, on the computers and phones you already have.' },
]

/**
 * Only what is built and tested (security reviews, docs/IMPLEMENTATION_PLAN.md).
 * Nothing about backups until backups exist and a restore has been tried.
 */
export const SECURITY_FACTS = [
  { title: 'Each school’s data kept apart', blurb: 'Separation is enforced by the database itself, not only by the app: one school’s records cannot be read from another school’s account.' },
  { title: 'Access by role', blurb: 'A teacher, an accountant, a clerk, a parent and a student each see only what their role needs. A parent sees only their own children.' },
  { title: 'Passwords and keys protected', blurb: 'Passwords are stored only as one-way hashes. Payment gateway keys are stored encrypted and never shown again after they are saved.' },
  { title: 'Sign-in protection', blurb: 'Repeated wrong passwords pause sign-in, and attempts from one address are limited. Reset links work once and expire within 30 minutes.' },
  { title: 'A record of changes', blurb: 'Changing someone’s role, and correcting a published mark, are recorded with who did it and when.' },
  { title: 'Safer uploads', blurb: 'Photos are checked and re-saved on upload, which removes hidden location data a phone may add.' },
]

export const PRIVACY_POINTS = [
  'The school decides what is collected about its students and staff; we keep it and process it for the school.',
  'We do not sell personal data, show advertising, or track or profile children.',
  'A parent can ask the school to see, correct or delete their child’s data.',
  'Built to support India’s Digital Personal Data Protection Act, 2023 and the DPDP Rules, 2025, including care for children’s data.',
]

export const FAQ = [
  { q: 'Do parents need to install an app?', a: 'No. Parents and students sign in from their phone’s browser with the email and password the school gives them.' },
  { q: 'Does it work on a phone?', a: 'Yes. Every part works in a phone’s browser, so a teacher can take the register in class and a parent can check fees at home. The office can use a computer.' },
  { q: 'Can we bring in our existing student list?', a: 'Yes. Fill in the sample Excel file and upload it. Every problem is shown before anything is saved.' },
  { q: 'Can we print receipts, ID cards and marksheets?', a: 'Yes. Fee receipts, admission forms and receipts, the documents receipt, ID cards, admit cards, report cards, marksheets, the result register and reports print on your school’s letterhead, with its name, logo and signature.' },
  { q: 'Can parents pay fees online?', a: 'Online payment by UPI, through your school’s own Razorpay account, is built and in testing. Until it is live, fees are taken at the counter and every payment gets a receipt.' },
  { q: 'Do SMS and WhatsApp messages go out?', a: 'Parent alerts are built and in testing: the school chooses which ones go out. They go live once a messaging provider is connected for your school.' },
  { q: 'Does it handle staff attendance and salary?', a: 'Yes. Staff (not students) can check in with the QR code on their ID card, and salary slips are worked out from attendance.' },
  { q: 'Who can see what?', a: 'Each school’s data is kept apart. Inside a school, each person sees only what their role needs, and a parent sees only their own children.' },
  { q: 'Can we take our data out?', a: 'Yes. Student lists and reports export to Excel at any time.' },
  { q: 'Can we try it first?', a: 'Yes. Open the demo school from the top of this page and look around as a principal, a teacher or a parent; nothing is saved there. Or book a consultation to see it with classes and fees like yours. A new school then starts on a free trial while we set it up with you.' },
  { q: 'How much does it cost?', a: 'Prices are coming soon. Each plan’s limits and features are listed in Plans above, and you can pay monthly or yearly.' },
  { q: 'What happens if a plan ends?', a: 'You are told before it ends. After a short grace period the school becomes read-only: everyone can still sign in, see and download everything, and nothing is deleted.' },
  { q: 'Do you help us set it up?', a: 'Yes. We set up your classes, sections, subjects and fees with you, and bring in your student list from Excel.' },
  { q: 'How do we start?', a: 'Book a consultation. We show you the system with classes and fees like yours, then set it up with you.' },
]

/**
 * PLACEHOLDER (owner's request, 2026-10-23): made-up wording to be replaced
 * with the real story. Even here: no customers, numbers, awards or
 * testimonials. While this is true the page says so beside the text.
 */
/** About us (owner, 2026-11-09): what the product is and does. No claims about a team, customers or numbers. */
export const ABOUT = {
  heading: 'School management that keeps the office calm',
  opening: 'EasyFlowSchool brings a school’s daily work into one system: admissions, attendance, timetables, homework, exams and report cards, fees and receipts, staff and salary, and notices for families. It works in the browser on any phone or computer, with nothing to install.',
  /** Four small cards (owner, 2026-11-20): what the school gets, each in one line. No numbers or claims about the team. */
  cards: [
    { key: 'india', title: 'Built for Indian schools', line: 'Rupee amounts, Indian dates, CBSE-style grading, and printouts that follow the forms schools already use.' },
    { key: 'roles', title: 'Simple for every role', line: 'Principal, office, teachers, parents and students each see only what their work needs.' },
    { key: 'private', title: 'Private by design', line: 'Each school’s data is kept apart by the database itself.' },
    { key: 'setup', title: 'Set up with you', line: 'We set up your classes, fees and student list with you.' },
  ],
  closing: 'Some parts are still being built. The Features section marks each one as available now, in testing or coming next. To see it with your own classes and fees, book a free demo.',
} as const

/**
 * PLACEHOLDER contact details: example.com addresses and an obviously unused
 * number, so nothing reaches a stranger. Replace before launch.
 */
export const CONTACT_IS_PLACEHOLDER = true
export const CONTACT = {
  email: 'hello@easyflowschool.example',
  phone: '+91 00000 00000',
  hours: 'Monday to Saturday, 10 am to 6 pm',
  city: 'India',
}

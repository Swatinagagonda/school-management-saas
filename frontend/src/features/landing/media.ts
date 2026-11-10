import type { ComponentType } from 'react'
import { HeroIllustration, OfficeIllustration, ParentIllustration } from './illustrations'

/**
 * Every picture on the public homepage, in one place.
 *
 * SWAP ME:
 * - Illustrations: each entry draws an SVG from illustrations.tsx. To use a
 *   photo or a supplied image instead, set `src` (and `width`/`height`); the
 *   page then shows that image with the same alt text.
 * - Screenshots: overwrite the file in public/home/screens/ with one of the
 *   same name and size, or point `src` elsewhere and update `alt`, `width`
 *   and `height`. scripts/sample-school/capture.mjs re-takes them all from
 *   the Sample School that seed.mjs builds.
 *
 * Rules the page relies on:
 * - Every screenshot is of the demo school (Sunrise Public School (Demo),
 *   every name and number invented), captured by scratchpad
 *   tools/tour-capture.mjs, and the page says "Screens from our demo school".
 *   None is presented as a real school.
 * - Every picture has alt text that says what it shows.
 */

export interface Illustration {
  alt: string
  Draw: ComponentType<{ title: string; className?: string }>
  /** Set to use an image file instead of the drawing. */
  src?: string
  width?: number
  height?: number
}

export const ILLUSTRATIONS = {
  hero: {
    alt: 'A drawing of a school building and a bright classroom, where a teacher works at her desk while small cards float up: a ticked register, an attendance ring and a completed check.',
    Draw: HeroIllustration,
  },
  parent: {
    alt: 'A drawing of a parent on a sofa holding up a phone that shows a child’s results as a bar chart and a fee marked as paid.',
    Draw: ParentIllustration,
  },
  office: {
    alt: 'A drawing of a school office: a clerk at a computer, a receipt coming out of the printer, and a wall calendar with one day marked.',
    Draw: OfficeIllustration,
  },
} satisfies Record<string, Illustration>

export interface Shot {
  src: string
  alt: string
  caption: string
  width: number
  height: number
  /** A phone-width capture: drawn in a phone frame. */
  phone?: boolean
  /** The -sm.webp copy's width, when it is not the usual 720 (480 for a phone). */
  smallWidth?: number
}

/**
 * The smaller copy capture.mjs writes beside each screenshot (-sm.webp: 720 px
 * wide, 480 for a phone capture), offered through srcset: enough for a phone's
 * screen at its pixel density, so a phone never downloads the big one.
 */
export function srcSetOf(shot: Shot): string {
  return `${shot.src.replace(/\.webp$/, '-sm.webp')} ${shot.smallWidth ?? (shot.phone ? 480 : 720)}w, ${shot.src} ${shot.width}w`
}

const DASHBOARD: Shot = {
  src: '/home/screens/demo-dashboard.webp',
  alt: 'The principal’s dashboard in the demo school: 72 students, 144 parents and 11 staff; 60 of 72 students present today; fees collected this month; charts of students and staff present today; leave requests, money still owed, enquiries and the notice board.',
  caption: '',
  width: 1600,
  height: 1000,
  smallWidth: 800,
}

const PHONE_REGISTER: Shot = {
  src: '/home/screens/demo-phone-attendance.webp',
  alt: 'Taking the register on a phone for Grade 5 A in the demo school: the section and date chosen, an All present button, and each student with buttons for present, absent, late, half day and excused.',
  caption: '',
  width: 720,
  height: 1558,
  phone: true,
}

const PHONE_PARENT: Shot = {
  src: '/home/screens/demo-phone-parent.webp',
  alt: 'The parent portal on a phone in the demo school: the child’s name and class, tabs for home, attendance and results, homework, today’s timetable and the school’s notices.',
  caption: '',
  width: 720,
  height: 1558,
  phone: true,
}

/**
 * "See it in action" (owner, 2026-11-10): five large screens from the demo
 * school, each with three points that are true of the app today.
 */
export const TOUR: (Shot & { key: string; title: string; points: string[] })[] = [
  {
    key: 'dashboard', title: 'The whole school on one screen',
    points: [
      'Students and staff present today, with the registers still to take.',
      'Fees collected this month, and how much is still owed.',
      'Leave requests, enquiries and the notice board, in one place.',
    ],
    ...DASHBOARD,
  },
  {
    key: 'register', title: 'The register, taken on a phone',
    points: [
      'Choose the section and the date, then mark each student present, absent, late, half day or excused.',
      'All present in one tap, then change the few who are away.',
      'Saving again updates the day; it never makes a duplicate.',
    ],
    ...PHONE_REGISTER,
  },
  {
    key: 'receipt', title: 'A receipt for every fee',
    points: [
      'A parent copy and a school copy on one sheet.',
      'The amount in figures and in words, with the fee bill it pays.',
      'How it was paid, the reference, and who received it.',
    ],
    src: '/home/screens/demo-receipt.webp',
    alt: 'A printed fee receipt from the demo school: a parent copy and a school copy, each with the school’s name and address, receipt number and date, the student and class, the fee bill paid, the total in figures and in words, how it was paid and who received it.',
    caption: '',
    width: 1200,
    height: 1200,
    smallWidth: 700,
  },
  {
    key: 'results', title: 'Results, ranked and ready to print',
    points: [
      'Every student’s marks by subject, with the total, percentage and grade.',
      'Pass or fail and each student’s position, with the top three listed.',
      'Lines for the class teacher and the principal to sign.',
    ],
    src: '/home/screens/demo-result-register.webp',
    alt: 'The result register for the Half-Yearly Examination, Grade 7 A, in the demo school: each student’s marks in five subjects, total, percentage, grade, result and position, the class average, and the three position holders.',
    caption: '',
    width: 1600,
    height: 1000,
    smallWidth: 800,
  },
  {
    key: 'parent', title: 'Every family, on their own phone',
    points: [
      'Homework, today’s timetable and the school’s notices on the first screen.',
      'Their child’s attendance and results, a tap away.',
      'Nothing to install: it opens in the phone’s browser.',
    ],
    ...PHONE_PARENT,
  },
]

/** The tabbed showcase: one role at a time, picture and words together. */
export const SHOWCASE: {
  key: 'principal' | 'teacher' | 'parent'
  label: string
  heading: string
  points: string[]
  shot: Shot
}[] = [
  {
    key: 'principal',
    label: 'Principal',
    heading: 'See the whole school before the first bell',
    points: [
      'Who is present today, class by class, and which registers are still to be taken.',
      'Fees collected this month, what is still owed, and the day’s cash.',
      'Results, staff attendance and salary, without asking the office.',
    ],
    shot: { ...DASHBOARD, caption: 'Today’s attendance, money and what needs attention, at a glance.' },
  },
  {
    key: 'teacher',
    label: 'Teacher',
    heading: 'Take the register from the classroom',
    points: [
      'Mark present, absent, late, half day or excused, from a phone.',
      'Enter marks for your own classes; results follow the school’s grading scale.',
      'Your own timetable for the week, always up to date.',
    ],
    shot: { ...PHONE_REGISTER, caption: 'A teacher marks the register on a phone.' },
  },
  {
    key: 'parent',
    label: 'Parent',
    heading: 'Every family kept in the loop',
    points: [
      'Attendance, published results, fees and notices for each child, in one place.',
      'Nothing to install: it opens in the phone’s browser.',
      'A parent sees only their own children.',
    ],
    shot: { ...PHONE_PARENT, caption: 'Homework, notices, attendance and results for their child, on any phone.' },
  },
]

/**
 * The hero's two screens (owner, 2026-11-09): the real app, captured from the
 * demo school (Sunrise Public School, every name and number invented) by
 * scratchpad tools/demo-capture.mjs. Shown under "Screens from our demo school".
 */
export const HERO_SHOTS: { laptop: Shot; phone: Shot } = {
  laptop: DASHBOARD,
  phone: PHONE_PARENT,
}

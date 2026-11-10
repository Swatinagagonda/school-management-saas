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
 * - Every screenshot is of the made-up Sample School and is labelled
 *   "Sample data". None is presented as a real school.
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
}

/**
 * The smaller copy capture.mjs writes beside each screenshot (-sm.webp: 720 px
 * wide, 480 for a phone capture), offered through srcset: enough for a phone's
 * screen at its pixel density, so a phone never downloads the big one.
 */
export function srcSetOf(shot: Shot): string {
  return `${shot.src.replace(/\.webp$/, '-sm.webp')} ${shot.phone ? 480 : 720}w, ${shot.src} ${shot.width}w`
}

/** The three key screens, shown as small cards that open larger. */
export const KEY_SHOTS: (Shot & { key: string; title: string })[] = [
  {
    key: 'dashboard',
    title: 'The office dashboard',
    src: '/home/screens/dashboard.webp',
    alt: 'The school dashboard: counts of students, parents and staff; how many students are present today; fees collected this month; charts of students and staff present today; and quick links to mark attendance, collect a fee and admit a student.',
    caption: 'Today’s attendance, money and what needs attention, at a glance.',
    width: 1440,
    height: 900,
  },
  {
    key: 'parent',
    title: 'A parent’s phone',
    src: '/home/screens/phone-parent.webp',
    alt: 'The parent portal on a phone: a welcome for the parent, and their child’s card showing attendance percentage, published results and the fee balance due, with buttons for attendance, results, timetable and fees.',
    caption: 'Attendance, results and fees for their child, on any phone.',
    width: 640,
    height: 1385,
    phone: true,
  },
  {
    key: 'receipt',
    title: 'A printed fee receipt',
    src: '/home/screens/receipt.webp',
    alt: 'A fee receipt ready to print, with a parent copy and a school copy: the school’s name and address, receipt number, date, student, class, the fee bill paid, the amount in figures and in words, how it was paid and who received it.',
    caption: 'A parent copy and a school copy, with the amount in words.',
    width: 900,
    height: 900,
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
    shot: KEY_SHOTS[0]!,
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
    shot: {
      src: '/home/screens/phone-attendance.webp',
      alt: 'Taking attendance on a phone for Grade 5 A: each student with buttons for present, absent, late, half day and excused, one marked absent.',
      caption: 'A teacher marks the register on a phone.',
      width: 640,
      height: 1385,
      phone: true,
    },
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
    shot: KEY_SHOTS[1]!,
  },
]

/**
 * The hero's two screens (owner, 2026-11-09): the real app, captured from the
 * demo school (Sunrise Public School, every name and number invented) by
 * scratchpad tools/demo-capture.mjs. Shown under "Screens from our demo school".
 */
export const HERO_SHOTS: { laptop: Shot; phone: Shot } = {
  laptop: {
    src: '/home/screens/demo-dashboard.webp',
    alt: 'The principal’s dashboard of the demo school: students, parents and staff counted, 60 of 72 students present today, fees collected this month, charts of students and staff present today, and what needs attention.',
    caption: '',
    width: 1440,
    height: 900,
  },
  phone: {
    src: '/home/screens/demo-phone-parent.webp',
    alt: 'The parent portal of the demo school on a phone: a welcome for the parent, their child’s homework, today’s timetable and the school’s notices.',
    caption: '',
    width: 640,
    height: 1385,
    phone: true,
  },
}

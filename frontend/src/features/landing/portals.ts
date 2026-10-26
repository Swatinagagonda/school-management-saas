import { Briefcase, GraduationCap, HeartHandshake, ShieldCheck, type LucideIcon } from 'lucide-react'

/**
 * The four doors on the landing page, and the sign-in page each one leads to.
 *
 * <p>One module so the card and the page it opens cannot disagree about
 * their heading or their colour: the landing page reads it to draw the
 * cards, and the two sign-in pages read it to dress themselves from `?as=`.
 *
 * <strong>Choosing a card changes wording and colour, nothing else.</strong>
 * Both doors post the same credentials to the same endpoint and render the
 * same refusal, so no card can be used to discover whether an address exists
 * or what kind of account it is. Picking the wrong one still signs you in;
 * `ProtectedRoute` then sends you where you belong.
 */
export type PortalKey = 'principal' | 'staff' | 'parent' | 'student'

export interface Portal {
  key: PortalKey
  /** On the card. */
  title: string
  /** One line, on the card. */
  blurb: string
  /** The heading on the sign-in page this card opens. */
  heading: string
  /** The line under that heading. */
  subheading: string
  door: '/login' | '/portal/login'
  icon: LucideIcon
  /** Card surface and border. */
  surface: string
  /** The icon tile, solid so the meaning reads before the words. */
  tile: string
  /** The card's own sign-in button. */
  button: string
  /** The accent on the sign-in page: a soft tile behind the icon. */
  accent: string
  /**
   * The sign-in page's button in this portal's colour, dark enough for its
   * white text to reach WCAG AA (4.5:1) at rest, on hover and when pressed.
   * Marked important (!):
   * the shared button's own blue would otherwise win, as cn() joins classes
   * without resolving conflicts.
   */
  submit: string
}

export const PORTALS: Portal[] = [
  {
    key: 'principal',
    title: 'Principal',
    blurb: 'See every class, every rupee and every result in one place.',
    heading: 'Principal sign-in',
    subheading: 'See every class, every rupee and every result in one place.',
    door: '/login',
    icon: ShieldCheck,
    surface: 'border-violet-200 bg-linear-to-br from-violet-50 to-white hover:border-violet-300',
    tile: 'bg-violet-600 text-white shadow-lg shadow-violet-600/25',
    button: 'bg-violet-600 text-white hover:bg-violet-700',
    accent: 'bg-violet-50 text-violet-700 ring-1 ring-violet-100',
    submit: 'bg-violet-600! hover:bg-violet-700! active:bg-violet-800! shadow-lg! shadow-violet-600/30!',
  },
  {
    key: 'staff',
    title: 'Staff',
    blurb: 'Attendance, marks, fees and notices for the work you do daily.',
    heading: 'Staff sign-in',
    subheading: 'Teachers, accountants and the office.',
    door: '/login',
    icon: Briefcase,
    surface: 'border-brand-200 bg-linear-to-br from-brand-50 to-white hover:border-brand-300',
    tile: 'bg-brand-600 text-white shadow-lg shadow-brand-600/25',
    button: 'bg-brand-600 text-white hover:bg-brand-700',
    accent: 'bg-brand-50 text-brand-700 ring-1 ring-brand-100',
    submit: 'shadow-lg! shadow-brand-600/30!',
  },
  {
    key: 'parent',
    title: 'Parent',
    blurb: "Your child's attendance, results, fees and school notices.",
    heading: 'Parent sign-in',
    subheading: 'Follow your child’s school life, any time.',
    door: '/portal/login',
    icon: HeartHandshake,
    surface: 'border-emerald-200 bg-linear-to-br from-emerald-50 to-white hover:border-emerald-300',
    tile: 'bg-emerald-600 text-white shadow-lg shadow-emerald-600/25',
    button: 'bg-emerald-600 text-white hover:bg-emerald-700',
    accent: 'bg-emerald-50 text-emerald-700 ring-1 ring-emerald-100',
    submit: 'bg-emerald-700! hover:bg-emerald-800! active:bg-emerald-900! shadow-lg! shadow-emerald-700/30!',
  },
  {
    key: 'student',
    title: 'Student',
    blurb: 'Your timetable, your attendance and your results.',
    heading: 'Student sign-in',
    subheading: 'Your timetable, attendance and results.',
    door: '/portal/login',
    icon: GraduationCap,
    surface: 'border-orange-200 bg-linear-to-br from-orange-50 to-white hover:border-orange-300',
    tile: 'bg-orange-500 text-white shadow-lg shadow-orange-500/25',
    button: 'bg-orange-500 text-white hover:bg-orange-600',
    accent: 'bg-orange-50 text-orange-700 ring-1 ring-orange-100',
    submit: 'bg-orange-700! hover:bg-orange-800! active:bg-orange-900! shadow-lg! shadow-orange-700/30!',
  },
]

/**
 * The portal a sign-in page was opened as, from `?as=`.
 *
 * <p>Returns undefined for anything unrecognised, so the page falls back to
 * its own wording rather than trusting a hand-typed parameter. The value is
 * a label, never a permission: the server neither sees it nor cares.
 */
export function portalFor(key: string | null, door: Portal['door']): Portal | undefined {
  const found = PORTALS.find((portal) => portal.key === key)
  // A parent key on the staff door would dress the page in the wrong words,
  // so the door has to agree as well.
  return found && found.door === door ? found : undefined
}

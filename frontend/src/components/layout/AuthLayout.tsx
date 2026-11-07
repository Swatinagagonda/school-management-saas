import {
  Award,
  BellRing,
  BookOpenCheck,
  CalendarCheck2,
  CalendarOff,
  CalendarRange,
  ClipboardCheck,
  GraduationCap,
  ReceiptText,
  ShieldCheck,
  UsersRound,
  Wallet,
} from 'lucide-react'
import type { ReactNode } from 'react'
import { BrandMark, BRAND_NAME } from '@/features/landing/brand'
import type { PortalKey } from '@/features/landing/portals'
import { RoleArt } from '@/features/landing/RoleArt'
import { cn } from '@/lib/cn'
import { ThemeToggle } from '@/components/ui/ThemeToggle'
import { BookStack, DeskLamp, PaperBackdrop, SubjectNetwork } from './SchoolScene'

/**
 * What the side panel says, per audience.
 *
 * <p>The office is sold a system to run; a family is reassured about their own
 * child. Promising "defaulter tracking" to a parent signing in to check a
 * result is the kind of mismatch that makes a portal feel like the wrong door.
 */
const PANELS = {
  staff: {
    headline: 'Run your whole school from one calm, clear workspace.',
    note: 'Staff, parents and students each see only what is theirs.',
    features: [
      { icon: CalendarCheck2, text: 'Attendance, timetables and exam results in one place' },
      { icon: ReceiptText, text: 'Fee bills, receipts and defaulter tracking' },
      { icon: UsersRound, text: 'A Parent Portal and Student Portal for every family' },
      { icon: ShieldCheck, text: "Each school's data kept strictly separate" },
    ],
  },
  family: {
    headline: 'Follow your child’s school life, any time.',
    note: 'You see your own children and nobody else’s.',
    features: [
      { icon: CalendarCheck2, text: 'Attendance day by day, and the month at a glance' },
      { icon: GraduationCap, text: 'Exam results and report cards as soon as they are released' },
      { icon: Wallet, text: 'Fee bills, receipts and online payment' },
      { icon: BellRing, text: 'Notices and messages from the school' },
    ],
  },
} as const

export type AuthAudience = keyof typeof PANELS

/**
 * What each portal's own sign-in page promises (owner, 2026-11-07): that
 * person's own work, and only things the app really does.
 */
const ROLE_PANELS: Record<PortalKey, { headline: string; note: string; features: { icon: typeof Award; text: string }[] }> = {
  principal: {
    headline: 'Your whole school, at a glance.',
    note: 'Sign in with the email your school gave you.',
    features: [
      { icon: CalendarCheck2, text: "Every class's attendance today, and the month" },
      { icon: Wallet, text: 'Fees collected, and who still owes' },
      { icon: Award, text: 'Results and the Result register' },
      { icon: CalendarOff, text: 'Leave requests waiting for you' },
    ],
  },
  staff: {
    headline: "Your day's work, in a few taps.",
    note: 'Teachers, accountants and the office each see what is theirs.',
    features: [
      { icon: ClipboardCheck, text: 'Mark attendance and enter marks' },
      { icon: BookOpenCheck, text: 'Post homework for your classes' },
      { icon: ReceiptText, text: 'Collect fees and print receipts' },
      { icon: CalendarRange, text: 'Your timetable, and leave in a few taps' },
    ],
  },
  parent: {
    headline: 'Your child’s school day, on your phone.',
    note: 'You see your own children and nobody else’s.',
    features: [
      { icon: CalendarCheck2, text: 'Attendance day by day' },
      { icon: BookOpenCheck, text: 'Homework and results' },
      { icon: Wallet, text: 'Fee bills, receipts and online payment' },
      { icon: BellRing, text: 'Notices from the school' },
    ],
  },
  student: {
    headline: 'Your school week, in one place.',
    note: 'Sign in with the details your school gave you.',
    features: [
      { icon: CalendarRange, text: 'Your timetable' },
      { icon: CalendarCheck2, text: 'Your attendance' },
      { icon: GraduationCap, text: 'Your results' },
      { icon: BellRing, text: 'Notices from the school' },
    ],
  },
}

/**
 * The frame for signing in, registering and replacing a password.
 *
 * From `lg` up, a branded panel sits beside the form and says what the
 * product is; on a phone the form stands alone under the product mark, so
 * nothing pushes the fields below the fold.
 *
 * <p>{@code illustrated} dresses that panel in the landing page's paper and
 * drawings, for the doors in from the landing page. It is off by default:
 * a screen reached once signed in, like changing a password, keeps the plain
 * panel, in line with the plain background inside the app.
 */
export function AuthLayout({
  title,
  description,
  icon,
  children,
  footer,
  wide = false,
  audience = 'staff',
  back,
  iconClassName,
  illustrated = false,
  role,
}: {
  title: ReactNode
  description?: ReactNode
  /** Replaces the product mark above the title. */
  icon?: ReactNode
  children: ReactNode
  footer?: ReactNode
  /** A wider form column, for registration. */
  wide?: boolean
  /** Who this page is for; chooses the side panel's words. */
  audience?: AuthAudience
  /** A way back, shown above the title when this page was opened from one. */
  back?: ReactNode
  /** Colours the icon tile to match the card that opened this page. */
  iconClassName?: string
  /** The landing page's artwork in the side panel. Public pages only. */
  illustrated?: boolean
  /** The portal card that opened this page: its own words and drawing in the side panel. */
  role?: PortalKey
}) {
  const panel = PANELS[audience]
  return (
    <div className="flex min-h-dvh bg-canvas">
      {/* Paper and drawings on the public doors; otherwise deep navy, slowly drifting lights, a faint grid. */}
      {illustrated ? <IllustratedPanel audience={audience} role={role} /> : (
        <aside data-fixed-colors className="relative isolate hidden w-[44%] max-w-xl shrink-0 overflow-hidden bg-navy-950 px-12 py-12 text-white lg:flex lg:flex-col">
          <div className="pointer-events-none absolute -left-24 -top-24 -z-10 size-96 rounded-full bg-brand-600/45 blur-[110px] motion-safe:animate-drift" aria-hidden="true" />
          <div className="pointer-events-none absolute -right-24 top-1/3 -z-10 size-80 rounded-full bg-teal-500/30 blur-[110px] motion-safe:animate-drift [animation-delay:-6s]" aria-hidden="true" />
          <div className="pointer-events-none absolute -bottom-32 left-1/4 -z-10 size-96 rounded-full bg-violet-600/35 blur-[110px] motion-safe:animate-drift [animation-delay:-12s]" aria-hidden="true" />
          <div
            className="pointer-events-none absolute inset-0 -z-10 opacity-[0.07] [background-image:linear-gradient(white_1px,transparent_1px),linear-gradient(90deg,white_1px,transparent_1px)] [background-size:48px_48px] [mask-image:radial-gradient(ellipse_at_center,black_30%,transparent_75%)]"
            aria-hidden="true"
          />

          <div className="relative flex items-center gap-3">
            <BrandMark className="size-10" />
            <span className="text-base font-semibold tracking-tight">
              {BRAND_NAME}{audience === 'family' && <span className="text-white/60"> · Portal</span>}
            </span>
          </div>

          <div className="relative my-auto py-12">
            <h2 className="max-w-md bg-linear-to-br from-white via-white to-teal-200 bg-clip-text text-3xl font-semibold leading-tight tracking-tight text-transparent">
              {panel.headline}
            </h2>
            <ul className="mt-8 space-y-4">
              {panel.features.map((feature) => (
                <li key={feature.text} className="flex items-center gap-3 text-sm text-white/85">
                  <span className="flex size-9 shrink-0 items-center justify-center rounded-full bg-teal-400/15 ring-1 ring-teal-300/25">
                    <feature.icon className="size-4 text-teal-200" aria-hidden="true" />
                  </span>
                  {feature.text}
                </li>
              ))}
            </ul>
          </div>

          <p className="relative text-xs text-white/60">{panel.note}</p>
        </aside>
      )}

      {/* The form in a white card, on a softly lit background. */}
      <main className="relative flex flex-1 items-center justify-center overflow-hidden bg-[radial-gradient(ellipse_at_top_right,var(--color-brand-50),transparent_55%),radial-gradient(ellipse_at_bottom_left,var(--efs-glow-teal,oklch(0.96_0.03_180)),transparent_50%)] px-4 py-10 sm:px-8">
        <ThemeToggle className="absolute right-3 top-3 sm:right-5 sm:top-5" />
        <div className={cn('w-full rounded-3xl bg-white p-6 shadow-[0_24px_60px_-20px_rgb(15_23_42/0.25)] ring-1 ring-ink-200/60 sm:p-8', wide ? 'max-w-xl' : 'max-w-md')}>
          <div className="mb-8 animate-rise-in">
            {back && <div className="mb-5">{back}</div>}
            {/* One icon tile at every size, in the colour of the card that opened the page. */}
            {icon ? (
              <div
                className={cn(
                  'mb-5 flex size-12 items-center justify-center rounded-full',
                  iconClassName ?? 'bg-brand-50 text-brand-600 ring-1 ring-brand-100',
                )}
              >
                {icon}
              </div>
            ) : (
              <div className="mb-5 flex size-12 items-center justify-center rounded-full bg-linear-to-br from-brand-500 to-teal-500 text-white shadow-[0_8px_20px_-6px_rgb(20_184_166/0.5)] lg:hidden">
                <GraduationCap className="size-6" aria-hidden="true" />
              </div>
            )}
            <h1 className="text-2xl font-semibold tracking-tight text-ink-950">{title}</h1>
            {description && <p className="mt-1.5 text-sm text-ink-500">{description}</p>}
          </div>

          <div className="animate-rise-in">{children}</div>

          {footer && <div className="mt-8 text-center text-sm text-ink-500">{footer}</div>}
        </div>
      </main>
    </div>
  )
}

/**
 * The side panel on paper: the same words, among the landing page's drawings.
 * In dark mode the paper and the drawings turn dark with the form beside them.
 */
function IllustratedPanel({ audience, role }: { audience: AuthAudience; role?: PortalKey }) {
  const panel = role ? ROLE_PANELS[role] : PANELS[audience]
  return (
    <aside data-testid="auth-artwork" className="relative isolate hidden w-[44%] max-w-xl shrink-0 overflow-hidden px-12 py-12 text-ink-900 lg:flex lg:flex-col">
      {/* A flatter oval than the landing page's, so the blue stays in the far corners, clear of the words. */}
      <PaperBackdrop shape="h-[118%] w-[195%] rotate-[24deg]" />
      <SubjectNetwork className="opacity-40" />
      {/* Clean paper behind the words, so they read easily over the bubbles. */}
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 -z-10 bg-[radial-gradient(ellipse_70%_45%_at_40%_50%,var(--efs-scene-paper,#f4f5f8)_60%,transparent_100%)]"
      />
      <DeskLamp className="absolute right-6 top-0 -z-10 w-20" />
      <BookStack className="absolute -right-6 bottom-10 -z-10 w-28" />

      <div className="relative flex items-center gap-3">
        <BrandMark className="size-10" />
        <span className="text-base font-semibold tracking-tight text-ink-950">
          {BRAND_NAME}{audience === 'family' && <span className="text-ink-600"> · Portal</span>}
        </span>
      </div>

      <div className="relative my-auto max-w-sm py-12">
        {role && <RoleArt role={role} className="mb-6 w-48 motion-safe:animate-float-slow" />}
        <h2 className="text-3xl font-semibold leading-tight tracking-tight text-ink-950">{panel.headline}</h2>
        <ul className="mt-8 space-y-4">
          {panel.features.map((feature) => (
            <li key={feature.text} className="flex items-center gap-3 text-sm font-medium text-ink-700">
              <span className="flex size-9 shrink-0 items-center justify-center rounded-full bg-white shadow-sm ring-1 ring-brand-100">
                <feature.icon className="size-4 text-brand-600" aria-hidden="true" />
              </span>
              {feature.text}
            </li>
          ))}
        </ul>
      </div>

      <p className="relative text-xs font-medium text-ink-600">{panel.note}</p>
    </aside>
  )
}

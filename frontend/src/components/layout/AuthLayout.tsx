import {
  Award,
  BellRing,
  BookOpenCheck,
  CalendarCheck2,
  CalendarRange,
  ClipboardCheck,
  GraduationCap,
  ReceiptText,
  ShieldCheck,
  Wallet,
} from 'lucide-react'
import type { ReactNode } from 'react'
import { BrandMark, BRAND_NAME } from '@/features/landing/brand'
import { Photo } from '@/features/landing/Photo'
import { PHOTOS } from '@/features/landing/photos'
import type { PortalKey } from '@/features/landing/portals'
import { cn } from '@/lib/cn'
import { ThemeToggle } from '@/components/ui/ThemeToggle'

/**
 * What the side panel says, per audience: three clear points each (owner,
 * 2026-11-11), only things the app does today.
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
      { icon: ReceiptText, text: 'Fee bills, receipts and who still owes' },
      { icon: ShieldCheck, text: "Each school's data kept strictly separate" },
    ],
  },
  family: {
    headline: 'Follow your child’s school life, any time.',
    note: 'You see your own children and nobody else’s.',
    features: [
      { icon: CalendarCheck2, text: 'Attendance day by day, and the month at a glance' },
      { icon: GraduationCap, text: 'Exam results and report cards as soon as they are released' },
      { icon: BellRing, text: 'Fee bills, receipts and notices from the school' },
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
    ],
  },
  staff: {
    headline: "Your day's work, in a few taps.",
    note: 'Teachers, accountants and the office each see what is theirs.',
    features: [
      { icon: ClipboardCheck, text: 'Mark attendance, enter marks and post homework' },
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
      { icon: Wallet, text: 'Fee bills, receipts and notices from the school' },
    ],
  },
  student: {
    headline: 'Your school week, in one place.',
    note: 'Sign in with the details your school gave you.',
    features: [
      { icon: CalendarRange, text: 'Your timetable' },
      { icon: CalendarCheck2, text: 'Your attendance' },
      { icon: GraduationCap, text: 'Your results' },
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
        <aside data-fixed-colors className="efs-on-dark relative isolate hidden w-[44%] max-w-xl shrink-0 overflow-hidden bg-navy-950 px-12 py-12 text-white lg:flex lg:flex-col">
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
            {/* Phone and tablet: the side panel is hidden, so the tree logo and the name sit here, on every page (owner, 2026-11-13). */}
            <div data-testid="auth-card-brand" className="mb-6 flex items-center gap-2.5 lg:hidden">
              <BrandMark className="size-11" />
              <span className="text-lg font-semibold tracking-tight text-ink-950">
                {BRAND_NAME}{audience === 'family' && <span className="text-ink-500"> · Portal</span>}
              </span>
            </div>
            {back && <div className="mb-5">{back}</div>}
            {/* The page's own icon tile, in the colour of the card that opened it. */}
            {icon && (
              <div
                className={cn(
                  'mb-5 flex size-12 items-center justify-center rounded-full',
                  iconClassName ?? 'bg-brand-50 text-brand-600 ring-1 ring-brand-100',
                )}
              >
                {icon}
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
 * The side panel on the public doors (owner, 2026-11-11): the main page's
 * corridor photo under a dark veil, the tree logo and three clear points --
 * the same look as the main page's top, so the door feels like the same
 * product. Same picture and words in light and dark mode. The photo loads
 * lazily, so a phone (where the panel is hidden) never downloads it.
 */
function IllustratedPanel({ audience, role }: { audience: AuthAudience; role?: PortalKey }) {
  const panel = role ? ROLE_PANELS[role] : PANELS[audience]
  return (
    <aside data-testid="auth-artwork" data-fixed-colors className="efs-on-dark relative isolate hidden w-[44%] max-w-xl shrink-0 overflow-hidden bg-navy-950 px-12 py-12 text-white lg:flex lg:flex-col">
      <div aria-hidden="true" data-illustration="" className="absolute inset-0 -z-20">
        <Photo photo={PHOTOS.schoolCorridor} decorative sizes="44vw" className="size-full object-cover object-[30%_50%]" />
      </div>
      {/* A dark veil, strongest where the words sit, so they always read easily. */}
      <div aria-hidden="true" data-illustration="" className="absolute inset-0 -z-10 bg-linear-to-b from-navy-950/80 via-navy-950/70 to-navy-950/90" />

      <div className="relative flex items-center gap-3">
        <span className="flex size-12 items-center justify-center rounded-2xl bg-white/95 shadow-lg ring-1 ring-white/40">
          <BrandMark className="size-10" />
        </span>
        <span className="text-lg font-semibold tracking-tight">
          {BRAND_NAME}{audience === 'family' && <span className="text-white/70"> · Portal</span>}
        </span>
      </div>

      <div className="relative my-auto max-w-md py-12">
        <h2 className="text-[2.1rem] font-extrabold leading-tight tracking-tight">{panel.headline}</h2>
        <ul className="mt-8 space-y-3">
          {panel.features.map((feature, i) => (
            <li key={feature.text} className="flex items-center gap-3 rounded-2xl bg-white/10 p-3 text-[0.95rem] font-medium text-white ring-1 ring-white/20 backdrop-blur">
              <span className={cn('flex size-10 shrink-0 items-center justify-center rounded-xl text-white shadow-md', POINT_TILES[i % POINT_TILES.length])}>
                <feature.icon className="size-5" aria-hidden="true" />
              </span>
              {feature.text}
            </li>
          ))}
        </ul>
      </div>

      <p className="relative text-sm text-white/75">{panel.note}</p>
    </aside>
  )
}

/** The three points' tiles, in the main page's colours. */
const POINT_TILES = ['bg-brand-600', 'bg-teal-600', 'bg-violet-600'] as const

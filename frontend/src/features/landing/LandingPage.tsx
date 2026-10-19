import {
  ArrowRight,
  BellRing,
  CalendarCheck2,
  CalendarRange,
  ChevronDown,
  ClipboardList,
  FileSpreadsheet,
  GraduationCap,
  IndianRupee,
  LockKeyhole,
  Megaphone,
  ReceiptText,
  ScanLine,
  Smartphone,
  Trophy,
  Users,
  Wallet,
  type LucideIcon,
} from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Button } from '@/components/ui/Button'
import { Menu } from '@/components/ui/Menu'
import { Modal } from '@/components/ui/Modal'
import { BookDemoDialog } from './BookDemoDialog'
import { DashboardPreview } from './DashboardPreview'
import { PORTALS } from './portals'

/** What the product does today -- nothing here is a promise of later. */
const FEATURES: { icon: LucideIcon; title: string; blurb: string; tint: string; glow: string }[] = [
  { icon: FileSpreadsheet, title: 'Admissions', blurb: 'Admit one child, or a whole class from an Excel file, siblings linked to one parent.', tint: 'from-violet-500 to-fuchsia-500', glow: 'hover:shadow-violet-500/20' },
  { icon: CalendarCheck2, title: 'Attendance', blurb: 'Daily registers by section, with absences a parent sees the same day.', tint: 'from-emerald-500 to-teal-500', glow: 'hover:shadow-emerald-500/20' },
  { icon: ReceiptText, title: 'Fees & receipts', blurb: 'Invoices, part payments, receipts and a defaulter list that is always current.', tint: 'from-brand-500 to-sky-500', glow: 'hover:shadow-brand-500/20' },
  { icon: IndianRupee, title: 'Online fee payment', blurb: 'Parents pay by UPI from a link or the portal, straight to your school’s account.', tint: 'from-teal-500 to-cyan-500', glow: 'hover:shadow-teal-500/20' },
  { icon: Trophy, title: 'Results', blurb: 'Marks entry, grades and ranks, released to families only when you publish.', tint: 'from-amber-400 to-orange-500', glow: 'hover:shadow-amber-500/20' },
  { icon: CalendarRange, title: 'Timetable', blurb: 'Each section’s week and each teacher’s, built from your own period timings.', tint: 'from-sky-500 to-indigo-500', glow: 'hover:shadow-sky-500/20' },
  { icon: ScanLine, title: 'Staff attendance & salary', blurb: 'Staff check in with a QR card; salary slips and loans worked out from it.', tint: 'from-pink-500 to-rose-500', glow: 'hover:shadow-pink-500/20' },
  { icon: BellRing, title: 'Parent alerts', blurb: 'Notices and reminders by SMS and WhatsApp, from the office in one place.', tint: 'from-orange-500 to-amber-500', glow: 'hover:shadow-orange-500/20' },
  { icon: ClipboardList, title: 'Reports', blurb: 'Day-end cash, dues, admissions and more, in Excel or printed.', tint: 'from-slate-600 to-slate-800', glow: 'hover:shadow-slate-500/20' },
]

/** The scrolling strip under the hero: what a school gets, at a glance. */
const STRIP = [
  'Bulk admission from Excel', 'UPI fee payments', 'WhatsApp & SMS alerts', 'Report cards', 'QR staff check-in',
  'Salary slips', 'Timetables', 'Day-end cash', 'Parent & student portal', 'Staff ID cards',
]

/** Facts about the product, not claims about customers. */
const FACTS = [
  { value: '9', label: 'parts of school life, in one system' },
  { value: '4', label: 'portals: principal, staff, parent, student' },
  { value: 'UPI', label: 'fees paid straight to the school' },
  { value: 'Any phone', label: 'no app to install' },
]

const HIGHLIGHTS = ['UPI fee payments', 'SMS & WhatsApp alerts', 'Works on any phone', 'Each school’s data kept separate']

const STEPS = [
  { title: 'Book a demo', blurb: 'Tell us about your school, and we get in touch to find a time that suits you.' },
  { title: 'Set up with us', blurb: 'Your classes, sections and fees are set up with you, and your student list brought in from Excel.' },
  { title: 'Go live', blurb: 'Staff sign in to work, and parents and students to follow along on their phones.' },
]

const REASONS: { icon: LucideIcon; title: string; blurb: string }[] = [
  { icon: Wallet, title: 'Made for Indian schools', blurb: 'Rupees, Indian dates and number grouping, UPI, SMS and WhatsApp, and the way Indian offices already work.' },
  { icon: LockKeyhole, title: 'Your data stays yours', blurb: 'Every school’s records are kept apart, and each person sees only what their role allows.' },
  { icon: Smartphone, title: 'Works on any phone', blurb: 'No app to install: the office, teachers and families use it in the browser, on a phone or a computer.' },
  { icon: Users, title: 'Families kept in the loop', blurb: 'Parents see attendance, results, fees and notices for each of their children in one place.' },
]

const FAQ = [
  { q: 'Do parents need to install an app?', a: 'No. Parents and students sign in from any phone’s browser with the email and password the school gives them.' },
  { q: 'Can we bring in our existing student list?', a: 'Yes. Fill in the sample Excel file, upload it, and every problem is shown before anything is saved.' },
  { q: 'Can parents pay fees online?', a: 'Yes, by UPI, through the school’s own Razorpay account, so the money goes straight to the school. Each payment becomes a normal receipt.' },
  { q: 'Who can see what?', a: 'Each school’s data is kept separate. A teacher, an accountant, a parent and a student each see only what their role needs.' },
  { q: 'How do we get started?', a: 'Book a demo. We show you the system with your own classes and fees, and help you set up.' },
]

/**
 * The public first page.
 *
 * <p>A school first: what this is, what it does, how to start. Sign-in is
 * one click from the top bar at any point and has its own section, so
 * existing users are never more than a scroll away. The four portal cards
 * change wording and colour only -- see {@code portals.ts} for why picking
 * the wrong one is harmless.
 */
export function LandingPage() {
  const [demoOpen, setDemoOpen] = useState(false)
  const [comingSoon, setComingSoon] = useState(false)

  return (
    <div className="min-h-dvh bg-white">
      {/* ----------------------------------------------------------- top bar */}
      <header className="sticky top-0 z-30 border-b border-white/10 bg-navy-950/95 text-white backdrop-blur-xl">
        <div className="mx-auto flex h-16 max-w-6xl items-center gap-3 px-4 sm:px-6">
          <Link to="/" className="flex items-center gap-2.5" aria-label="School Management, home">
            <span className="flex size-9 items-center justify-center rounded-full bg-linear-to-br from-brand-500 to-teal-500 text-white shadow-sm">
              <GraduationCap className="size-5" aria-hidden="true" />
            </span>
            <span className="text-base font-semibold tracking-tight">School Management</span>
          </Link>

          <nav aria-label="Sections" className="ml-6 hidden items-center gap-1 text-sm font-medium text-white/70 md:flex">
            <a href="#features" className="rounded-lg px-3 py-2 transition-colors hover:bg-white/10 hover:text-white">Features</a>
            <a href="#how" className="rounded-lg px-3 py-2 transition-colors hover:bg-white/10 hover:text-white">How it works</a>
            <a href="#faq" className="rounded-lg px-3 py-2 transition-colors hover:bg-white/10 hover:text-white">FAQ</a>
          </nav>

          <div className="ml-auto flex items-center gap-2">
            <button
              type="button"
              onClick={() => setDemoOpen(true)}
              className="hidden h-10 items-center rounded-lg px-3 text-sm font-medium text-white/80 transition-colors hover:bg-white/10 hover:text-white sm:inline-flex"
            >
              Book a demo
            </button>
            <Menu
              label="Sign in"
              triggerClassName="inline-flex h-10 items-center gap-1.5 rounded-lg bg-white px-4 text-sm font-semibold text-navy-950 shadow-sm transition-colors hover:bg-teal-50"
              trigger={
                <>
                  Sign in
                  <ChevronDown className="size-4" aria-hidden="true" />
                </>
              }
              items={PORTALS.map((portal) => ({
                kind: 'link' as const,
                label: `${portal.title} sign-in`,
                to: `${portal.door}?as=${portal.key}`,
                icon: <portal.icon className="size-4" />,
              }))}
            />
          </div>
        </div>
      </header>

      {/* -------------------------------------------------------------- hero */}
      <section className="relative isolate overflow-hidden bg-navy-950 text-white">
        {/* Aurora: three soft lights drifting slowly behind everything. */}
        <div className="pointer-events-none absolute -left-32 -top-40 -z-10 size-[34rem] rounded-full bg-brand-600/40 blur-[120px] motion-safe:animate-drift" aria-hidden="true" />
        <div className="pointer-events-none absolute -right-24 top-10 -z-10 size-[30rem] rounded-full bg-teal-500/30 blur-[120px] motion-safe:animate-drift [animation-delay:-6s]" aria-hidden="true" />
        <div className="pointer-events-none absolute bottom-[-12rem] left-1/3 -z-10 size-[30rem] rounded-full bg-violet-600/35 blur-[120px] motion-safe:animate-drift [animation-delay:-12s]" aria-hidden="true" />
        {/* A faint grid, fading out towards the edges. */}
        <div
          className="pointer-events-none absolute inset-0 -z-10 opacity-[0.08] [background-image:linear-gradient(white_1px,transparent_1px),linear-gradient(90deg,white_1px,transparent_1px)] [background-size:56px_56px] [mask-image:radial-gradient(ellipse_at_center,black_30%,transparent_75%)]"
          aria-hidden="true"
        />

        <div className="relative mx-auto grid max-w-6xl items-center gap-12 px-4 py-14 sm:px-6 sm:py-16 lg:grid-cols-[1.05fr_1fr] lg:py-24">
          <div className="min-w-0">
            <span className="inline-flex items-center gap-2 rounded-full bg-white/10 px-3 py-1 text-xs font-medium text-teal-100 ring-1 ring-white/20 backdrop-blur">
              <span className="relative flex size-2" aria-hidden="true">
                <span className="absolute inline-flex size-full rounded-full bg-teal-300 opacity-75 motion-safe:animate-ping" />
                <span className="relative inline-flex size-2 rounded-full bg-teal-300" />
              </span>
              Built for Indian schools
            </span>
            <h1 className="mt-5 text-4xl font-bold leading-[1.08] tracking-tight sm:text-5xl lg:text-[3.6rem]">
              Run your whole school{' '}
              <span className="bg-linear-to-r from-teal-300 via-sky-300 to-violet-300 bg-clip-text text-transparent">
                from one place
              </span>
            </h1>
            <p className="mt-5 max-w-xl text-base text-white/75 sm:text-lg">
              Admissions, attendance, fees, exams and parent messages — one system for the office,
              the staff room and every family.
            </p>

            <div className="mt-8 flex flex-wrap gap-3">
              {/* secondary, not primary with white classes bolted on: cn()
                  joins without resolving conflicts, so primary's text-white
                  survived and the label vanished against the white fill. */}
              <button
                type="button"
                onClick={() => setDemoOpen(true)}
                className="inline-flex min-h-12 items-center gap-2 rounded-xl bg-linear-to-r from-teal-400 to-sky-400 px-6 text-sm font-semibold text-navy-950 shadow-lg shadow-teal-500/30 transition-transform hover:-translate-y-0.5"
              >
                Book a free demo
                <ArrowRight className="size-4" aria-hidden="true" />
              </button>
              <button
                type="button"
                onClick={() => setComingSoon(true)}
                className="inline-flex min-h-12 items-center gap-2 rounded-xl bg-white/10 px-6 text-sm font-medium text-white ring-1 ring-white/25 backdrop-blur transition-colors hover:bg-white/20"
              >
                Try demo school
              </button>
            </div>

            <ul className="mt-8 grid max-w-lg grid-cols-2 gap-x-4 gap-y-2.5 text-sm text-white/80">
              {HIGHLIGHTS.map((h) => (
                <li key={h} className="flex items-center gap-2">
                  <span className="flex size-5 shrink-0 items-center justify-center rounded-full bg-teal-400/20 text-[11px] text-teal-200 ring-1 ring-teal-300/30" aria-hidden="true">✓</span>
                  {h}
                </li>
              ))}
            </ul>
          </div>

          <div className="min-w-0">
            <DashboardPreview />
          </div>
        </div>

        {/* What a school gets, scrolling by; pauses under the pointer. Doubled for a seamless loop. */}
        <div className="relative border-t border-white/10 bg-white/[0.03] py-4 [mask-image:linear-gradient(90deg,transparent,black_10%,black_90%,transparent)]">
          <ul className="flex w-max gap-3 motion-safe:animate-marquee hover:[animation-play-state:paused]">
            {[...STRIP, ...STRIP].map((item, i) => (
              <li
                key={i}
                aria-hidden={i >= STRIP.length ? true : undefined}
                className="flex items-center gap-2 whitespace-nowrap rounded-full bg-white/[0.06] px-4 py-1.5 text-sm text-white/80 ring-1 ring-white/10"
              >
                <span className="size-1.5 rounded-full bg-linear-to-r from-teal-300 to-violet-300" aria-hidden="true" />
                {item}
              </li>
            ))}
          </ul>
        </div>
      </section>

      {/* ----------------------------------------------------------- portals */}
      <section id="portals" className="mx-auto max-w-6xl scroll-mt-20 px-4 py-14 sm:px-6 sm:py-16">
        <div className="mx-auto max-w-2xl text-center">
          <h2 className="text-2xl font-semibold tracking-tight text-ink-900 sm:text-3xl">Sign in to your portal</h2>
          <p className="mt-2 text-ink-600">
            Choose who you are. Everyone signs in with the email and password your school issued.
          </p>
        </div>

        {/* Two per row on a phone, four across from lg. */}
        <ul className="mt-8 grid grid-cols-2 gap-3 sm:gap-4 lg:grid-cols-4">
          {PORTALS.map((portal) => (
            <li key={portal.key}>
              <div className={`flex h-full flex-col rounded-2xl border p-4 transition-all duration-300 hover:-translate-y-1 hover:shadow-xl sm:p-5 ${portal.surface}`}>
                <div className="flex items-center gap-3">
                  <span className={`flex size-10 shrink-0 items-center justify-center rounded-full ${portal.tile}`}>
                    <portal.icon className="size-5" aria-hidden="true" />
                  </span>
                  <h3 className="text-base font-semibold text-ink-900 sm:text-lg">{portal.title}</h3>
                </div>
                <p className="mt-2.5 flex-1 text-xs leading-snug text-ink-600 sm:text-sm">{portal.blurb}</p>
                <Link
                  to={`${portal.door}?as=${portal.key}`}
                  className={`mt-4 inline-flex min-h-10 items-center justify-center gap-1.5 rounded-lg px-3 text-sm font-medium transition-colors ${portal.button}`}
                >
                  Sign in
                  <ArrowRight className="size-3.5" aria-hidden="true" />
                </Link>
              </div>
            </li>
          ))}
        </ul>
      </section>

      {/* ------------------------------------------------------------- facts */}
      <section className="mx-auto max-w-6xl px-4 pb-4 sm:px-6">
        <dl className="grid grid-cols-2 gap-3 rounded-3xl bg-linear-to-br from-navy-950 via-navy-900 to-brand-900 p-6 text-white shadow-xl sm:p-8 lg:grid-cols-4">
          {FACTS.map((fact) => (
            <div key={fact.label} className="rounded-2xl bg-white/[0.04] p-4 ring-1 ring-white/10">
              <dt className="sr-only">{fact.label}</dt>
              <dd>
                <p className="bg-linear-to-r from-teal-300 to-sky-300 bg-clip-text text-2xl font-bold text-transparent sm:text-3xl">{fact.value}</p>
                <p className="mt-1 text-sm text-white/70">{fact.label}</p>
              </dd>
            </div>
          ))}
        </dl>
      </section>

      {/* ---------------------------------------------------------- features */}
      <section id="features" className="scroll-mt-16 bg-canvas">
        <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20">
          <div className="mx-auto max-w-2xl text-center">
            <p className="text-sm font-semibold uppercase tracking-wider text-brand-700">Features</p>
            <h2 className="mt-2 text-2xl font-semibold tracking-tight text-ink-900 sm:text-3xl">Everything your school runs on</h2>
            <p className="mt-3 text-ink-600">From the first admission to the last receipt of the year, in one system everyone shares.</p>
          </div>
          <ul className="mt-10 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {FEATURES.map((feature) => (
              <li key={feature.title} className={`group rounded-2xl border border-ink-200/70 bg-white p-5 shadow-xs transition-all duration-300 hover:-translate-y-1 hover:border-transparent hover:shadow-2xl ${feature.glow}`}>
                <span className={`mb-3 flex size-11 items-center justify-center rounded-xl bg-linear-to-br text-white shadow-md transition-transform duration-300 group-hover:scale-110 group-hover:-rotate-6 ${feature.tint}`}>
                  <feature.icon className="size-5" aria-hidden="true" />
                </span>
                <h3 className="text-base font-semibold text-ink-900">{feature.title}</h3>
                <p className="mt-1.5 text-sm leading-relaxed text-ink-600">{feature.blurb}</p>
              </li>
            ))}
          </ul>
        </div>
      </section>

      {/* ------------------------------------------------------- how it works */}
      <section id="how" className="mx-auto max-w-6xl scroll-mt-16 px-4 py-16 sm:px-6 sm:py-20">
        <div className="mx-auto max-w-2xl text-center">
          <p className="text-sm font-semibold uppercase tracking-wider text-teal-700">How it works</p>
          <h2 className="mt-2 text-2xl font-semibold tracking-tight text-ink-900 sm:text-3xl">Up and running in three steps</h2>
        </div>
        <ol className="mt-10 grid gap-4 md:grid-cols-3">
          {STEPS.map((step, i) => (
            <li key={step.title} className="relative rounded-2xl border border-ink-200/70 bg-white p-6 transition-all duration-300 hover:-translate-y-1 hover:shadow-xl">
              <span className="flex size-11 items-center justify-center rounded-full bg-linear-to-br from-brand-600 to-teal-500 text-base font-semibold text-white shadow-lg shadow-brand-600/30">
                {i + 1}
              </span>
              <h3 className="mt-4 text-lg font-semibold text-ink-900">{step.title}</h3>
              <p className="mt-1.5 text-sm leading-relaxed text-ink-600">{step.blurb}</p>
            </li>
          ))}
        </ol>
      </section>

      {/* -------------------------------------------------------------- why */}
      <section className="bg-linear-to-br from-brand-50 via-white to-teal-50">
        <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20">
          <h2 className="text-center text-2xl font-semibold tracking-tight text-ink-900 sm:text-3xl">Why schools choose it</h2>
          <ul className="mt-10 grid gap-6 sm:grid-cols-2">
            {REASONS.map((reason) => (
              <li key={reason.title} className="flex gap-4">
                <span className="flex size-11 shrink-0 items-center justify-center rounded-full bg-white text-brand-700 shadow-sm ring-1 ring-brand-100">
                  <reason.icon className="size-5" aria-hidden="true" />
                </span>
                <div>
                  <h3 className="text-base font-semibold text-ink-900">{reason.title}</h3>
                  <p className="mt-1 text-sm leading-relaxed text-ink-600">{reason.blurb}</p>
                </div>
              </li>
            ))}
          </ul>
        </div>
      </section>

      {/* -------------------------------------------------------------- FAQ */}
      <section id="faq" className="mx-auto max-w-3xl scroll-mt-16 px-4 py-16 sm:px-6 sm:py-20">
        <h2 className="text-center text-2xl font-semibold tracking-tight text-ink-900 sm:text-3xl">Questions schools ask</h2>
        <div className="mt-8 divide-y divide-ink-200/70 rounded-2xl border border-ink-200/70 bg-white">
          {FAQ.map((item) => (
            <details key={item.q} className="group px-5 py-4 [&_summary::-webkit-details-marker]:hidden">
              <summary className="flex cursor-pointer list-none items-center justify-between gap-4 text-base font-medium text-ink-900">
                {item.q}
                <ChevronDown className="size-5 shrink-0 text-ink-400 transition-transform group-open:rotate-180" aria-hidden="true" />
              </summary>
              <p className="mt-2 text-sm leading-relaxed text-ink-600">{item.a}</p>
            </details>
          ))}
        </div>
      </section>

      {/* ------------------------------------------------------- last word */}
      <section className="px-4 pb-16 sm:px-6">
        <div className="relative mx-auto max-w-6xl overflow-hidden rounded-3xl bg-linear-to-r from-navy-950 via-brand-700 to-teal-600 bg-[length:200%_200%] px-6 py-14 text-center text-white shadow-2xl motion-safe:animate-gradient-pan sm:px-12">
          <div className="pointer-events-none absolute -right-16 -top-16 size-72 rounded-full bg-teal-300/25 blur-3xl" aria-hidden="true" />
          <Megaphone className="mx-auto size-8 text-teal-200" aria-hidden="true" />
          <h2 className="mt-4 text-2xl font-semibold tracking-tight sm:text-3xl">See it with your own school</h2>
          <p className="mx-auto mt-3 max-w-xl text-white/85">
            A short call, your own classes and fees, and every question answered.
          </p>
          <div className="mt-7 flex flex-wrap justify-center gap-3">
            <button
              type="button"
              onClick={() => setDemoOpen(true)}
              className="inline-flex min-h-12 items-center gap-2 rounded-xl bg-white px-6 text-sm font-semibold text-navy-950 shadow-lg transition-transform hover:-translate-y-0.5"
            >
              Book a free demo
            </button>
            <Link
              to="/register"
              className="inline-flex min-h-12 items-center gap-2 rounded-lg bg-white/15 px-5 text-sm font-medium text-white ring-1 ring-white/30 transition-colors hover:bg-white/25"
            >
              Register your school
              <ArrowRight className="size-4" aria-hidden="true" />
            </Link>
          </div>
        </div>
      </section>

      {/* ------------------------------------------------------------ footer */}
      <footer className="mx-auto max-w-6xl px-4 pb-10 sm:px-6">
        <div className="flex flex-col gap-4 border-t border-ink-200/70 pt-8 sm:flex-row sm:items-center sm:justify-between">
          <p className="text-sm text-ink-500">© {new Date().getFullYear()} School Management. Built for Indian schools.</p>
          <nav aria-label="Footer" className="flex flex-wrap gap-x-6 gap-y-2 text-sm">
            {/* Placeholders until there is a page behind each one; a link to
                nowhere is worse than a line of text that is honest about it. */}
            <span className="text-ink-400">Contact</span>
            <span className="text-ink-400">Privacy</span>
            <span className="text-ink-400">Terms</span>
            <Link to="/register" className="font-medium text-brand-700 hover:text-brand-800">
              Register your school
            </Link>
          </nav>
        </div>
      </footer>

      <BookDemoDialog open={demoOpen} onClose={() => setDemoOpen(false)} />

      <Modal
        open={comingSoon}
        onClose={() => setComingSoon(false)}
        title="Demo school is coming soon"
        description="A school you can sign into and click around, with data already in it."
      >
        <p className="text-sm text-ink-700">
          It is not ready yet. Book a demo instead and we will show you the real thing on a call, with your own
          classes and fees set up.
        </p>
        <div className="mt-5 flex justify-end gap-2">
          <Button variant="ghost" onClick={() => setComingSoon(false)}>
            Close
          </Button>
          <Button
            onClick={() => {
              setComingSoon(false)
              setDemoOpen(true)
            }}
          >
            Book a demo
          </Button>
        </div>
      </Modal>
    </div>
  )
}

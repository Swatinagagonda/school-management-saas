import { ArrowRight, Check, ChevronDown, Clock3, FileText, LockKeyhole, Mail, Maximize2, Phone, ShieldCheck, Sparkles } from 'lucide-react'
import { useEffect, useRef, useState, type KeyboardEvent, type ReactNode, type TouchEvent } from 'react'
import { Link } from 'react-router-dom'
import { Menu } from '@/components/ui/Menu'
import { Modal } from '@/components/ui/Modal'
import { ThemeToggle } from '@/components/ui/ThemeToggle'
import { BookDemoDialog } from './BookDemoDialog'
import { BrandLockup, BRAND_NAME } from './brand'
import {
  ABOUT,
  ABOUT_IS_PLACEHOLDER,
  AVAILABILITY_LABEL,
  CONTACT,
  CONTACT_IS_PLACEHOLDER,
  FAQ,
  FEATURE_GROUPS,
  PRIVACY_POINTS,
  SECURITY_FACTS,
  STEPS,
  type Availability,
} from './content'
import { BrowserFrame, PhoneFrame, SampleLabel } from './DeviceFrame'
import { ILLUSTRATIONS, KEY_SHOTS, SHOWCASE, srcSetOf, type Illustration, type Shot } from './media'
import { useCountUp, useReveal, useScrolled, useSeen } from './motion'
import { PORTALS } from './portals'
import { RoleArt } from './RoleArt'
import { SchoolHub } from './SchoolHub'
import { CampusScene } from './CampusScene'

const NAV = [
  { href: '#screens', label: 'Product' },
  { href: '#features', label: 'Features' },
  { href: '#how', label: 'How it works' },
  { href: '#security', label: 'Security' },
  { href: '#about', label: 'About' },
  { href: '#faq', label: 'FAQ' },
]

const STATUS_STYLE: Record<Availability, string> = {
  now: 'bg-emerald-50 text-emerald-800 ring-emerald-200',
  testing: 'bg-amber-50 text-amber-900 ring-amber-300',
  next: 'bg-ink-100 text-ink-700 ring-ink-200',
}

/** The portal doors in the palette: purple, blue, teal and orange, each dark enough for white text (AA). */
const DOOR_STYLE: Record<string, string> = {
  principal: 'from-violet-700 to-purple-800',
  staff: 'from-brand-700 to-navy-800',
  parent: 'from-teal-700 to-teal-900',
  student: 'from-orange-700 to-orange-800',
}

/** The main action, the same everywhere: a clear arrow that moves on hover. */
function DemoButton({ onClick, tone = 'brand', className = '' }: { onClick: () => void; tone?: 'brand' | 'light'; className?: string }) {
  const look = tone === 'light'
    ? 'bg-white text-brand-800 hover:bg-brand-50 shadow-lg shadow-navy-950/20'
    : 'bg-linear-to-r from-brand-700 to-brand-600 text-white shadow-lg shadow-brand-700/30 hover:from-brand-800 hover:to-brand-700'
  return (
    <button
      type="button"
      onClick={onClick}
      className={`group inline-flex min-h-12 items-center justify-center gap-2 rounded-xl px-6 text-base font-semibold transition-all motion-safe:hover:-translate-y-0.5 ${look} ${className}`}
    >
      Book a free demo
      <ArrowRight className="size-5 transition-transform motion-safe:group-hover:translate-x-1" aria-hidden="true" />
    </button>
  )
}

/** The end of each section: the main action again, never more than a glance away. */
function SectionCta({ onClick, note }: { onClick: () => void; note?: string }) {
  return (
    <div className="mt-12 flex flex-col items-center gap-2 text-center">
      <DemoButton onClick={onClick} />
      {note && <p className="text-sm text-ink-600">{note}</p>}
    </div>
  )
}

function SectionHeading({ eyebrow, title, intro, id, tone = 'dark' }: { eyebrow: string; title: string; intro?: string; id: string; tone?: 'dark' | 'light' }) {
  return (
    <div className="mx-auto max-w-2xl text-center">
      <p className={`text-sm font-semibold uppercase tracking-wider ${tone === 'light' ? 'text-teal-200' : 'text-brand-700'}`}>{eyebrow}</p>
      <h2 id={id} className={`mt-2 text-2xl font-bold tracking-tight sm:text-3xl ${tone === 'light' ? 'text-white' : 'text-ink-950'}`}>{title}</h2>
      {intro && <p className={`mt-3 ${tone === 'light' ? 'text-ink-200' : 'text-ink-600'}`}>{intro}</p>}
    </div>
  )
}

function PlaceholderNote({ children }: { children: ReactNode }) {
  return (
    <p className="mt-4 inline-flex items-center gap-2 rounded-lg bg-amber-50 px-3 py-1.5 text-xs font-medium text-amber-900 ring-1 ring-amber-200">
      {children}
    </p>
  )
}

/** An illustration from media.ts: the drawing, or an image if one has been swapped in. */
function Art({ art, className }: { art: Illustration; className?: string }) {
  if (art.src) {
    return <img src={art.src} alt={art.alt} width={art.width} height={art.height} loading="lazy" decoding="async" className={className} data-illustration="" />
  }
  return <art.Draw title={art.alt} className={className} />
}

/**
 * The preview cards on the hero: a ring and a counter that run once, on
 * figures from the Sample School, labelled as such.
 */
function PreviewCards() {
  const [ref, seen] = useSeen<HTMLDivElement>()
  const present = useCountUp(83, seen)
  const collected = useCountUp(206450, seen, 1500)
  const ring = 2 * Math.PI * 26
  return (
    <div ref={ref} role="group" aria-label="Sample figures from the Sample School">
      <div className="absolute -bottom-8 left-0 z-10 w-44 rounded-2xl bg-white p-3 shadow-xl ring-1 ring-ink-900/5 motion-safe:animate-float sm:-left-2 sm:w-52">
        <div className="flex items-center gap-3">
          <svg viewBox="0 0 64 64" className="size-12 shrink-0" aria-hidden="true">
            <circle cx="32" cy="32" r="26" fill="none" stroke="#ccfbf1" strokeWidth="8" />
            <circle
              cx="32" cy="32" r="26" fill="none" stroke="#0f766e" strokeWidth="8" strokeLinecap="round"
              strokeDasharray={ring} strokeDashoffset={ring * (1 - present / 100)} transform="rotate(-90 32 32)"
            />
          </svg>
          <div className="min-w-0">
            <p className="text-xs font-medium text-ink-600">Present today</p>
            <p className="text-2xl font-bold tabular-nums text-ink-950">{present}%</p>
          </div>
        </div>
        <SampleLabel className="mt-2 inline-block" />
      </div>
      <div className="absolute -top-4 right-0 z-10 w-44 rounded-2xl bg-white p-3 shadow-xl ring-1 ring-ink-900/5 motion-safe:animate-float-slow sm:-right-2 sm:w-52">
        <p className="text-xs font-medium text-ink-600">Fees collected this month</p>
        <p className="mt-0.5 text-xl font-bold tabular-nums text-brand-800 sm:text-2xl">₹{collected.toLocaleString('en-IN')}</p>
        <SampleLabel className="mt-2 inline-block" />
      </div>
    </div>
  )
}

/** A small screenshot card that opens the picture full size. */
function ShotCard({ shot, title, onOpen }: { shot: Shot; title: string; onOpen: () => void }) {
  return (
    <li className="min-w-0">
      <button
        type="button"
        onClick={onOpen}
        className="group flex h-full w-full flex-col overflow-hidden rounded-2xl bg-white text-left shadow-md ring-1 ring-ink-900/10 transition-all hover:shadow-xl motion-safe:hover:-translate-y-1.5"
      >
        <span className="relative block aspect-[4/3] overflow-hidden bg-ink-100">
          <img
            src={shot.src}
            srcSet={srcSetOf(shot)}
            sizes="(min-width: 640px) 320px, 92vw"
            alt={shot.alt}
            width={shot.width}
            height={shot.height}
            loading="lazy"
            decoding="async"
            className={`absolute inset-0 size-full object-cover transition-transform duration-500 motion-safe:group-hover:scale-[1.03] ${shot.phone ? 'object-top' : 'object-left-top'}`}
          />
          <span className="absolute right-2 top-2 rounded-full bg-white/95 p-1.5 text-ink-700 shadow-sm" aria-hidden="true">
            <Maximize2 className="size-4" />
          </span>
        </span>
        <span className="flex flex-1 flex-col gap-1.5 p-4">
          <span className="flex flex-wrap items-center justify-between gap-2">
            <span className="font-semibold text-ink-950">{title}</span>
            <SampleLabel />
          </span>
          <span className="text-sm text-ink-600">{shot.caption}</span>
          <span className="sr-only">Opens a larger picture</span>
        </span>
      </button>
    </li>
  )
}

/** Principal, Teacher, Parent: one tab at a time. Arrow keys move between tabs; a swipe does on a phone. */
function Showcase() {
  const [active, setActive] = useState(0)
  const tabs = useRef<(HTMLButtonElement | null)[]>([])
  const touchX = useRef<number | null>(null)
  const go = (i: number, focus = false) => {
    const next = (i + SHOWCASE.length) % SHOWCASE.length
    setActive(next)
    if (focus) tabs.current[next]?.focus()
  }
  const onKey = (e: KeyboardEvent) => {
    if (e.key === 'ArrowRight') { e.preventDefault(); go(active + 1, true) }
    if (e.key === 'ArrowLeft') { e.preventDefault(); go(active - 1, true) }
    if (e.key === 'Home') { e.preventDefault(); go(0, true) }
    if (e.key === 'End') { e.preventDefault(); go(SHOWCASE.length - 1, true) }
  }
  const onTouchEnd = (e: TouchEvent) => {
    if (touchX.current === null) return
    const dx = (e.changedTouches[0]?.clientX ?? touchX.current) - touchX.current
    if (Math.abs(dx) > 50) go(active + (dx < 0 ? 1 : -1))
    touchX.current = null
  }
  const item = SHOWCASE[active]!

  return (
    <div>
      <div role="tablist" aria-label="Who uses it" className="mx-auto flex w-fit max-w-full gap-1 rounded-2xl bg-white p-1.5 shadow-sm ring-1 ring-ink-200" onKeyDown={onKey}>
        {SHOWCASE.map((tab, i) => (
          <button
            key={tab.key}
            ref={(el) => { tabs.current[i] = el }}
            role="tab"
            type="button"
            id={`tab-${tab.key}`}
            aria-selected={i === active}
            aria-controls={`panel-${tab.key}`}
            tabIndex={i === active ? 0 : -1}
            onClick={() => go(i)}
            className={`min-h-11 rounded-xl px-4 text-sm font-semibold transition-colors sm:px-6 ${i === active ? 'bg-brand-700 text-white shadow' : 'text-ink-700 hover:bg-ink-100'}`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      <div
        role="tabpanel"
        id={`panel-${item.key}`}
        aria-labelledby={`tab-${item.key}`}
        tabIndex={0}
        onTouchStart={(e) => { touchX.current = e.touches[0]?.clientX ?? null }}
        onTouchEnd={onTouchEnd}
        className="mt-8 grid items-center gap-8 rounded-3xl bg-white p-5 shadow-sm ring-1 ring-ink-200/70 sm:p-8 lg:grid-cols-[1fr_1.1fr]"
      >
        <div key={item.key} className="motion-safe:animate-rise-in">
          <h3 className="text-xl font-bold text-ink-950 sm:text-2xl">{item.heading}</h3>
          <ul className="mt-4 space-y-3">
            {item.points.map((point) => (
              <li key={point} className="flex gap-3 text-ink-700">
                <span className="mt-0.5 flex size-6 shrink-0 items-center justify-center rounded-full bg-teal-50 text-teal-700" aria-hidden="true">
                  <Check className="size-4" />
                </span>
                {point}
              </li>
            ))}
          </ul>
          <p className="mt-5 text-xs text-ink-600 lg:hidden">Swipe across the picture, or use the tabs above, to see the others.</p>
        </div>
        <div key={`${item.key}-shot`} className="motion-safe:animate-fade-in">
          {item.shot.phone ? <PhoneFrame shot={item.shot} /> : <BrowserFrame shot={item.shot} />}
        </div>
      </div>
    </div>
  )
}

/**
 * The public homepage.
 *
 * <p>Only true claims: what is available is in the app today; what is in
 * testing or planned says so (content.ts). Screenshots are of the made-up
 * Sample School and say "Sample data" (media.ts). No testimonials, customer
 * logos, user counts or awards, because there are none to show.
 *
 * <p>Motion is light and optional: CSS, or a few lines in motion.ts; it runs
 * once or slowly, and stops under prefers-reduced-motion. Nothing waits for
 * an animation before it can be read.
 */
export function LandingPage() {
  const [demoOpen, setDemoOpen] = useState(false)
  const [demoSchoolOpen, setDemoSchoolOpen] = useState(false)
  const [enlarged, setEnlarged] = useState<(typeof KEY_SHOTS)[number] | null>(null)
  const openDemo = () => setDemoOpen(true)
  const scrolled = useScrolled()
  useReveal()

  // The phone's sticky "Book a demo" shows once the hero's own buttons have scrolled away.
  const heroCta = useRef<HTMLDivElement>(null)
  const [showStickyCta, setShowStickyCta] = useState(false)
  useEffect(() => {
    const el = heroCta.current
    if (!el || typeof IntersectionObserver === 'undefined') return
    const observer = new IntersectionObserver(([entry]) => setShowStickyCta(!entry?.isIntersecting))
    observer.observe(el)
    return () => observer.disconnect()
  }, [])

  return (
    <div className="min-h-dvh bg-white pb-20 text-ink-900 sm:pb-0">
      <a
        href="#main"
        className="sr-only z-50 rounded-lg bg-white px-4 py-2 text-sm font-semibold text-brand-800 shadow-lg ring-2 ring-brand-600 focus:not-sr-only focus:fixed focus:left-3 focus:top-3"
      >
        Skip to content
      </a>

      {/* ------------------------------------------------------------ top bar */}
      <header className={`sticky top-0 z-30 border-b bg-white/90 backdrop-blur-xl transition-shadow duration-300 ${scrolled ? 'border-ink-200 shadow-md shadow-navy-950/5' : 'border-transparent'}`}>
        <div className="mx-auto flex h-16 max-w-6xl items-center gap-3 px-4 sm:px-6">
          <Link to="/" aria-label={`${BRAND_NAME}, home`} className="shrink-0 rounded-lg">
            <BrandLockup />
          </Link>
          <nav aria-label="Sections" className="ml-4 hidden items-center gap-0.5 text-sm font-medium text-ink-700 lg:flex">
            {NAV.map((item) => (
              <a key={item.href} href={item.href} className="rounded-lg px-3 py-2 transition-colors hover:bg-ink-100 hover:text-ink-950">
                {item.label}
              </a>
            ))}
          </nav>
          <div className="ml-auto flex items-center gap-1 sm:gap-2">
            <ThemeToggle />
            <button
              type="button"
              onClick={openDemo}
              className="hidden min-h-11 items-center rounded-lg px-3 text-sm font-semibold text-brand-800 transition-colors hover:bg-brand-50 sm:inline-flex"
            >
              Book a free demo
            </button>
            <Menu
              label="Sign in"
              triggerClassName="inline-flex min-h-11 items-center gap-1.5 rounded-lg bg-navy-900 px-4 text-sm font-semibold text-white shadow-sm transition-colors hover:bg-navy-800"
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

      <main id="main" tabIndex={-1} className="outline-none">
        {/* -------------------------------------------------------------- hero */}
        <section aria-labelledby="hero-title" className="relative isolate overflow-hidden bg-linear-to-br from-brand-50 via-white to-teal-50">
          <div aria-hidden="true" className="pointer-events-none absolute -left-24 -top-24 -z-10 size-80 rounded-full bg-brand-200/50 blur-3xl" />
          <div aria-hidden="true" className="pointer-events-none absolute -right-20 top-40 -z-10 size-72 rounded-full bg-teal-200/50 blur-3xl" />
          <div aria-hidden="true" className="pointer-events-none absolute bottom-0 left-1/3 -z-10 size-64 rounded-full bg-violet-200/40 blur-3xl" />

          <div className="relative mx-auto grid max-w-6xl items-center gap-16 px-4 pb-20 pt-10 sm:px-6 sm:pt-14 lg:grid-cols-[1.12fr_1fr] lg:gap-10 lg:pb-24 lg:pt-20">
            <div className="min-w-0">
              <p className="inline-flex items-center gap-2 rounded-full bg-white px-3 py-1.5 text-xs font-semibold text-navy-900 shadow-sm ring-1 ring-brand-100">
                <span className="relative flex size-2.5" aria-hidden="true">
                  <span className="absolute inline-flex size-full rounded-full bg-orange-400 opacity-75 motion-safe:animate-ping" />
                  <span className="relative inline-flex size-2.5 rounded-full bg-orange-500" />
                </span>
                Made for Indian schools
              </p>
              <h1 id="hero-title" className="mt-5 text-[2.6rem] font-extrabold leading-[1.04] tracking-tight text-navy-950 sm:text-6xl lg:text-[3.7rem]">
                Less paperwork.{' '}
                <span className="efs-headline-gradient bg-linear-to-r from-brand-700 via-brand-600 to-teal-700 bg-clip-text text-transparent">More teaching.</span>
              </h1>
              <p className="mt-5 max-w-xl text-lg leading-relaxed text-ink-700">
                Run your whole school from one simple place: admissions, attendance, fees, exams and parent messages,
                made for Indian schools. Set up with you.
              </p>
              <div ref={heroCta} className="mt-8 flex flex-wrap gap-3">
                <DemoButton onClick={openDemo} />
                <button
                  type="button"
                  onClick={() => setDemoSchoolOpen(true)}
                  className="inline-flex min-h-12 items-center gap-2 rounded-xl bg-white px-6 text-base font-semibold text-navy-900 shadow-sm ring-1 ring-ink-300 transition-all hover:bg-ink-50 motion-safe:hover:-translate-y-0.5"
                >
                  <Sparkles className="size-4 text-violet-700" aria-hidden="true" />
                  Try demo school
                </button>
              </div>
              <ul className="mt-9 grid max-w-xl gap-3 sm:grid-cols-3">
                {[
                  ['One system', 'for the office, the staff room and every family'],
                  ['Nothing to install', 'it works in any phone’s browser'],
                  ['Each school apart', 'its data separated by the database itself'],
                ].map(([strong, rest]) => (
                  <li key={strong} className="rounded-2xl bg-white/85 p-3.5 text-sm text-ink-700 shadow-sm ring-1 ring-ink-200/70">
                    <span className="block font-bold text-navy-950">{strong}</span>
                    {rest}
                  </li>
                ))}
              </ul>
            </div>

            <div className="relative min-w-0 px-2 pt-6 sm:px-6">
              {/* An original campus drawn in code, in the style the owner chose (2026-11-07). */}
              <CampusScene className="block h-auto w-full" />
              <PreviewCards />
            </div>
          </div>
        </section>

        {/* ------------------------------------------- everything in one place */}
        <SchoolHub />

        {/* ------------------------------------------------------- key screens */}
        <section id="screens" aria-labelledby="screens-title" className="scroll-mt-20">
          <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20" data-reveal>
            <SectionHeading
              id="screens-title"
              eyebrow="Product"
              title="The real app, not a mock-up"
              intro="Captured from the app itself, using a made-up Sample School: the names and figures are invented. Open any card to see it full size."
            />
            <ul className="mx-auto mt-10 grid max-w-5xl gap-5 sm:grid-cols-3">
              {KEY_SHOTS.map((shot) => (
                <ShotCard key={shot.key} shot={shot} title={shot.title} onOpen={() => setEnlarged(shot)} />
              ))}
            </ul>
            <SectionCta onClick={openDemo} note="See it with classes and fees like yours." />
          </div>
        </section>

        {/* ---------------------------------------------------------- showcase */}
        <section aria-labelledby="showcase-title" className="bg-linear-to-b from-ink-50 to-brand-50/60">
          <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20" data-reveal>
            <SectionHeading id="showcase-title" eyebrow="For everyone at school" title="One system, three points of view" />
            <div className="mt-10">
              <Showcase />
            </div>
            <SectionCta onClick={openDemo} />
          </div>
        </section>

        {/* ----------------------------------------------------------- sign in */}
        <section id="sign-in" aria-labelledby="sign-in-title" className="scroll-mt-20">
          <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6" data-reveal>
            <SectionHeading id="sign-in-title" eyebrow="Already with us?" title="Sign in to your portal" intro="Use the email and password your school gave you." />
            <ul className="mt-10 grid grid-cols-2 gap-3 sm:gap-5 lg:grid-cols-4">
              {PORTALS.map((portal) => (
                <li key={portal.key}>
                  <Link
                    to={`${portal.door}?as=${portal.key}`}
                    aria-label={`Sign in as ${portal.title}`}
                    aria-describedby={`door-${portal.key}`}
                    className={`group relative flex h-full min-h-44 flex-col overflow-hidden rounded-3xl bg-linear-to-br p-5 text-white shadow-lg transition-all hover:shadow-2xl motion-safe:hover:-translate-y-1.5 sm:p-6 ${DOOR_STYLE[portal.key]}`}
                  >
                    {/* That portal's own small drawing, faint in the corner (2026-11-07). */}
                    <RoleArt role={portal.key} className="pointer-events-none absolute -bottom-3 -right-4 w-32 opacity-25 brightness-0 invert transition-transform motion-safe:group-hover:-translate-y-1 sm:w-36" />
                    <span className="flex size-12 items-center justify-center rounded-2xl bg-white/15">
                      <portal.icon className="size-6" aria-hidden="true" />
                    </span>
                    <span className="mt-4 text-lg font-bold sm:text-xl">{portal.title}</span>
                    <span id={`door-${portal.key}`} className="mt-1 flex-1 text-sm leading-snug text-white/90">{portal.blurb}</span>
                    <span className="mt-4 inline-flex items-center gap-1.5 text-sm font-semibold">
                      Sign in
                      <ArrowRight className="size-4 transition-transform motion-safe:group-hover:translate-x-1" aria-hidden="true" />
                    </span>
                  </Link>
                </li>
              ))}
            </ul>
            <SectionCta onClick={openDemo} note={`New to ${BRAND_NAME}?`} />
          </div>
        </section>

        {/* ---------------------------------------------------------- features */}
        <section id="features" aria-labelledby="features-title" data-fixed-colors className="scroll-mt-16 bg-linear-to-br from-navy-950 via-navy-900 to-brand-900 text-white">
          <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20" data-reveal>
            <SectionHeading
              id="features-title"
              tone="light"
              eyebrow="Features"
              title="Everything a school runs on"
              intro="What is ready today, what is being tested, and what comes next, marked plainly."
            />
            <ul className="mt-6 flex flex-wrap justify-center gap-2" aria-label="What the labels mean">
              {(['now', 'testing', 'next'] as const).map((status) => (
                <li key={status} className={`rounded-full px-3 py-1 text-xs font-semibold ring-1 ${STATUS_STYLE[status]}`}>
                  {AVAILABILITY_LABEL[status]}
                </li>
              ))}
            </ul>
            <div className="mt-10 grid gap-5 md:grid-cols-2">
              {FEATURE_GROUPS.map((group) => (
                <section
                  key={group.key}
                  aria-labelledby={`group-${group.key}`}
                  className="rounded-3xl bg-white p-5 text-ink-900 shadow-lg transition-all hover:shadow-2xl motion-safe:hover:-translate-y-1 sm:p-6"
                >
                  <h3 id={`group-${group.key}`} className="flex items-center gap-3 text-lg font-bold text-ink-950">
                    <span className={`flex size-11 shrink-0 items-center justify-center rounded-2xl text-white shadow-md ${group.tint}`}>
                      <group.icon className="size-5" aria-hidden="true" />
                    </span>
                    {group.title}
                  </h3>
                  <ul className="mt-4 divide-y divide-ink-100">
                    {group.features.map((feature) => (
                      <li key={feature.title} className="py-3">
                        <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
                          <span className="font-semibold text-ink-950">{feature.title}</span>
                          {feature.status !== 'now' && (
                            <span className={`rounded-full px-2 py-0.5 text-[11px] font-semibold ring-1 ${STATUS_STYLE[feature.status]}`}>
                              {AVAILABILITY_LABEL[feature.status]}
                            </span>
                          )}
                        </div>
                        <p className="mt-0.5 text-sm leading-relaxed text-ink-600">{feature.blurb}</p>
                      </li>
                    ))}
                  </ul>
                </section>
              ))}
            </div>
            <p className="mt-6 text-center text-sm text-ink-200">Items without a label are available now.</p>
            <div className="mt-12 flex justify-center">
              <DemoButton onClick={openDemo} tone="light" />
            </div>
          </div>
        </section>

        {/* ------------------------------------------------------- how it works */}
        <section id="how" aria-labelledby="how-title" className="scroll-mt-16">
          <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20" data-reveal>
            <SectionHeading id="how-title" eyebrow="How it works" title="From demo to your first day" intro="Set up with you, not left to you." />
            <div className="mt-10 grid items-center gap-10 lg:grid-cols-[1fr_1.3fr]">
              <Art art={ILLUSTRATIONS.office} className="mx-auto block h-auto w-full max-w-md" />
              <ol className="grid gap-4 sm:grid-cols-2">
                {STEPS.map((step, i) => (
                  <li key={step.title} className="rounded-2xl border border-ink-200/80 bg-white p-5 transition-all hover:shadow-lg motion-safe:hover:-translate-y-1">
                    <span className={`flex size-10 items-center justify-center rounded-full text-base font-bold text-white ${['bg-brand-700', 'bg-teal-700', 'bg-orange-700', 'bg-violet-700'][i]}`} aria-hidden="true">
                      {i + 1}
                    </span>
                    <h3 className="mt-3 text-lg font-bold text-ink-950">
                      <span className="sr-only">Step {i + 1}: </span>
                      {step.title}
                    </h3>
                    <p className="mt-1 text-sm leading-relaxed text-ink-600">{step.blurb}</p>
                  </li>
                ))}
              </ol>
            </div>
            <SectionCta onClick={openDemo} />
          </div>
        </section>

        {/* ---------------------------------------------------------- security */}
        <section id="security" aria-labelledby="security-title" data-fixed-colors className="scroll-mt-16 bg-linear-to-br from-teal-900 via-navy-900 to-navy-950 text-white">
          <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20" data-reveal>
            <SectionHeading
              id="security-title"
              tone="light"
              eyebrow="Security"
              title="Built to keep children’s records safe"
              intro="What is in place today. We list nothing we have not built and tested."
            />
            <ul className="mt-10 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {SECURITY_FACTS.map((fact) => (
                <li key={fact.title} className="rounded-2xl bg-white/[0.07] p-5 ring-1 ring-white/15 transition-colors hover:bg-white/[0.11]">
                  <h3 className="flex items-center gap-2 font-semibold">
                    <ShieldCheck className="size-5 shrink-0 text-teal-200" aria-hidden="true" />
                    {fact.title}
                  </h3>
                  <p className="mt-2 text-sm leading-relaxed text-ink-200">{fact.blurb}</p>
                </li>
              ))}
            </ul>
            <div className="mt-12 flex justify-center">
              <DemoButton onClick={openDemo} tone="light" />
            </div>
          </div>
        </section>

        {/* ----------------------------------------------------------- privacy */}
        <section id="privacy" aria-labelledby="privacy-title" className="scroll-mt-16 bg-linear-to-br from-violet-50 via-white to-orange-50">
          <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20" data-reveal>
            <div className="grid items-center gap-10 lg:grid-cols-2">
              <div>
                <p className="text-sm font-semibold uppercase tracking-wider text-violet-700">Privacy</p>
                <h2 id="privacy-title" className="mt-2 text-2xl font-bold tracking-tight text-ink-950 sm:text-3xl">Children’s data, handled with care</h2>
                <ul className="mt-6 space-y-3">
                  {PRIVACY_POINTS.map((point) => (
                    <li key={point} className="flex gap-3 text-sm leading-relaxed text-ink-800">
                      <Check className="mt-0.5 size-4 shrink-0 text-teal-700" aria-hidden="true" />
                      {point}
                    </li>
                  ))}
                </ul>
                <p className="mt-6 text-sm text-ink-600">
                  Read the full privacy notice and terms. Both are drafts, to be reviewed by a lawyer before launch.
                </p>
                <div className="mt-4 flex flex-wrap gap-3">
                  <Link to="/privacy" className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-violet-700 px-5 text-sm font-semibold text-white hover:bg-violet-800">
                    <LockKeyhole className="size-4" aria-hidden="true" />
                    Privacy notice
                  </Link>
                  <Link to="/terms" className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-white px-5 text-sm font-semibold text-ink-900 ring-1 ring-ink-300 hover:bg-ink-50">
                    <FileText className="size-4" aria-hidden="true" />
                    Terms of use
                  </Link>
                </div>
              </div>
              <Art art={ILLUSTRATIONS.parent} className="mx-auto block h-auto w-full max-w-md" />
            </div>
            <SectionCta onClick={openDemo} />
          </div>
        </section>

        {/* ------------------------------------------------------------- about */}
        <section id="about" aria-labelledby="about-title" className="scroll-mt-16">
          <div className="mx-auto max-w-3xl px-4 py-16 text-center sm:px-6 sm:py-20" data-reveal>
            <p className="text-sm font-semibold uppercase tracking-wider text-brand-700">About us</p>
            <h2 id="about-title" className="mt-2 text-2xl font-bold tracking-tight text-ink-950 sm:text-3xl">{ABOUT.heading}</h2>
            {ABOUT_IS_PLACEHOLDER && <PlaceholderNote>Placeholder text, to be replaced with our own story</PlaceholderNote>}
            <div className="mt-6 space-y-4 text-left text-base leading-relaxed text-ink-700 sm:text-center">
              {ABOUT.paragraphs.map((p) => (
                <p key={p}>{p}</p>
              ))}
            </div>
            <SectionCta onClick={openDemo} />
          </div>
        </section>

        {/* --------------------------------------------------------------- FAQ */}
        <section id="faq" aria-labelledby="faq-title" className="scroll-mt-16 bg-ink-50">
          <div className="mx-auto max-w-3xl px-4 py-16 sm:px-6 sm:py-20" data-reveal>
            <SectionHeading id="faq-title" eyebrow="FAQ" title="Questions schools ask" />
            <div className="mt-8 divide-y divide-ink-200/80 rounded-2xl border border-ink-200/80 bg-white">
              {FAQ.map((item) => (
                <details key={item.q} className="group px-5 py-4 [&_summary::-webkit-details-marker]:hidden">
                  <summary className="flex min-h-8 cursor-pointer list-none items-center justify-between gap-4 rounded text-base font-semibold text-ink-950">
                    {item.q}
                    <ChevronDown className="size-5 shrink-0 text-ink-500 transition-transform group-open:rotate-180" aria-hidden="true" />
                  </summary>
                  <p className="mt-2 text-sm leading-relaxed text-ink-700">{item.a}</p>
                </details>
              ))}
            </div>
            <SectionCta onClick={openDemo} note="Still have a question? Ask us on the demo call." />
          </div>
        </section>

        {/* ----------------------------------------------------------- contact */}
        <section id="contact" aria-labelledby="contact-title" className="scroll-mt-16 px-4 py-16 sm:px-6">
          <div data-fixed-colors className="relative isolate mx-auto grid max-w-6xl gap-8 overflow-hidden rounded-3xl bg-linear-to-br from-brand-700 via-brand-800 to-navy-900 px-6 py-12 text-white shadow-2xl sm:px-10 lg:grid-cols-[1.3fr_1fr] lg:items-center" data-reveal>
            <div aria-hidden="true" className="pointer-events-none absolute -right-16 -top-16 -z-10 size-64 rounded-full bg-teal-400/30 blur-3xl" />
            <div>
              <h2 id="contact-title" className="text-2xl font-bold tracking-tight sm:text-3xl">Less paperwork starts with one call</h2>
              <p className="mt-3 max-w-xl text-brand-100">
                Book a free demo and we will call to find a time. Or write to us with any question.
              </p>
              <div className="mt-7 flex flex-wrap gap-3">
                <DemoButton onClick={openDemo} tone="light" />
                <Link
                  to="/register"
                  className="inline-flex min-h-12 items-center gap-2 rounded-xl px-5 text-base font-semibold text-white ring-1 ring-white/60 hover:bg-white/10"
                >
                  Register your school
                </Link>
              </div>
            </div>
            <div className="rounded-2xl bg-white/10 p-5 ring-1 ring-white/20">
              {CONTACT_IS_PLACEHOLDER && (
                <p className="mb-3 inline-flex rounded-md bg-amber-100 px-2 py-0.5 text-xs font-semibold text-amber-900">
                  Placeholder details, to be replaced
                </p>
              )}
              <address className="space-y-3 text-sm not-italic">
                <p className="flex items-center gap-3">
                  <Mail className="size-4 shrink-0 text-brand-200" aria-hidden="true" />
                  <a href={`mailto:${CONTACT.email}`} className="font-medium underline-offset-4 hover:underline">{CONTACT.email}</a>
                </p>
                <p className="flex items-center gap-3">
                  <Phone className="size-4 shrink-0 text-brand-200" aria-hidden="true" />
                  <span>{CONTACT.phone}</span>
                </p>
                <p className="flex items-center gap-3">
                  <Clock3 className="size-4 shrink-0 text-brand-200" aria-hidden="true" />
                  <span>{CONTACT.hours}</span>
                </p>
              </address>
            </div>
          </div>
        </section>
      </main>

      {/* ------------------------------------------------------------- footer */}
      <footer className="border-t border-ink-200/70 bg-white">
        <div className="mx-auto grid max-w-6xl gap-8 px-4 py-10 sm:px-6 md:grid-cols-[1.4fr_1fr_1fr]">
          <div>
            <BrandLockup />
            <p className="mt-3 max-w-sm text-sm text-ink-600">School management for Indian schools.</p>
            <p className="mt-4 text-xs text-ink-600">
              Screenshots show a made-up Sample School. Illustrations are original drawings made for {BRAND_NAME}.
            </p>
          </div>
          <nav aria-label="Footer" className="text-sm">
            <p className="font-semibold text-ink-950">Product</p>
            <ul className="mt-3 space-y-2 text-ink-700">
              <li><a href="#features" className="hover:text-ink-950">Features</a></li>
              <li><a href="#security" className="hover:text-ink-950">Security</a></li>
              <li><a href="#faq" className="hover:text-ink-950">FAQ</a></li>
              <li><Link to="/register" className="hover:text-ink-950">Register your school</Link></li>
            </ul>
          </nav>
          <nav aria-label="Legal and contact" className="text-sm">
            <p className="font-semibold text-ink-950">Company</p>
            <ul className="mt-3 space-y-2 text-ink-700">
              <li><a href="#about" className="hover:text-ink-950">About us</a></li>
              <li><a href="#contact" className="hover:text-ink-950">Contact</a></li>
              <li><Link to="/privacy" className="hover:text-ink-950">Privacy notice (draft)</Link></li>
              <li><Link to="/terms" className="hover:text-ink-950">Terms of use (draft)</Link></li>
            </ul>
          </nav>
        </div>
        <div className="relative border-t border-ink-200/70 py-5 text-center text-xs text-ink-600">
          <p>© {new Date().getFullYear()} {BRAND_NAME}</p>
          {/* The platform operator's door (owner, 2026-11-07): a lock only, no words. */}
          <Link to="/platform/sign-in" aria-label="Platform sign-in" title="Platform sign-in"
            className="absolute bottom-4 right-4 rounded-md p-1.5 text-ink-300 hover:bg-ink-100 hover:text-ink-600 sm:right-6">
            <LockKeyhole className="size-3.5" aria-hidden="true" />
          </Link>
        </div>
      </footer>

      {/* Phone only: the main action stays one tap away once the hero's buttons have scrolled off. */}
      <div
        className={`fixed inset-x-0 bottom-0 z-40 border-t border-ink-200 bg-white/95 p-3 backdrop-blur transition-transform duration-300 sm:hidden ${showStickyCta ? 'translate-y-0' : 'pointer-events-none translate-y-full'}`}
        aria-hidden={!showStickyCta}
        data-testid="sticky-demo"
      >
        <button
          type="button"
          onClick={openDemo}
          tabIndex={showStickyCta ? 0 : -1}
          className="flex min-h-12 w-full items-center justify-center gap-2 rounded-xl bg-linear-to-r from-brand-700 to-brand-600 text-base font-semibold text-white shadow-lg shadow-brand-700/30"
        >
          Book a demo
          <ArrowRight className="size-5" aria-hidden="true" />
        </button>
      </div>

      <BookDemoDialog open={demoOpen} onClose={() => setDemoOpen(false)} />

      <Modal
        open={demoSchoolOpen}
        onClose={() => setDemoSchoolOpen(false)}
        title="The demo school is being prepared"
        description="A school you can sign into and click around, with sample data in it."
      >
        <p className="text-sm text-ink-700">
          It is not open yet. Until it is, see the real screens below, or book a free demo and we will show you the
          app on a call with classes and fees like yours.
        </p>
        <div className="mt-5 flex flex-wrap justify-end gap-2">
          <a
            href="#screens"
            onClick={() => setDemoSchoolOpen(false)}
            className="inline-flex min-h-11 items-center rounded-lg px-4 text-sm font-semibold text-brand-800 hover:bg-brand-50"
          >
            See the screens
          </a>
          <button
            type="button"
            onClick={() => {
              setDemoSchoolOpen(false)
              setDemoOpen(true)
            }}
            className="inline-flex min-h-11 items-center gap-2 rounded-lg bg-brand-700 px-4 text-sm font-semibold text-white hover:bg-brand-800"
          >
            Book a free demo
          </button>
        </div>
      </Modal>

      <Modal open={enlarged !== null} onClose={() => setEnlarged(null)} title={enlarged?.title ?? 'Screenshot'} size="md">
        {enlarged && (
          <figure>
            <img
              src={enlarged.src}
              alt={enlarged.alt}
              width={enlarged.width}
              height={enlarged.height}
              className={`mx-auto h-auto rounded-lg ring-1 ring-ink-200 ${enlarged.phone ? 'max-h-[70vh] w-auto' : 'w-full'}`}
            />
            <figcaption className="mt-3 flex flex-wrap items-center gap-2 text-sm text-ink-600">
              <SampleLabel />
              {enlarged.caption}
            </figcaption>
          </figure>
        )}
      </Modal>
    </div>
  )
}

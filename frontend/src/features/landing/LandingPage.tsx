import { ArrowRight, Check, ChevronDown, Clock3, FileText, Handshake, IndianRupee, LockKeyhole, Mail, Maximize2, Menu as MenuIcon, Phone, ShieldCheck, Sparkles, UsersRound, X } from 'lucide-react'
import { useEffect, useRef, useState, type KeyboardEvent, type TouchEvent } from 'react'
import { Link } from 'react-router-dom'
import { Menu } from '@/components/ui/Menu'
import { Modal } from '@/components/ui/Modal'
import { ThemeToggle } from '@/components/ui/ThemeToggle'
import { BookDemoDialog } from './BookDemoDialog'
import { DemoEntryStatus, DemoSchoolDialog } from './DemoSchoolDialog'
import { DEMO_CHOICES, useDemoEntry } from './demoEntry'
import { DemoVideo } from './DemoVideo'
import { WhatsAppButton } from './WhatsAppButton'
import { BrandLockup, BRAND_NAME } from './brand'
import {
  ABOUT,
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
import { BrowserFrame, PhoneFrame } from './DeviceFrame'
import { SHOWCASE, srcSetOf, TOUR } from './media'

type TourItem = (typeof TOUR)[number]
import { rise, useReveal, useScrolled } from './motion'
import { PORTALS } from './portals'
import { SectionHeading } from './SectionHeading'
import { FeatureCards, PlansSection, WhoItsFor, WhyChooseUs } from './Sections'
import { Photo } from './Photo'
import { PHOTOS } from './photos'

/**
 * The top menu (owner, 2026-11-09): Features, How it works, Plans, About,
 * Contact, in the page's own order.
 */
const NAV = [
  { href: '#features', label: 'Features' },
  { href: '#how', label: 'How it works' },
  { href: '#plans', label: 'Plans' },
  { href: '#about', label: 'About' },
  { href: '#contact', label: 'Contact' },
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
function DemoButton({ onClick, tone = 'brand', className = '' }: { onClick: () => void; tone?: 'brand' | 'light' | 'outline' | 'glass'; className?: string }) {
  const look = tone === 'light'
    ? 'bg-white text-brand-800 hover:bg-brand-50 shadow-lg shadow-navy-950/20'
    : tone === 'outline'
      ? 'bg-white text-navy-900 ring-1 ring-ink-300 shadow-sm hover:bg-ink-50'
      : tone === 'glass'
        ? 'bg-white/10 text-white ring-1 ring-white/40 backdrop-blur hover:bg-white/20'
        : 'efs-btn-main text-white'
  return (
    <button
      type="button"
      onClick={onClick}
      className={`group inline-flex min-h-12 items-center justify-center gap-2 rounded-xl px-6 text-base font-semibold ${tone === 'brand' ? '' : 'efs-btn-lift'} ${look} ${className}`}
    >
      Book a consultation
      <ArrowRight className="efs-arrow size-5" aria-hidden="true" />
    </button>
  )
}

/** The About cards' icons and soft tiles, in the main page's colours (owner, 2026-11-20). */
const ABOUT_ICONS = { india: IndianRupee, roles: UsersRound, private: ShieldCheck, setup: Handshake } as const
const ABOUT_TINTS = {
  india: 'bg-orange-50 text-orange-600', roles: 'bg-brand-50 text-brand-600', private: 'bg-violet-50 text-violet-600', setup: 'bg-teal-50 text-teal-600',
} as const

/** The main button (owner, 2026-11-09, step c): look around the read-only demo school. */
function TryDemoButton({ onClick, label = 'Explore the demo school', className = '' }: { onClick: () => void; label?: string; className?: string }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className={`efs-btn-main group inline-flex min-h-12 items-center justify-center gap-2 rounded-xl px-6 text-base font-semibold text-white ${className}`}
    >
      <Sparkles className="size-4" aria-hidden="true" />
      {label}
      <ArrowRight className="efs-arrow size-5" aria-hidden="true" />
    </button>
  )
}

/**
 * The hero's right-hand panel (owner, 2026-12-25): one card per role, each
 * opening the read-only demo school straight in that role.
 */
function HeroRoleCards() {
  const enter = useDemoEntry()
  return (
    <aside aria-labelledby="roles-title" className="min-w-0 rounded-3xl bg-white/10 p-6 ring-1 ring-white/20 backdrop-blur-md">
      <h2 id="roles-title" className="text-lg font-bold text-white">See it from every side</h2>
      <p className="mt-1 text-sm text-ink-200">Open the demo school in one role.</p>
      <ul className="mt-5 space-y-3">
        {DEMO_CHOICES.map((choice) => (
          <li key={choice.role}>
            <button
              type="button"
              disabled={enter.isPending}
              onClick={() => enter.mutate(choice)}
              aria-label={`Open the demo school as ${choice.title}`}
              className="group flex w-full items-center gap-4 rounded-2xl bg-white/95 p-4 text-left shadow-md ring-1 ring-white/30 transition-colors hover:bg-white disabled:opacity-60"
            >
              <span className={`flex size-11 shrink-0 items-center justify-center rounded-xl ${choice.tone}`}>
                <choice.icon className="size-5" aria-hidden="true" />
              </span>
              <span className="min-w-0 flex-1">
                <span className="block font-semibold text-ink-950">{choice.title}</span>
                <span className="block text-sm leading-snug text-ink-600">{choice.blurb}</span>
              </span>
              {enter.isPending && enter.variables?.role === choice.role ? (
                <span className="size-5 shrink-0 animate-spin rounded-full border-2 border-brand-600 border-t-transparent" aria-hidden="true" />
              ) : (
                <ArrowRight className="efs-arrow size-5 shrink-0 text-ink-400" aria-hidden="true" />
              )}
            </button>
          </li>
        ))}
      </ul>
      <DemoEntryStatus pending={enter.isPending} error={enter.isError ? enter.error : null} tone="dark" />
    </aside>
  )
}

/**
 * One stop of "See it in action" (owner, 2026-11-10): a large screen from the
 * demo school beside its title and three true points; every other row the
 * picture sits on the right. The picture opens full size.
 */
function TourRow({ item, index, onOpen }: { item: TourItem; index: number; onOpen: () => void }) {
  const flip = index % 2 === 1
  return (
    <li {...rise(index)} className="grid items-center gap-8 lg:grid-cols-2 lg:gap-14">
      <div className={flip ? 'lg:order-2' : ''}>
        <button
          type="button"
          onClick={onOpen}
          aria-label={`Open “${item.title}” larger`}
          className={`group relative block w-full rounded-2xl transition-transform motion-safe:hover:-translate-y-1 ${item.phone ? 'mx-auto max-w-[17rem]' : ''}`}
        >
          <span className={`efs-img-wait block overflow-hidden shadow-[0_30px_60px_-25px_rgb(0_0_0/0.6)] ring-1 ring-white/15 ${item.phone ? 'rounded-[2rem] border-[6px] border-ink-950' : 'rounded-2xl'}`}>
            <img
              src={item.src}
              srcSet={srcSetOf(item)}
              sizes={item.phone ? '272px' : '(min-width: 1024px) 560px, 92vw'}
              alt={item.alt}
              width={item.width}
              height={item.height}
              loading="lazy"
              decoding="async"
              className="efs-img-wait block h-auto w-full"
            />
          </span>
          <span className="absolute right-3 top-3 rounded-full bg-white/95 p-1.5 text-ink-700 opacity-90 shadow-sm transition-opacity group-hover:opacity-100" aria-hidden="true">
            <Maximize2 className="size-4" />
          </span>
        </button>
      </div>
      <div className={flip ? 'lg:order-1' : ''}>
        <span className="inline-flex size-9 items-center justify-center rounded-full bg-white/10 text-sm font-bold text-teal-200 ring-1 ring-white/20" aria-hidden="true">
          {index + 1}
        </span>
        <h3 className="mt-3 text-2xl font-bold tracking-tight text-white">{item.title}</h3>
        <ul className="mt-4 space-y-3">
          {item.points.map((point) => (
            <li key={point} className="flex gap-3 text-ink-200">
              <span className="mt-0.5 flex size-6 shrink-0 items-center justify-center rounded-full bg-teal-400/15 text-teal-200" aria-hidden="true">
                <Check className="size-4" />
              </span>
              {point}
            </li>
          ))}
        </ul>
      </div>
    </li>
  )
}

/**
 * A real photo beside each tab's heading (2026-11-09). The principal's tab
 * shows the woman at her laptop, not the man on the owners' card above.
 */
const ROLE_PHOTO = { principal: PHOTOS.officeHero, teacher: PHOTOS.teacher, parent: PHOTOS.parent } as const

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
          <div className="flex items-center gap-4">
            <Photo photo={ROLE_PHOTO[item.key]} sizes="80px"
              className="size-16 shrink-0 rounded-2xl ring-1 ring-ink-200/70 sm:size-20" />
            <h3 className="text-xl font-bold text-ink-950 sm:text-2xl">{item.heading}</h3>
          </div>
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
  const [menuOpen, setMenuOpen] = useState(false)
  const [demoSchoolOpen, setDemoSchoolOpen] = useState(false)
  const [enlarged, setEnlarged] = useState<TourItem | null>(null)
  const openDemo = () => setDemoOpen(true)
  const scrolled = useScrolled()
  useReveal()

  // Escape closes the phone menu wherever focus is (2026-11-13): right after the menu button is
  // tapped, focus is still on the button, outside the menu's own key handler.
  useEffect(() => {
    if (!menuOpen) return
    const onKey = (e: globalThis.KeyboardEvent) => { if (e.key === 'Escape') setMenuOpen(false) }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [menuOpen])

  // The phone's sticky "Explore demo" and "Consultation" show once the hero's own buttons have scrolled away.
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
            {/* On a phone the bar is full: light and dark move into the menu. */}
            <div className="hidden sm:block"><ThemeToggle /></div>
            <button
              type="button"
              aria-expanded={menuOpen}
              aria-controls="section-menu"
              aria-label={menuOpen ? 'Close menu' : 'Open menu'}
              onClick={() => setMenuOpen((open) => !open)}
              className="inline-flex size-11 items-center justify-center rounded-lg text-ink-700 transition-colors hover:bg-ink-100 lg:hidden"
            >
              {menuOpen ? <X className="size-5" aria-hidden="true" /> : <MenuIcon className="size-5" aria-hidden="true" />}
            </button>
            <button
              type="button"
              onClick={openDemo}
              className="hidden min-h-11 items-center whitespace-nowrap rounded-lg px-3 text-sm font-semibold text-brand-800 transition-colors hover:bg-brand-50 sm:inline-flex"
            >
              Book a consultation
            </button>
            <Menu
              label="Sign in"
              triggerClassName="efs-btn-lift inline-flex min-h-11 items-center gap-1.5 rounded-lg bg-linear-to-r from-navy-950 to-navy-800 px-4 text-sm font-semibold text-white shadow-sm"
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
        {/* Phones and tablets: the same sections, sliding down under the bar. */}
        {menuOpen && (
          <nav id="section-menu" aria-label="Sections" onKeyDown={(e) => { if (e.key === 'Escape') setMenuOpen(false) }}
            className="border-t border-ink-200 bg-white px-4 pb-4 pt-2 shadow-lg motion-safe:animate-[efs-drop_180ms_ease-out] lg:hidden">
            <ul className="mx-auto max-w-6xl">
              {NAV.map((item) => (
                <li key={item.href}>
                  <a href={item.href} onClick={() => setMenuOpen(false)}
                    className="flex min-h-12 items-center rounded-lg px-3 text-base font-medium text-ink-800 hover:bg-ink-100">
                    {item.label}
                  </a>
                </li>
              ))}
            </ul>
            <div className="mx-auto mt-1 flex max-w-6xl items-center justify-between border-t border-ink-200 px-3 pt-3 sm:hidden">
              <span className="text-sm font-medium text-ink-700">Light or dark</span>
              <ThemeToggle />
            </div>
          </nav>
        )}
      </header>

      <main id="main" tabIndex={-1} className="outline-none">
        {/* -------------------------------------------------------------- hero */}
        <section aria-labelledby="hero-title" data-fixed-colors className="relative isolate overflow-hidden bg-navy-950 text-white">
          {/* A full-width real photo (owner, 2026-11-10): a bright school corridor, no people, no names. */}
          <Photo photo={PHOTOS.schoolCorridor} eager decorative sizes="100vw"
            className="absolute inset-0 -z-20 size-full object-cover object-[35%_50%]" />
          {/* A soft dark veil keeps the words easy to read: even on a phone, stronger on the left of a laptop. */}
          <div aria-hidden="true" className="absolute inset-0 -z-10 bg-navy-950/60 lg:bg-linear-to-r lg:from-navy-950/85 lg:via-navy-950/40 lg:to-navy-950/5" />

          <div className="relative mx-auto grid max-w-6xl items-center gap-12 px-4 pb-16 pt-12 sm:px-6 sm:pt-16 lg:grid-cols-[1.2fr_0.8fr] lg:gap-10 lg:pb-24 lg:pt-24">
            <div className="min-w-0">
              <p className="inline-flex items-center gap-2 rounded-full bg-white/10 px-3 py-1.5 text-xs font-semibold text-white ring-1 ring-white/25 backdrop-blur">
                <span className="relative flex size-2.5" aria-hidden="true">
                  <span className="absolute inline-flex size-full rounded-full bg-orange-400 opacity-75 motion-safe:animate-ping" />
                  <span className="relative inline-flex size-2.5 rounded-full bg-orange-500" />
                </span>
                School management for Indian schools
              </p>
              <h1 id="hero-title" className="mt-5 text-[2.6rem] font-extrabold leading-[1.04] tracking-tight text-white sm:text-6xl lg:text-[3.7rem]">
                Less paperwork.{' '}
                <span className="bg-linear-to-r from-sky-300 via-teal-200 to-emerald-200 bg-clip-text text-transparent">More teaching.</span>
              </h1>
              <p className="mt-5 max-w-xl text-lg leading-relaxed text-ink-100">
                Admissions, attendance, fees, exams and parent communication in one secure system.
                Explore our demo school as a principal, teacher or parent. No sign-up required.
              </p>
              <div ref={heroCta} className="mt-8 flex flex-wrap gap-3">
                <TryDemoButton onClick={() => setDemoSchoolOpen(true)} />
                <DemoButton onClick={openDemo} tone="glass" />
              </div>
              <p className="mt-3 text-sm text-ink-200">Sample school with invented data. Nothing you do is saved.</p>
              <ul className="mt-9 grid max-w-xl gap-3 sm:grid-cols-3">
                {[
                  ['One system', 'for the office, the staff room and every family'],
                  ['Nothing to install', 'it works in any phone’s browser'],
                  ['Each school apart', 'its data separated by the database itself'],
                ].map(([strong, rest]) => (
                  <li key={strong} className="rounded-2xl bg-white/10 p-3.5 text-sm text-ink-100 ring-1 ring-white/20 backdrop-blur">
                    <span className="block font-bold text-white">{strong}</span>
                    {rest}
                  </li>
                ))}
              </ul>
            </div>

            {/* See it from every side (owner, 2026-12-25): each card opens the demo school in that role. */}
            <HeroRoleCards />
          </div>
        </section>

        {/* ------------------------------------------------------- demo video */}
        <DemoVideo />

        {/* --------------------------------------------- why schools choose us */}
        <WhyChooseUs />

        {/* ---------------------------------------------------- who it is for */}
        <WhoItsFor />

        {/* ---------------------------------------- everything in one place */}
        <FeatureCards />

        {/* ---------------------------------------------------------- features */}
        <section id="features" aria-labelledby="features-title" className="scroll-mt-16 bg-white">
          <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20" data-reveal>
            <SectionHeading
              id="features-title"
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
              {FEATURE_GROUPS.map((group, i) => (
                <section
                  key={group.key}
                  {...rise(i)}
                  aria-labelledby={`group-${group.key}`}
                  className="rounded-3xl bg-white p-5 text-ink-900 shadow-sm ring-1 ring-ink-200/80 transition-all hover:shadow-xl motion-safe:hover:-translate-y-1 sm:p-6"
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
            <p className="mt-6 text-center text-sm text-ink-600">Items without a label are available now.</p>
          </div>
        </section>

        {/* ------------------------------------------------------- how it works */}
        <section id="how" aria-labelledby="how-title" className="scroll-mt-16 bg-linear-to-b from-brand-50/70 to-brand-50/20">
          <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20" data-reveal>
            <SectionHeading id="how-title" eyebrow="How it works" title="From demo to your first day" intro="Set up with you, not left to you." />
            <div className="mt-10 grid items-center gap-10 lg:grid-cols-[1fr_1.3fr]">
              <Photo photo={PHOTOS.setupMeeting} sizes="(min-width: 1024px) 440px, 90vw"
                className="mx-auto block aspect-[3/2] h-auto w-full max-w-lg rounded-3xl shadow-lg ring-1 ring-ink-200/70" />
              <ol className="grid gap-4 sm:grid-cols-2">
                {STEPS.map((step, i) => (
                  <li key={step.title} {...rise(i)} className="rounded-2xl border border-ink-200/80 bg-white p-5 transition-all hover:shadow-lg motion-safe:hover:-translate-y-1">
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
          </div>
        </section>

        {/* ---------------------------------------------------------- security */}
        <section id="security" aria-labelledby="security-title" data-fixed-colors className="efs-dark-band scroll-mt-16 bg-linear-to-br from-teal-900 via-navy-900 to-navy-950 text-white">
          <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20" data-reveal>
            <SectionHeading
              id="security-title"
              tone="light"
              eyebrow="Security"
              title="Built to keep children’s records safe"
              intro="What is in place today. We list nothing we have not built and tested."
            />
            <ul className="mt-10 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {SECURITY_FACTS.map((fact, i) => (
                <li key={fact.title} {...rise(i)} className="rounded-2xl bg-white/[0.07] p-5 ring-1 ring-white/15 transition-colors hover:bg-white/[0.11]">
                  <h3 className="flex items-center gap-2 font-semibold">
                    <ShieldCheck className="size-5 shrink-0 text-teal-200" aria-hidden="true" />
                    {fact.title}
                  </h3>
                  <p className="mt-2 text-sm leading-relaxed text-ink-200">{fact.blurb}</p>
                </li>
              ))}
            </ul>
          </div>
        </section>

        {/* ----------------------------------------------------------- privacy */}
        <section id="privacy" aria-labelledby="privacy-title" className="scroll-mt-16 bg-linear-to-br from-violet-50 via-white to-orange-50">
          <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20" data-reveal>
            <div className="mx-auto max-w-3xl">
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
            </div>
          </div>
        </section>

        {/* ------------------------------------------------------- key screens */}
        <section id="screens" aria-labelledby="screens-title" data-fixed-colors className="efs-dark-band scroll-mt-20 bg-linear-to-b from-navy-950 via-navy-900 to-navy-950 text-white">
          <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-24" data-reveal>
            <SectionHeading
              id="screens-title"
              tone="light"
              eyebrow="See it in action"
              title="The real app, not a mock-up"
              intro="Five screens as they are today. Open any picture to see it full size."
            />
            <ol className="mt-14 space-y-20 sm:space-y-24">
              {TOUR.map((item, i) => (
                <TourRow key={item.key} item={item} index={i} onOpen={() => setEnlarged(item)} />
              ))}
            </ol>
            <p className="mt-14 text-center text-xs font-medium text-ink-300">Screens from our demo school</p>
          </div>
        </section>

        {/* ---------------------------------------------------------- showcase */}
        <section aria-labelledby="showcase-title" className="bg-white">
          <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20" data-reveal>
            <SectionHeading id="showcase-title" eyebrow="For everyone at school" title="One system, three points of view" />
            <div className="mt-10">
              <Showcase />
            </div>
          </div>
        </section>

        {/* ----------------------------------------------------------- sign in */}
        <section id="sign-in" aria-labelledby="sign-in-title" className="scroll-mt-20 bg-brand-50/50">
          <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6" data-reveal>
            <SectionHeading id="sign-in-title" eyebrow="Already with us?" title="Sign in to your portal" intro="Use the email and password your school gave you." />
            <ul className="mt-10 grid grid-cols-2 gap-3 sm:gap-5 lg:grid-cols-4">
              {PORTALS.map((portal, i) => (
                <li key={portal.key} {...rise(i)}>
                  <Link
                    to={`${portal.door}?as=${portal.key}`}
                    aria-label={`Sign in as ${portal.title}`}
                    aria-describedby={`door-${portal.key}`}
                    className={`group relative flex h-full min-h-44 flex-col overflow-hidden rounded-3xl bg-linear-to-br p-5 text-white shadow-lg transition-all hover:shadow-2xl motion-safe:hover:-translate-y-1.5 sm:p-6 ${DOOR_STYLE[portal.key]}`}
                  >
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
          </div>
        </section>

        {/* ------------------------------------------------------------- plans */}
        <PlansSection onBookDemo={openDemo} />

        {/* ------------------------------------------------------------- about */}
        <section id="about" aria-labelledby="about-title" className="scroll-mt-16 bg-brand-50/50">
          {/* An opening line, four small cards and the closing line (owner, 2026-11-20). */}
          <div className="mx-auto max-w-6xl px-4 py-16 text-center sm:px-6 sm:py-20" data-reveal>
            <p className="text-sm font-semibold uppercase tracking-wider text-brand-700">About us</p>
            <h2 id="about-title" className="mt-2 text-2xl font-bold tracking-tight text-ink-950 sm:text-3xl">{ABOUT.heading}</h2>
            <p className="mx-auto mt-5 max-w-3xl text-left text-base leading-relaxed text-ink-700 sm:text-center">{ABOUT.opening}</p>
            <ul className="mt-10 grid gap-4 text-left sm:grid-cols-2 lg:grid-cols-4">
              {ABOUT.cards.map((card, i) => {
                const Icon = ABOUT_ICONS[card.key]
                return (
                  <li key={card.key} {...rise(i)} className="rounded-2xl bg-white p-5 shadow-sm ring-1 ring-ink-200/70">
                    <span className={`flex size-10 items-center justify-center rounded-xl ${ABOUT_TINTS[card.key]}`}>
                      <Icon className="size-5" aria-hidden="true" />
                    </span>
                    <h3 className="mt-4 text-base font-bold text-ink-950">{card.title}</h3>
                    <p className="mt-1 text-sm leading-relaxed text-ink-600">{card.line}</p>
                  </li>
                )
              })}
            </ul>
            <p className="mx-auto mt-10 max-w-3xl text-left text-base leading-relaxed text-ink-700 sm:text-center">{ABOUT.closing}</p>
          </div>
        </section>

        {/* --------------------------------------------------------------- FAQ */}
        <section id="faq" aria-labelledby="faq-title" className="scroll-mt-16 bg-white">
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
          </div>
        </section>

        {/* ----------------------------------------- the one demo invitation */}
        <section aria-labelledby="explore-title" className="px-4 pt-16 sm:px-6">
          <div className="mx-auto flex max-w-6xl flex-col items-start gap-5 rounded-3xl border border-ink-200 bg-white px-6 py-8 shadow-sm sm:flex-row sm:items-center sm:justify-between sm:px-10" data-reveal>
            <div>
              <h2 id="explore-title" className="text-xl font-bold tracking-tight text-ink-950 sm:text-2xl">Explore first. Talk to us when you’re ready.</h2>
              <p className="mt-2 text-ink-600">See the demo school as a principal, teacher or parent. No sign-up required.</p>
            </div>
            <TryDemoButton onClick={() => setDemoSchoolOpen(true)} className="shrink-0" />
          </div>
        </section>

        {/* ----------------------------------------------------------- contact */}
        <section id="contact" aria-labelledby="contact-title" className="scroll-mt-16 px-4 py-16 sm:px-6">
          <div data-fixed-colors className="relative isolate mx-auto grid max-w-6xl gap-8 overflow-hidden rounded-3xl bg-linear-to-br from-brand-700 via-brand-800 to-navy-900 px-6 py-12 text-white shadow-2xl sm:px-10 lg:grid-cols-[1.3fr_1fr] lg:items-center" data-reveal>
            <div aria-hidden="true" className="pointer-events-none absolute -right-16 -top-16 -z-10 size-64 rounded-full bg-teal-400/30 blur-3xl" />
            <div>
              <h2 id="contact-title" className="text-2xl font-bold tracking-tight sm:text-3xl">Less paperwork starts with one call</h2>
              <p className="mt-3 max-w-xl text-brand-100">
                Book a consultation and we will call to find a time. Or write to us with any question.
              </p>
              <div className="mt-7 flex flex-wrap gap-3">
                <DemoButton onClick={openDemo} tone="light" />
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
              {/* Schools are added by EasyFlowSchool (owner, 2026-12-07): a demo first. */}
              <li><a href="#contact" className="hover:text-ink-950">Get started</a></li>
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
        <div className="flex gap-2">
          <button
            type="button"
            onClick={() => setDemoSchoolOpen(true)}
            tabIndex={showStickyCta ? 0 : -1}
            className="efs-btn-main flex min-h-12 flex-[1.4] items-center justify-center gap-2 rounded-xl text-base font-semibold text-white"
          >
            Explore demo
            <ArrowRight className="efs-arrow size-5" aria-hidden="true" />
          </button>
          <button
            type="button"
            onClick={openDemo}
            tabIndex={showStickyCta ? 0 : -1}
            className="flex min-h-12 flex-1 items-center justify-center rounded-xl bg-white text-base font-semibold text-navy-900 ring-1 ring-ink-300"
          >
            Consultation
          </button>
        </div>
      </div>

      <WhatsAppButton />
      <BookDemoDialog open={demoOpen} onClose={() => setDemoOpen(false)} />
      <DemoSchoolDialog open={demoSchoolOpen} onClose={() => setDemoSchoolOpen(false)} />

      <Modal open={enlarged !== null} onClose={() => setEnlarged(null)} title={enlarged?.title ?? 'Screenshot'} size="md">
        {enlarged && (
          <figure>
            <img
              src={enlarged.src}
              alt={enlarged.alt}
              width={enlarged.width}
              height={enlarged.height}
              className={`efs-img-wait mx-auto h-auto rounded-lg ring-1 ring-ink-200 ${enlarged.phone ? 'max-h-[70vh] w-auto' : 'w-full'}`}
            />
            <figcaption className="mt-3 text-sm text-ink-600">Screen from our demo school</figcaption>
          </figure>
        )}
      </Modal>
    </div>
  )
}

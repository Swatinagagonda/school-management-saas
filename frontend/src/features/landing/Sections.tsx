import { useQuery } from '@tanstack/react-query'
import {
  ArrowRight,
  Award,
  BookOpenCheck,
  CalendarRange,
  Check,
  ClipboardCheck,
  GraduationCap,
  HandHelping,
  IndianRupee,
  Lock,
  Megaphone,
  Receipt,
  Smartphone,
  UsersRound,
  WalletCards,
  type LucideIcon,
} from 'lucide-react'
import { fetchPublicPlans, type PublicPlan } from '@/api/endpoints/demo'
import { AUDIENCES, WHY_POINTS } from './content'
import { rise } from './motion'
import { SectionHeading } from './SectionHeading'

/*
 * The main page's newer sections (owner, 2026-11-09). Everything said here is
 * true today: no numbers, customers or testimonials are invented. Sections
 * rise gently as they scroll in (data-reveal), and not at all with reduced
 * motion.
 */

// ---------------------------------------------------------------------------
// Why schools choose us
// ---------------------------------------------------------------------------

const WHY_ICON: Record<(typeof WHY_POINTS)[number]['key'], { icon: LucideIcon; tone: string }> = {
  india: { icon: IndianRupee, tone: 'bg-orange-100 text-orange-700' },
  phone: { icon: Smartphone, tone: 'bg-brand-100 text-brand-700' },
  parents: { icon: UsersRound, tone: 'bg-teal-100 text-teal-700' },
  private: { icon: Lock, tone: 'bg-violet-100 text-violet-700' },
  together: { icon: HandHelping, tone: 'bg-emerald-100 text-emerald-700' },
  pay: { icon: WalletCards, tone: 'bg-rose-100 text-rose-700' },
}

export function WhyChooseUs() {
  return (
    <section id="why" aria-labelledby="why-title" className="scroll-mt-16">
      <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20" data-reveal>
        <SectionHeading id="why-title" eyebrow="Why schools choose us" title="Simple for the office, clear for every family" />
        <ul className="mt-10 grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
          {WHY_POINTS.map((point, i) => {
            const { icon: Icon, tone } = WHY_ICON[point.key]
            return (
              <li key={point.key} {...rise(i)} className="rounded-2xl border border-ink-200/80 bg-white p-6 transition-all hover:shadow-lg motion-safe:hover:-translate-y-1">
                <span className={`flex size-12 items-center justify-center rounded-2xl ${tone}`}>
                  <Icon className="size-6" aria-hidden="true" />
                </span>
                <h3 className="mt-4 text-lg font-bold text-ink-950">{point.title}</h3>
                <p className="mt-1 text-sm leading-relaxed text-ink-600">{point.blurb}</p>
              </li>
            )
          })}
        </ul>
      </div>
    </section>
  )
}

// ---------------------------------------------------------------------------
// Who it's for
// ---------------------------------------------------------------------------

/**
 * Each card's drawing shows that person doing what the card says (owner,
 * 2026-11-13): original flat illustrations in the site's colours, in
 * public/landing/art. Adults only, no logos, no names, no numbers.
 */
const AUDIENCE_ART: Record<(typeof AUDIENCES)[number]['key'], { src: string; alt: string }> = {
  owners: { src: '/landing/art/who-owners.svg', alt: 'Drawing: a principal pointing at the school dashboard, with attendance, charts and fees' },
  office: { src: '/landing/art/who-office.svg', alt: 'Drawing: an office worker at her computer while a fee receipt prints' },
  teachers: { src: '/landing/art/who-teachers.svg', alt: 'Drawing: a teacher by the blackboard taking the register on a phone' },
  parents: { src: '/landing/art/who-parents.svg', alt: 'Drawing: a father on the sofa seeing his child marked present on his phone' },
}

export function WhoItsFor() {
  return (
    <section id="who" aria-labelledby="who-title" className="scroll-mt-16 bg-linear-to-b from-brand-50/60 to-white">
      <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20" data-reveal>
        <SectionHeading id="who-title" eyebrow="Who it’s for" title="Everyone at school, each with their own view" />
        <ul className="mt-10 grid gap-5 sm:grid-cols-2 lg:grid-cols-4">
          {AUDIENCES.map((who, i) => (
            <li key={who.key} {...rise(i)} className="overflow-hidden rounded-3xl bg-white shadow-sm ring-1 ring-ink-200/70 transition-all hover:shadow-lg motion-safe:hover:-translate-y-1">
              <img src={AUDIENCE_ART[who.key].src} alt={AUDIENCE_ART[who.key].alt} width={320} height={240}
                loading="lazy" decoding="async" className="efs-img-wait block aspect-[4/3] h-auto w-full object-cover" />
              <div className="p-5">
                <h3 className="text-lg font-bold text-ink-950">{who.title}</h3>
                <p className="mt-1 text-sm leading-relaxed text-ink-600">{who.blurb}</p>
              </div>
            </li>
          ))}
        </ul>
      </div>
    </section>
  )
}

// ---------------------------------------------------------------------------
// Everything in one place: colourful cards, one colour and icon each
// ---------------------------------------------------------------------------

interface FeatureCard {
  key: string
  title: string
  icon: LucideIcon
  /** The card's colour: its top edge and glow, and a bright icon tile (on dark navy). */
  card: string
  tile: string
  points: string[]
}

const FEATURE_CARDS: FeatureCard[] = [
  { key: 'students', title: 'Students', icon: GraduationCap, card: 'border-t-brand-400 hover:shadow-brand-500/25', tile: 'bg-brand-500',
    points: ['Admission in three steps, with the admission form and receipt', 'Documents received, with a proof to print', 'ID cards for students and staff', 'Admit many at once from Excel'] },
  { key: 'attendance', title: 'Attendance', icon: ClipboardCheck, card: 'border-t-teal-400 hover:shadow-teal-500/25', tile: 'bg-teal-500',
    points: ['Mark the day in a few taps: All present, then the absentees', 'Monthly attendance, downloadable as Excel', 'Staff (not students) check in with the QR code on their ID card'] },
  { key: 'exams', title: 'Exams & results', icon: Award, card: 'border-t-orange-400 hover:shadow-orange-500/25', tile: 'bg-orange-500',
    points: ['Exams, papers and marks entry by subject teacher', 'Ranked results and the Result register', 'Marksheets and report cards with the class teacher’s remark'] },
  { key: 'fees', title: 'Fees & receipts', icon: Receipt, card: 'border-t-violet-400 hover:shadow-violet-500/25', tile: 'bg-violet-500',
    points: ['Fee bills for a class in one go', 'Collect fees and print the receipt', 'Daily collection and who still owes'] },
  { key: 'staff', title: 'Staff & salary', icon: UsersRound, card: 'border-t-emerald-400 hover:shadow-emerald-500/25', tile: 'bg-emerald-500',
    points: ['Add staff in four steps, with their documents', 'Salary slips worked out from attendance', 'Leave requests and approvals'] },
  { key: 'timetable', title: 'Timetable', icon: CalendarRange, card: 'border-t-sky-400 hover:shadow-sky-500/25', tile: 'bg-sky-500',
    points: ['Class and teacher timetables', 'Your own period timings', 'Exam timetables and admit cards to print'] },
  { key: 'notices', title: 'Notices & homework', icon: Megaphone, card: 'border-t-rose-400 hover:shadow-rose-500/25', tile: 'bg-rose-500',
    points: ['Notices to staff, parents or one class', 'Homework posted by the teacher, seen by parents and students', 'Saved as a draft until you publish'] },
  { key: 'portal', title: 'Parent portal', icon: BookOpenCheck, card: 'border-t-indigo-400 hover:shadow-indigo-500/25', tile: 'bg-indigo-500',
    points: ['Attendance, homework and results for their own child', 'Fee bills and receipts', 'Notices from the school'] },
]

export function FeatureCards() {
  return (
    <section aria-labelledby="cards-title" data-fixed-colors className="efs-dark-band bg-linear-to-br from-navy-950 via-navy-900 to-brand-950 text-white">
      <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20" data-reveal>
        <SectionHeading id="cards-title" tone="light" eyebrow="All in one place" title="Everything your school runs, together" />
        <ul className="mt-10 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {FEATURE_CARDS.map((f, i) => (
            <li key={f.key} {...rise(i)} className={`rounded-2xl border border-white/10 border-t-4 bg-white/[0.06] p-5 transition-all hover:bg-white/[0.09] hover:shadow-xl motion-safe:hover:-translate-y-1 ${f.card}`}>
              <span className={`flex size-11 items-center justify-center rounded-xl text-white shadow-md ${f.tile}`}>
                <f.icon className="size-5" aria-hidden="true" />
              </span>
              <h3 className="mt-4 text-base font-bold text-white">{f.title}</h3>
              <ul className="mt-2 space-y-1.5">
                {f.points.map((p) => (
                  <li key={p} className="flex gap-2 text-sm leading-snug text-ink-200">
                    <Check className="mt-0.5 size-3.5 shrink-0 text-teal-300" aria-hidden="true" />
                    {p}
                  </li>
                ))}
              </ul>
            </li>
          ))}
        </ul>
      </div>
    </section>
  )
}

// ---------------------------------------------------------------------------
// Plans: the real limits and features, "Price coming soon"
// ---------------------------------------------------------------------------

function limit(value: number | null, noun: string): string {
  return value == null ? `No set limit on ${noun}` : `Up to ${value.toLocaleString('en-IN')} ${noun}`
}

export function PlansSection({ onBookDemo }: { onBookDemo: () => void }) {
  const query = useQuery({ queryKey: ['public', 'plans'], queryFn: fetchPublicPlans, staleTime: 5 * 60_000 })
  return (
    <section id="plans" aria-labelledby="plans-title" className="scroll-mt-16 bg-white">
      <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20" data-reveal>
        <SectionHeading id="plans-title" eyebrow="Plans" title="A plan for every size of school"
          intro="Pay monthly or yearly. Every plan has the whole school system; they differ in size and extras. Each school gets its own School ID." />
        {query.isPending ? (
          <div className="mt-10 grid gap-5 sm:grid-cols-2 lg:grid-cols-4" aria-busy="true" aria-label="Loading plans">
            {[0, 1, 2, 3].map((i) => <div key={i} className="h-64 animate-pulse rounded-3xl bg-white ring-1 ring-ink-200/70" />)}
          </div>
        ) : query.isError || query.data.length === 0 ? (
          <p className="mx-auto mt-10 max-w-xl text-center text-ink-700">
            The plans could not be loaded just now. Book a consultation and we will go through them with you.
          </p>
        ) : (
          <ul className="mt-10 grid gap-5 sm:grid-cols-2 lg:grid-cols-4">
            {query.data.map((plan, i) => <PlanCard key={plan.code} index={i} plan={plan} onBookDemo={onBookDemo} />)}
          </ul>
        )}
      </div>
    </section>
  )
}

function PlanCard({ plan, index, onBookDemo }: { plan: PublicPlan; index: number; onBookDemo: () => void }) {
  const lines = [
    limit(plan.maxStudents, 'students'),
    limit(plan.maxStaff, 'staff'),
    plan.maxCampuses === 1 ? 'One campus' : `Up to ${plan.maxCampuses} campuses`,
    ...plan.features,
  ]
  return (
    <li {...rise(index)} className="flex flex-col rounded-3xl bg-white p-6 shadow-sm ring-1 ring-ink-200/70 transition-all hover:shadow-lg motion-safe:hover:-translate-y-1">
      <h3 className="text-lg font-bold text-ink-950">{plan.name}</h3>
      <p className="mt-2 text-sm font-semibold text-brand-700">Price coming soon</p>
      <ul className="mt-4 flex-1 space-y-2">
        {lines.map((line) => (
          <li key={line} className="flex gap-2 text-sm text-ink-700">
            <Check className="mt-0.5 size-4 shrink-0 text-teal-700" aria-hidden="true" />
            {line}
          </li>
        ))}
      </ul>
      <button type="button" onClick={onBookDemo}
        className="efs-btn-lift mt-6 inline-flex min-h-11 items-center justify-center gap-1.5 rounded-xl bg-white px-4 text-sm font-semibold text-brand-800 ring-1 ring-brand-200 hover:bg-brand-50">
        Ask about {plan.name}
        <ArrowRight className="efs-arrow size-4" aria-hidden="true" />
      </button>
    </li>
  )
}

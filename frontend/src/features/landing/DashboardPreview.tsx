import { BellRing, CalendarCheck2, IndianRupee, Trophy, Users } from 'lucide-react'
import type { CSSProperties, ReactNode } from 'react'

/** A small card that floats beside the dashboard: something that just happened. */
function Floating({ className, delay = '0s', children }: { className: string; delay?: string; children: ReactNode }) {
  const style: CSSProperties = { animationDelay: delay }
  return (
    <div
      style={style}
      className={`absolute rounded-2xl border border-white/60 bg-white/90 p-3 shadow-[0_18px_40px_-12px_rgb(15_23_42/0.45)] backdrop-blur-md motion-safe:animate-float ${className}`}
    >
      {children}
    </div>
  )
}

/**
 * The product, drawn: a dashboard a principal would recognise, with the
 * things that happen in a school day floating around it -- a fee paid by
 * UPI, a parent told of an absence, a report card published.
 *
 * <p>Every part is markup, no screenshot: nothing to download on a slow
 * connection and nothing to go stale when the real dashboard changes. The
 * figures are a sample school's, and the card says so.
 *
 * <p>Decorative, so it is hidden from assistive technology: the headline
 * beside it already says what the product does.
 */
export function DashboardPreview() {
  return (
    <div aria-hidden="true" className="relative mx-auto max-w-xl py-10 sm:py-12">
      {/* A soft glow behind the dashboard, in the hero's colours. */}
      <div className="absolute inset-6 rounded-[2rem] bg-linear-to-br from-teal-400/40 via-brand-500/30 to-violet-500/40 blur-2xl" />

      <div className="relative rounded-3xl border border-white/20 bg-white/10 p-2 shadow-2xl backdrop-blur-sm">
        <div className="rounded-2xl bg-white p-4 text-ink-900 sm:p-5">
          <div className="mb-4 flex items-center gap-2">
            <span className="size-6 rounded-full bg-linear-to-br from-brand-500 to-teal-500" />
            <span className="text-xs font-semibold">Green Valley Public School</span>
            <span className="ml-auto rounded-full bg-ink-100 px-2 py-0.5 text-[10px] font-medium text-ink-500">
              Sample school
            </span>
          </div>

          <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
            {[
              { icon: Users, label: 'Students', value: '482', tint: 'from-brand-50 text-brand-700 border-brand-100' },
              { icon: CalendarCheck2, label: 'Present today', value: '96%', tint: 'from-emerald-50 text-emerald-700 border-emerald-100' },
              { icon: IndianRupee, label: 'Fees collected', value: '₹1.2L', tint: 'from-violet-50 text-violet-700 border-violet-100' },
              { icon: BellRing, label: 'Dues to collect', value: '₹38K', tint: 'from-orange-50 text-orange-700 border-orange-100' },
            ].map((card) => (
              <div key={card.label} className={`rounded-xl border bg-linear-to-br to-white p-2.5 ${card.tint}`}>
                <card.icon className="mb-1 size-3.5" />
                <p className="text-[10px] font-medium text-ink-500">{card.label}</p>
                <p className="text-sm font-semibold text-ink-900">{card.value}</p>
              </div>
            ))}
          </div>

          <div className="mt-3 grid grid-cols-5 gap-2">
            <div className="col-span-3 rounded-xl border border-ink-100 p-2.5">
              <p className="mb-2 text-[10px] font-medium text-ink-500">Fees by month</p>
              <div className="flex h-16 items-end gap-1.5">
                {[45, 62, 50, 78, 66, 90, 72].map((h, i) => (
                  <span key={i} className="flex-1 rounded-t bg-linear-to-t from-brand-500 via-sky-400 to-teal-300" style={{ height: `${h}%` }} />
                ))}
              </div>
            </div>
            <div className="col-span-2 rounded-xl border border-ink-100 p-2.5">
              <p className="mb-2 text-[10px] font-medium text-ink-500">Attendance today</p>
              <div className="flex items-center gap-2">
                <svg viewBox="0 0 36 36" className="size-12 shrink-0 -rotate-90">
                  <circle cx="18" cy="18" r="14" fill="none" strokeWidth="6" className="stroke-ink-100" />
                  {/* 2*pi*14 = 88: 96% present. */}
                  <circle cx="18" cy="18" r="14" fill="none" strokeWidth="6" strokeLinecap="round"
                          className="stroke-emerald-500" strokeDasharray="84 88" />
                </svg>
                <div className="space-y-0.5 text-[10px] text-ink-600">
                  <p><span className="mr-1 inline-block size-1.5 rounded-full bg-emerald-500" />463 in</p>
                  <p><span className="mr-1 inline-block size-1.5 rounded-full bg-ink-300" />19 away</p>
                </div>
              </div>
            </div>
          </div>

          <div className="mt-3 rounded-xl border border-ink-100 p-2.5">
            <p className="mb-1.5 text-[10px] font-medium text-ink-500">Recent receipts</p>
            {[
              { name: 'Asha Rao', how: 'UPI', amount: '₹1,500', tone: 'bg-emerald-50 text-emerald-700' },
              { name: 'Arjun Iyer', how: 'Cash', amount: '₹3,000', tone: 'bg-brand-50 text-brand-700' },
            ].map((r) => (
              <div key={r.name} className="flex items-center gap-2 py-1 text-[11px]">
                <span className="font-medium text-ink-800">{r.name}</span>
                <span className={`rounded-full px-1.5 text-[9px] font-medium ${r.tone}`}>{r.how}</span>
                <span className="ml-auto font-semibold text-ink-900">{r.amount}</span>
              </div>
            ))}
          </div>
        </div>
      </div>

      {/* What just happened, floating around it. */}
      <Floating className="-left-2 top-0 hidden w-48 sm:block lg:-left-10" delay="0s">
        <div className="flex items-center gap-2.5">
          <span className="flex size-8 shrink-0 items-center justify-center rounded-full bg-emerald-500 text-white">
            <IndianRupee className="size-4" />
          </span>
          <div>
            <p className="text-xs font-semibold text-ink-900">₹1,500 received</p>
            <p className="text-[10px] text-ink-500">by UPI · just now</p>
          </div>
        </div>
      </Floating>

      <Floating className="-left-4 top-[50%] hidden w-48 sm:block lg:-left-6" delay="1.5s">
        <div className="flex items-center gap-2.5">
          <span className="flex size-8 shrink-0 items-center justify-center rounded-full bg-violet-500 text-white">
            <Trophy className="size-4" />
          </span>
          <div>
            <p className="text-xs font-semibold text-ink-900">Results published</p>
            <p className="text-[10px] text-ink-500">Half-yearly · Grade 5 A</p>
          </div>
        </div>
      </Floating>

      <Floating className="-bottom-2 right-4 w-56 sm:-bottom-4 lg:-right-4" delay="0.8s">
        <p className="mb-1 flex items-center gap-1.5 text-[10px] font-semibold text-emerald-700">
          <span className="flex size-4 items-center justify-center rounded-full bg-emerald-500 text-[8px] text-white">✓</span>
          Message to parent
        </p>
        <p className="text-[11px] leading-snug text-ink-800">
          Green Valley: Asha was marked absent today. Please call the office if this is a mistake.
        </p>
      </Floating>
    </div>
  )
}

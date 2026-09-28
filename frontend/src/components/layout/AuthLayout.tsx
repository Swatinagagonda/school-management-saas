import { CalendarCheck2, GraduationCap, ReceiptText, ShieldCheck, UsersRound } from 'lucide-react'
import type { ReactNode } from 'react'

const FEATURES = [
  { icon: CalendarCheck2, text: 'Attendance, timetables and exam results in one place' },
  { icon: ReceiptText, text: 'Fee invoices, receipts and defaulter tracking' },
  { icon: UsersRound, text: 'A Parent Portal and Student Portal for every family' },
  { icon: ShieldCheck, text: "Each school's data kept strictly separate" },
]

/**
 * The frame for signing in, registering and replacing a password.
 *
 * From `lg` up, a branded panel sits beside the form and says what the
 * product is; on a phone the form stands alone under the product mark, so
 * nothing pushes the fields below the fold.
 */
export function AuthLayout({
  title,
  description,
  icon,
  children,
  footer,
  wide = false,
}: {
  title: ReactNode
  description?: ReactNode
  /** Replaces the product mark above the title. */
  icon?: ReactNode
  children: ReactNode
  footer?: ReactNode
  /** A wider form column, for registration. */
  wide?: boolean
}) {
  return (
    <div className="flex min-h-dvh bg-canvas">
      <aside className="relative hidden w-[44%] max-w-xl shrink-0 overflow-hidden bg-linear-to-br from-navy-950 via-navy-900 to-brand-800 px-12 py-12 text-white lg:flex lg:flex-col">
        <div className="pointer-events-none absolute -right-24 top-1/4 size-96 rounded-full bg-brand-500/25 blur-3xl" aria-hidden="true" />
        <div className="pointer-events-none absolute -bottom-32 -left-16 size-80 rounded-full bg-brand-400/15 blur-3xl" aria-hidden="true" />
        <div
          className="pointer-events-none absolute inset-0 opacity-[0.07] [background-image:radial-gradient(white_1px,transparent_1px)] [background-size:22px_22px]"
          aria-hidden="true"
        />

        <div className="relative flex items-center gap-3">
          <span className="flex size-10 items-center justify-center rounded-xl bg-linear-to-br from-brand-400 to-brand-600 shadow-[0_6px_20px_-4px_rgb(37_99_235/0.6)]">
            <GraduationCap className="size-5" aria-hidden="true" />
          </span>
          <span className="text-base font-semibold tracking-tight">School Management</span>
        </div>

        <div className="relative my-auto py-12">
          <h2 className="max-w-md text-3xl font-semibold leading-tight tracking-tight">
            Run your whole school from one calm, clear workspace.
          </h2>
          <ul className="mt-8 space-y-4">
            {FEATURES.map((feature) => (
              <li key={feature.text} className="flex items-center gap-3 text-sm text-white/80">
                <span className="flex size-8 shrink-0 items-center justify-center rounded-lg bg-white/10 ring-1 ring-white/15">
                  <feature.icon className="size-4 text-brand-200" aria-hidden="true" />
                </span>
                {feature.text}
              </li>
            ))}
          </ul>
        </div>

        <p className="relative text-xs text-white/40">Staff, parents and students each see only what is theirs.</p>
      </aside>

      <main className="flex flex-1 items-center justify-center px-4 py-10 sm:px-8">
        <div className={wide ? 'w-full max-w-xl' : 'w-full max-w-sm'}>
          <div className="mb-8 animate-rise-in">
            <div className="mb-5 flex size-12 items-center justify-center rounded-2xl bg-linear-to-br from-brand-500 to-brand-700 text-white shadow-[0_8px_20px_-6px_rgb(37_99_235/0.55)] lg:hidden">
              {icon ?? <GraduationCap className="size-6" aria-hidden="true" />}
            </div>
            {icon && (
              <div className="mb-5 hidden size-12 items-center justify-center rounded-2xl bg-brand-50 text-brand-600 ring-1 ring-brand-100 lg:flex">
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

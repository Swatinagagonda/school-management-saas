import { ArrowRight, Check } from 'lucide-react'
import { Link } from 'react-router-dom'
import { cn } from '@/lib/cn'

export interface GuideStep {
  label: string
  to: string
  /** False when the reader's role cannot take this step: shown greyed, with no link. */
  allowed: boolean
  done?: boolean
  current?: boolean
}

/**
 * A short numbered guide of the steps in a job (the exam steps, the class set-up), with the current one
 * marked, finished ones ticked, and one "Next step" button (owner, 2026-11-01). Nothing is hidden or newly
 * allowed: a step the reader may not take is greyed and not a link.
 *
 * It stays on one line (owner, 2026-11-02), sized by the room it has rather than the screen: below about
 * 900px of room a finished step shows only its tick, and below about 480px only the current step keeps its
 * name; the names stay in a tooltip and for screen readers. On a phone the button takes its own row.
 */
export function StepGuide({ label, steps, next }: { label: string; steps: GuideStep[]; next?: { label: string; to?: string; onClick?: () => void } }) {
  const nextClass =
    'inline-flex min-h-9 w-full items-center justify-center gap-1.5 whitespace-nowrap rounded-lg bg-brand-600 px-3.5 text-sm font-medium text-white shadow-xs hover:bg-brand-700 @min-[30rem]:w-auto'
  return (
    <div className="@container mb-6">
      <div className="flex flex-wrap items-center justify-between gap-x-3 gap-y-2">
        <nav aria-label={label} className="min-w-0 max-w-full">
          <ol className="flex min-w-0 flex-nowrap items-center gap-1 text-sm">
            {steps.map((step, index) => {
              const number = index + 1
              const ticked = step.done && step.allowed && !step.current
              // Names give way to room: a finished step's first, then every step but the current one.
              // The current step's name ends in "…" only when even it cannot fit (a long name on a phone).
              const nameClass = step.current
                ? 'truncate'
                : step.done
                  ? 'sr-only @min-[56rem]:not-sr-only'
                  : 'sr-only @min-[30rem]:not-sr-only'
              const body = (
                <>
                  <span
                    className={cn(
                      'flex size-5 shrink-0 items-center justify-center rounded-full text-[11px] font-semibold',
                      step.current ? 'bg-brand-600 text-white' : ticked ? 'bg-success-100 text-success-700' : 'bg-ink-100 text-ink-500',
                    )}
                    aria-hidden="true"
                  >
                    {ticked ? <Check className="size-3" /> : number}
                  </span>
                  <span className={cn('whitespace-nowrap', nameClass)}>{step.label}</span>
                </>
              )
              const pill = 'inline-flex items-center gap-1.5 rounded-full px-2 py-1'
              return (
                <li key={step.label} className={cn('flex items-center gap-1', step.current ? 'min-w-0' : 'shrink-0')}>
                  {index > 0 && <span className="h-px w-2.5 shrink-0 bg-ink-200" aria-hidden="true" />}
                  {step.current ? (
                    <span aria-current="step" title={step.label} className={cn(pill, 'min-w-0 bg-brand-50 font-semibold text-brand-800')}>
                      {body}
                    </span>
                  ) : step.allowed ? (
                    <Link to={step.to} title={step.label} className={cn(pill, 'text-ink-700 hover:bg-ink-100')}>
                      {body}
                    </Link>
                  ) : (
                    // Not this reader's step: shown so the whole path is clear, but greyed and not a link.
                    <span className={cn(pill, 'text-ink-500')} title="Not part of your role">
                      {body}
                    </span>
                  )}
                </li>
              )
            })}
          </ol>
        </nav>
        {/* A link to another page, or a button when the next step is on this one. */}
        {next?.to && (
          <Link to={next.to} className={nextClass}>
            {next.label ? `Next step: ${next.label}` : 'Next step'}
            <ArrowRight className="size-4" aria-hidden="true" />
          </Link>
        )}
        {next && !next.to && next.onClick && (
          <button type="button" onClick={next.onClick} className={nextClass}>
            {next.label ? `Next step: ${next.label}` : 'Next step'}
            <ArrowRight className="size-4" aria-hidden="true" />
          </button>
        )}
      </div>
    </div>
  )
}

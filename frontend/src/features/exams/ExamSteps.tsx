import { ArrowRight, Check } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useAuth } from '@/features/auth/AuthProvider'
import { cn } from '@/lib/cn'

/** The four steps of an exam, and who may take each (the same permissions as the pages behind them). */
const STEPS = [
  { label: 'Create exam', to: '/exams', permission: 'exam:manage' },
  { label: 'Schedule papers', to: '/exams', permission: 'exam:manage' },
  { label: 'Enter marks', to: '/exams/marks', permission: 'marks:enter' },
  { label: 'Release results', to: '/exams/results', permission: 'result:read' },
] as const

export type ExamStep = 1 | 2 | 3 | 4

/**
 * Where you are in an exam, and what comes next (owner, 2026-11-01): Create exam, Schedule papers, Enter marks,
 * Release results, with the current step marked. A step the reader may not take is shown greyed, with no link;
 * nothing is hidden or newly allowed. `next` is the one obvious button onwards, carrying what is already chosen.
 */
export function ExamSteps({ current, next }: { current: ExamStep; next?: { label: string; to: string } }) {
  const { can } = useAuth()
  return (
    <div className="mb-6 flex flex-wrap items-center justify-between gap-3">
      <nav aria-label="Exam steps">
        <ol className="flex flex-wrap items-center gap-1.5 text-sm">
          {STEPS.map((step, index) => {
            const number = (index + 1) as ExamStep
            const here = number === current
            const before = number < current
            const allowed = can(step.permission)
            const badge = (
              <span
                className={cn(
                  'flex size-5 shrink-0 items-center justify-center rounded-full text-[11px] font-semibold',
                  here ? 'bg-brand-600 text-white' : before && allowed ? 'bg-success-100 text-success-700' : 'bg-ink-100 text-ink-500',
                )}
                aria-hidden="true"
              >
                {before && allowed ? <Check className="size-3" /> : number}
              </span>
            )
            const body = (
              <>
                {badge}
                <span>{step.label}</span>
              </>
            )
            return (
              <li key={step.label} className="flex items-center gap-1.5">
                {index > 0 && <span className="h-px w-3 bg-ink-200" aria-hidden="true" />}
                {here ? (
                  <span aria-current="step" className="inline-flex items-center gap-1.5 rounded-full bg-brand-50 px-2.5 py-1 font-semibold text-brand-800">
                    {body}
                  </span>
                ) : allowed ? (
                  <Link to={step.to} className="inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-ink-700 hover:bg-ink-100">
                    {body}
                  </Link>
                ) : (
                  // Not this reader's step: shown so the whole path is clear, but greyed and not a link.
                  <span className="inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-ink-500" title="Not part of your role">
                    {body}
                  </span>
                )}
              </li>
            )
          })}
        </ol>
      </nav>
      {next && (
        <Link
          to={next.to}
          className="inline-flex min-h-9 items-center gap-1.5 rounded-lg bg-brand-600 px-3.5 text-sm font-medium text-white shadow-xs hover:bg-brand-700"
        >
          Next step: {next.label}
          <ArrowRight className="size-4" aria-hidden="true" />
        </Link>
      )}
    </div>
  )
}

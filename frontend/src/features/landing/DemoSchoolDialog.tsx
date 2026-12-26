import { AlertCircle, ArrowRight } from 'lucide-react'
import { Modal } from '@/components/ui/Modal'
import { DEMO_CHOICES, demoProblem, useDemoEntry } from './demoEntry'

/**
 * What happens after a role is chosen (owner, 2026-12-25): the free test
 * server can be asleep, so a calm line says the first visit takes a while,
 * and a problem is said in plain words.
 */
export function DemoEntryStatus({ pending, error, tone = 'light' }: { pending: boolean; error: unknown; tone?: 'light' | 'dark' }) {
  if (pending) {
    return (
      <p role="status" className={`mt-4 text-sm ${tone === 'dark' ? 'text-ink-100' : 'text-ink-600'}`}>
        Preparing the demo school. This can take up to a minute on first visit.
      </p>
    )
  }
  if (!error) return null
  return (
    <p role="alert" className="mt-4 flex items-start gap-2 rounded-xl bg-amber-50 p-3 text-sm text-amber-900 ring-1 ring-amber-200">
      <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
      {demoProblem(error)}
    </p>
  )
}

/**
 * "Try the demo school" (owner, 2026-11-09): choose Principal, Teacher or
 * Parent and look around a made-up school. Read-only: nothing is saved.
 */
export function DemoSchoolDialog({ open, onClose }: { open: boolean; onClose: () => void }) {
  const enter = useDemoEntry()

  return (
    <Modal open={open} onClose={onClose} title="Explore the demo school"
      description="A sample school with invented data. Nothing you do is saved.">
      <ul className="space-y-3">
        {DEMO_CHOICES.map((choice) => (
          <li key={choice.role}>
            <button
              type="button"
              disabled={enter.isPending}
              onClick={() => enter.mutate(choice)}
              aria-label={`Open the demo school as ${choice.title}`}
              className="efs-btn-lift group flex w-full items-center gap-4 rounded-2xl border border-ink-200 bg-white p-4 text-left hover:border-brand-300 disabled:opacity-60"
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
      <DemoEntryStatus pending={enter.isPending} error={enter.isError ? enter.error : null} />
    </Modal>
  )
}

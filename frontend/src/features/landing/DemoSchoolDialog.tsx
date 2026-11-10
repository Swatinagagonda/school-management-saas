import { useMutation } from '@tanstack/react-query'
import { AlertCircle, ArrowRight, BookOpenCheck, GraduationCap, LayoutDashboard, type LucideIcon } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { demoSignIn, type DemoRole } from '@/api/endpoints/auth'
import { Modal } from '@/components/ui/Modal'
import { useAuth } from '@/features/auth/AuthProvider'

/** The three doors into the demo school, and what each one shows. */
const CHOICES: { role: DemoRole; title: string; blurb: string; icon: LucideIcon; tone: string; home: string }[] = [
  { role: 'PRINCIPAL', title: 'Principal', blurb: 'The whole school at a glance: attendance, fees, results and staff.',
    icon: LayoutDashboard, tone: 'bg-brand-100 text-brand-700', home: '/' },
  { role: 'TEACHER', title: 'Teacher', blurb: 'Classes, the register, marks and homework, as a teacher sees them.',
    icon: GraduationCap, tone: 'bg-teal-100 text-teal-700', home: '/' },
  { role: 'PARENT', title: 'Parent', blurb: 'One child’s attendance, homework, results and fees, on the parent portal.',
    icon: BookOpenCheck, tone: 'bg-orange-100 text-orange-700', home: '/portal' },
]

/** Plain words for what can go wrong; the server's own words otherwise. */
function problem(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 503) return 'The demo school is being prepared. Please try again in a few minutes.'
    if (error.status === 429) return 'Too many tries from this connection. Please wait a minute and try again.'
    return error.message
  }
  return 'The demo school could not be opened. Please check your connection and try again.'
}

/**
 * "Try the demo school" (owner, 2026-11-09): choose Principal, Teacher or
 * Parent and look around a made-up school. Read-only: nothing is saved.
 */
export function DemoSchoolDialog({ open, onClose }: { open: boolean; onClose: () => void }) {
  const { acceptSession } = useAuth()
  const navigate = useNavigate()
  const enter = useMutation({
    mutationFn: (choice: (typeof CHOICES)[number]) => demoSignIn(choice.role),
    onSuccess: (session, choice) => {
      acceptSession(session)
      navigate(choice.home, { replace: true })
    },
  })

  return (
    <Modal open={open} onClose={onClose} title="Try the demo school"
      description="A made-up school to look around, with every name and number invented. Nothing you do is saved.">
      <ul className="space-y-3">
        {CHOICES.map((choice) => (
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
      {enter.isError && (
        <p role="alert" className="mt-4 flex items-start gap-2 rounded-xl bg-amber-50 p-3 text-sm text-amber-900 ring-1 ring-amber-200">
          <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          {problem(enter.error)}
        </p>
      )}
    </Modal>
  )
}

import { StepGuide } from '@/components/ui/StepGuide'
import { useAuth } from '@/features/auth/AuthProvider'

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
 * Release results, with the current step marked and the earlier ones ticked. A step the reader may not take is
 * shown greyed, with no link; nothing is hidden or newly allowed. `next` is the one obvious button onwards,
 * carrying what is already chosen. Drawn by the shared {@link StepGuide}.
 */
export function ExamSteps({ current, next }: { current: ExamStep; next?: { label: string; to: string } }) {
  const { can } = useAuth()
  return (
    <StepGuide
      label="Exam steps"
      steps={STEPS.map((step, index) => ({
        label: step.label,
        to: step.to,
        allowed: can(step.permission),
        done: index + 1 < current,
        current: index + 1 === current,
      }))}
      next={next}
    />
  )
}

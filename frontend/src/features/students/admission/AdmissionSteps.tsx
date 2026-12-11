import { StepGuide } from '@/components/ui/StepGuide'
import { useAuth } from '@/features/auth/AuthProvider'
import { canBillAtAdmission } from './admissionPaths'

export type AdmissionStep = 'profile' | 'documents' | 'fees' | 'done'

/**
 * The steps of admitting a student (owner, 2026-11-06): Student profile, Documents, Done, drawn by the shared
 * guide the Exams and Classes screens use. Fees (owner, 2026-12-07) comes right after the profile, before
 * Documents, for whoever makes fee bills or collects fees; the office clerk, who does neither, keeps three steps. Before the student is saved only the first step opens;
 * after, each step links to its own page for this student.
 */
export function AdmissionSteps({ current, studentId }: { current: AdmissionStep; studentId?: string }) {
  const { can } = useAuth()
  const page = (step: string) => (studentId ? `/students/admit/${studentId}/${step}` : '/students/new')
  const steps: { key: AdmissionStep; label: string; to: string }[] = [
    // Back to step 1 opens the saved profile in the admission form (owner, 2026-12-11), for whoever may change it.
    { key: 'profile', label: 'Student profile', to: studentId ? (can('student:update') ? page('profile') : `/students/${studentId}`) : '/students/new' },
    ...(canBillAtAdmission(can) ? [{ key: 'fees' as const, label: 'Fees', to: page('fees') }] : []),
    { key: 'documents', label: 'Documents', to: page('documents') },
    { key: 'done', label: 'Done', to: page('done') },
  ]
  const at = steps.findIndex((step) => step.key === current)
  return (
    <StepGuide
      label="Admission steps"
      steps={steps.map((step, index) => ({
        label: step.label,
        to: step.to,
        // The later steps need the saved student.
        allowed: index === 0 || Boolean(studentId),
        done: index < at,
        current: index === at,
      }))}
    />
  )
}

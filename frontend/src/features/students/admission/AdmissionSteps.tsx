import { StepGuide } from '@/components/ui/StepGuide'

/**
 * The three steps of admitting a student (owner, 2026-11-06): 1 Student profile, 2 Documents, 3 Done, drawn
 * by the shared guide the Exams and Classes screens use. Before the student is saved only step 1 opens;
 * after, each step links to its own page for this student.
 */
export function AdmissionSteps({ current, studentId }: { current: 1 | 2 | 3; studentId?: string }) {
  const steps = [
    { label: 'Student profile', to: studentId ? `/students/${studentId}` : '/students/new' },
    { label: 'Documents', to: studentId ? `/students/admit/${studentId}/documents` : '/students/new' },
    { label: 'Done', to: studentId ? `/students/admit/${studentId}/done` : '/students/new' },
  ]
  return (
    <StepGuide
      label="Admission steps"
      steps={steps.map((step, index) => ({
        label: step.label,
        to: step.to,
        // Documents and Done need the saved student.
        allowed: index === 0 || Boolean(studentId),
        done: index + 1 < current,
        current: index + 1 === current,
      }))}
    />
  )
}

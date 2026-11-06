import { StepGuide } from '@/components/ui/StepGuide'
import { useAuth } from '@/features/auth/AuthProvider'

/**
 * The four steps of adding a staff member (owner, 2026-11-07): 1 Staff profile, 2 Documents, 3 Classes and
 * subjects (teaching staff only), 4 Done, drawn by the shared guide. Documents need the admin or principal
 * (staff_document:manage); Classes and subjects is greyed for non-teaching staff.
 */
export function JoiningSteps({ current, staffId, teaching = true }: { current: 1 | 2 | 3 | 4; staffId?: string; teaching?: boolean }) {
  const { can } = useAuth()
  const at = (path: string) => (staffId ? `/staff/join/${staffId}/${path}` : '/staff/new')
  const steps = [
    { label: 'Staff profile', to: staffId ? `/staff/${staffId}` : '/staff/new', allowed: true },
    { label: 'Documents', to: at('documents'), allowed: Boolean(staffId) && can('staff_document:manage') },
    { label: 'Classes and subjects', to: at('classes'), allowed: Boolean(staffId) && teaching && can('academics:manage') },
    { label: 'Done', to: at('done'), allowed: Boolean(staffId) },
  ]
  return (
    <StepGuide
      label="Steps to add a staff member"
      steps={steps.map((step, index) => ({ ...step, done: index + 1 < current, current: index + 1 === current }))}
    />
  )
}

import { useMutation } from '@tanstack/react-query'
import { BookOpenCheck, GraduationCap, LayoutDashboard, type LucideIcon } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { demoSignIn, type DemoRole } from '@/api/endpoints/auth'
import { useAuth } from '@/features/auth/AuthProvider'

export type DemoChoice = { role: DemoRole; title: string; blurb: string; icon: LucideIcon; tone: string; home: string }

/** The three doors into the demo school, and what each one shows. */
export const DEMO_CHOICES: DemoChoice[] = [
  { role: 'PRINCIPAL', title: 'Principal', blurb: 'The whole school at a glance: attendance, fees, results and staff.',
    icon: LayoutDashboard, tone: 'bg-brand-100 text-brand-700', home: '/' },
  { role: 'TEACHER', title: 'Teacher', blurb: 'Classes, the register, marks and homework, as a teacher sees them.',
    icon: GraduationCap, tone: 'bg-teal-100 text-teal-700', home: '/' },
  { role: 'PARENT', title: 'Parent', blurb: 'One child’s attendance, homework, results and fees, on the parent portal.',
    icon: BookOpenCheck, tone: 'bg-orange-100 text-orange-700', home: '/portal' },
]

/** Plain words for what can go wrong; the server's own words otherwise. */
export function demoProblem(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 503) return 'The demo school is being prepared. Please try again in a few minutes.'
    if (error.status === 429) return 'Too many tries from this connection. Please wait a minute and try again.'
    return error.message
  }
  return 'The demo school could not be opened. Please check your connection and try again.'
}

/** Opens the demo school in one role: used by the dialog and the main page's role cards. */
export function useDemoEntry() {
  const { acceptSession } = useAuth()
  const navigate = useNavigate()
  return useMutation({
    mutationFn: (choice: DemoChoice) => demoSignIn(choice.role),
    onSuccess: (session, choice) => {
      acceptSession(session)
      navigate(choice.home, { replace: true })
    },
  })
}

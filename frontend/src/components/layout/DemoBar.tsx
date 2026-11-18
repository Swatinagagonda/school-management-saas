import { LogOut, Sparkles } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '@/features/auth/AuthProvider'

/**
 * Inside the demo school (owner, 2026-11-09): a thin bar that says it is a
 * demo where nothing is saved, and a way back to the main page. Shown only to
 * an account of the demo school; the server refuses every save there anyway.
 */
export function DemoBar() {
  const { user, signOut } = useAuth()
  const navigate = useNavigate()
  if (!user?.demoSchool) return null
  const leave = async () => {
    await signOut()
    navigate('/', { replace: true })
  }
  return (
    <div role="status" data-demo-bar className="flex flex-wrap items-center justify-center gap-x-3 gap-y-1 bg-violet-700 px-4 py-2 text-center text-sm text-white">
      <span className="inline-flex items-center gap-1.5 font-medium">
        <Sparkles className="size-4" aria-hidden="true" />
        Demo school: look around, nothing is saved
      </span>
      <button
        type="button"
        onClick={() => void leave()}
        className="inline-flex min-h-8 items-center gap-1.5 rounded-md bg-white/15 px-2.5 font-semibold hover:bg-white/25"
      >
        <LogOut className="size-3.5" aria-hidden="true" />
        Leave demo
      </button>
    </div>
  )
}

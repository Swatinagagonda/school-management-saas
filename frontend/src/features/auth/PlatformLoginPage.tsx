import { ArrowLeft, LockKeyhole } from 'lucide-react'
import { Link } from 'react-router-dom'
import { AuthLayout } from '@/components/layout/AuthLayout'
import { SignInForm } from './SignInForm'

/**
 * Platform sign-in (owner, 2026-11-07): the Super Admin's own door, reached
 * from the small lock on the main portal page. Only platform accounts sign in
 * here and only school accounts at the staff page -- the server decides, and
 * either door answers a wrong kind of account exactly like a wrong password.
 * After signing in, straight to the Super Admin home.
 */
export function PlatformLoginPage() {
  return (
    <AuthLayout
      audience="staff"
      title="Platform sign-in"
      description="For the platform operator."
      icon={<LockKeyhole className="size-6" aria-hidden="true" />}
      back={
        <Link to="/" className="inline-flex items-center gap-1.5 text-sm font-medium text-ink-500 hover:text-ink-800">
          <ArrowLeft className="size-4" aria-hidden="true" />
          Back to all portals
        </Link>
      }
    >
      <SignInForm platform emailPlaceholder="you@example.com" />
    </AuthLayout>
  )
}

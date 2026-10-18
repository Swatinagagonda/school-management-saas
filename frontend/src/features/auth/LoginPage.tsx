import { Link } from 'react-router-dom'
import { AuthLayout } from '@/components/layout/AuthLayout'
import { SignInForm } from './SignInForm'

/**
 * Staff sign-in: the office, teachers and accountants.
 *
 * <p>Separate from the family sign-in so each audience meets wording and
 * artwork meant for them. The <em>check</em> is identical -- see
 * {@link SignInForm}. A parent who arrives here still signs in and is sent to
 * the portal, because refusing them by account type would reveal that the
 * address exists and what it is.
 */
export function LoginPage() {
  return (
    <AuthLayout
      audience="staff"
      title="Welcome back"
      description="Sign in to your school workspace."
      footer={
        <div className="space-y-3">
          <p>
            Parent or student?{' '}
            <Link to="/portal/login" className="font-medium text-brand-700 hover:text-brand-800">
              Go to the family portal
            </Link>
          </p>
          <p className="text-ink-400">
            New school?{' '}
            <Link to="/register" className="font-medium text-brand-700 hover:text-brand-800">
              Register your school
            </Link>
          </p>
        </div>
      }
    >
      <SignInForm emailPlaceholder="you@school.edu" />
    </AuthLayout>
  )
}

import { ArrowLeft } from 'lucide-react'
import { Link, useSearchParams } from 'react-router-dom'
import { AuthLayout } from '@/components/layout/AuthLayout'
import { portalFor } from '@/features/landing/portals'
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
  const [params] = useSearchParams()
  // Which card on the landing page opened this. Wording and colour only: the
  // request below is identical whichever it is, and an unrecognised value
  // falls back to the page's own words rather than being trusted.
  const portal = portalFor(params.get('as'), '/login')

  return (
    <AuthLayout
      illustrated
      audience="staff"
      role={portal?.key}
      title={portal?.heading ?? 'Welcome back'}
      description={portal?.subheading ?? 'Sign in to your school workspace.'}
      icon={portal ? <portal.icon className="size-6" aria-hidden="true" /> : undefined}
      iconClassName={portal?.accent}
      back={
        portal ? (
          <Link to="/" className="inline-flex items-center gap-1.5 text-sm font-medium text-ink-500 hover:text-ink-800">
            <ArrowLeft className="size-4" aria-hidden="true" />
            Back to all portals
          </Link>
        ) : undefined
      }
      footer={
        <div className="space-y-3">
          {/* The principal's and the staff's doors point to each other (owner, 2026-11-13). Same check behind both. */}
          {portal?.key === 'principal' && (
            <p>
              Teacher or office staff?{' '}
              <Link to="/login?as=staff" className="font-medium text-brand-700 hover:text-brand-800">
                Go to the staff sign-in
              </Link>
            </p>
          )}
          {portal?.key === 'staff' && (
            <p>
              Principal?{' '}
              <Link to="/login?as=principal" className="font-medium text-brand-700 hover:text-brand-800">
                Go to the principal sign-in
              </Link>
            </p>
          )}
          <p>
            Parent or student?{' '}
            <Link to="/portal/login" className="font-medium text-brand-700 hover:text-brand-800">
              Go to the family portal
            </Link>
          </p>
          <p className="text-ink-500">
            New school?{' '}
            <Link to="/register" className="font-medium text-brand-700 hover:text-brand-800">
              Register your school
            </Link>
          </p>
        </div>
      }
    >
      <SignInForm emailPlaceholder="you@school.edu" submitClassName={portal?.submit} />
    </AuthLayout>
  )
}

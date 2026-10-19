import { ArrowLeft, HeartHandshake } from 'lucide-react'
import { Link, useSearchParams } from 'react-router-dom'
import { AuthLayout } from '@/components/layout/AuthLayout'
import { portalFor } from '@/features/landing/portals'
import { SignInForm } from './SignInForm'

/**
 * Family sign-in: parents and students.
 *
 * <p>Its own address and its own face, so a parent following a link from an
 * SMS is not asked to "sign in to your school workspace" -- wording written
 * for the office is exactly what makes a family think they are in the wrong
 * place.
 *
 * <p>The check behind it is the same one the staff page uses. A member of
 * staff who signs in here is sent to their workspace rather than refused, for
 * the reason given in {@link SignInForm}.
 */
export function PortalLoginPage() {
  const [params] = useSearchParams()
  // Parent or Student, from the card that opened this. Wording and colour
  // only -- see portals.ts.
  const portal = portalFor(params.get('as'), '/portal/login')

  return (
    <AuthLayout
      illustrated
      audience="family"
      icon={
        portal
          ? <portal.icon className="size-6" aria-hidden="true" />
          : <HeartHandshake className="size-6" aria-hidden="true" />
      }
      iconClassName={portal?.accent}
      title={portal?.heading ?? 'Parent & Student Portal'}
      description={portal?.subheading ?? 'Sign in to see attendance, results, fees and school notices.'}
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
          <p>
            Staff member?{' '}
            <Link to="/login" className="font-medium text-brand-700 hover:text-brand-800">
              Go to the staff sign-in
            </Link>
          </p>
          <p className="text-ink-400">
            No login yet? Your school's office creates portal accounts — ask them to send
            yours.
          </p>
        </div>
      }
    >
      <SignInForm
        emailLabel="Email"
        emailPlaceholder="parent@example.com"
        submitLabel="Sign in to the portal"
        submitClassName={portal?.submit}
      />
    </AuthLayout>
  )
}

import { ArrowLeft, HeartHandshake } from 'lucide-react'
import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { AuthLayout } from '@/components/layout/AuthLayout'
import { portalFor } from '@/features/landing/portals'
import { cn } from '@/lib/cn'
import { PhoneSignIn } from './PhoneSignIn'
import { SignInForm } from './SignInForm'

type Way = 'phone' | 'email'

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
 *
 * <p>Two ways in: a code sent to the family's mobile -- first, because some
 * parents cannot type an email and a password -- or email and password.
 * "Switch account" opens it with an email filled in, so then that way.
 */
export function PortalLoginPage() {
  const [params] = useSearchParams()
  // Parent or Student, from the card that opened this. Wording and colour
  // only -- see portals.ts.
  const portal = portalFor(params.get('as'), '/portal/login')
  const [way, setWay] = useState<Way>(params.get('email') ? 'email' : 'phone')

  return (
    <AuthLayout
      illustrated
      audience="family"
      role={portal?.key}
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
          <p className="text-ink-500">
            No login yet? Your school's office creates portal accounts — ask them to send
            yours.
          </p>
        </div>
      }
    >
      <div role="tablist" aria-label="Sign in with" className="mb-5 grid grid-cols-2 gap-1 rounded-lg bg-ink-100 p-1">
        {(['phone', 'email'] as const).map((w) => (
          <button
            key={w}
            type="button"
            role="tab"
            id={`sign-in-${w}`}
            aria-selected={way === w}
            aria-controls={`sign-in-${w}-panel`}
            onClick={() => setWay(w)}
            className={cn(
              'min-h-10 rounded-md px-3 text-sm font-medium',
              way === w ? 'bg-white text-ink-900 shadow-xs' : 'text-ink-600 hover:text-ink-900',
            )}
          >
            {w === 'phone' ? 'Phone number' : 'Email and password'}
          </button>
        ))}
      </div>
      <div role="tabpanel" id={`sign-in-${way}-panel`} aria-labelledby={`sign-in-${way}`}>
        {way === 'phone' ? (
          <PhoneSignIn submitClassName={portal?.submit} />
        ) : (
          <SignInForm
            emailLabel="Email"
            emailPlaceholder="parent@example.com"
            submitLabel="Sign in to the portal"
            submitClassName={portal?.submit}
          />
        )}
      </div>
    </AuthLayout>
  )
}

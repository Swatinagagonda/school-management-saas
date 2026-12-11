import { Link } from 'react-router-dom'

/**
 * The public sign-up is closed (owner, 2026-12-07, "a"): EasyFlowSchool adds each school and gives its principal
 * their sign-in; the principal then adds admins and staff. This page answers an old "Register" link.
 */
export function RegistrationClosedPage() {
  return (
    <main className="mx-auto flex min-h-screen max-w-lg flex-col justify-center gap-4 px-6 text-center">
      <h1 className="text-2xl font-semibold text-ink-950">Bring your school to EasyFlowSchool</h1>
      <p className="text-ink-700">
        We set up each school for you and give your principal their sign-in. Your principal then adds the school&apos;s
        details, admins and staff.
      </p>
      <div className="flex flex-wrap justify-center gap-3">
        <Link to="/#contact" className="inline-flex min-h-11 items-center rounded-lg bg-brand-600 px-5 font-medium text-white hover:bg-brand-700">
          Contact us
        </Link>
        <Link to="/login" className="inline-flex min-h-11 items-center rounded-lg px-5 font-medium text-brand-700 ring-1 ring-brand-200 hover:bg-brand-50">
          Sign in
        </Link>
      </div>
    </main>
  )
}

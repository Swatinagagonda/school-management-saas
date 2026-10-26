import { ArrowLeft, TriangleAlert } from 'lucide-react'
import { useEffect, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { ThemeToggle } from '@/components/ui/ThemeToggle'
import { BrandLockup, BRAND_NAME } from '@/features/landing/brand'
import { CONTACT } from '@/features/landing/content'

/**
 * The privacy notice and the terms of use: DRAFTS, written in plain English
 * for parents and schools, to be reviewed by a lawyer before launch. They
 * describe what the product actually does today. Square-bracketed text marks
 * a decision the owner has not made yet; it must be filled in, not guessed.
 *
 * A plain background: the drawn artwork belongs to the landing and sign-in
 * pages only.
 */

const REVIEWED = 'Draft of 23 October 2026'

function LegalLayout({ title, children }: { title: string; children: ReactNode }) {
  useEffect(() => {
    const before = document.title
    document.title = `${title} (draft) · ${BRAND_NAME}`
    return () => {
      document.title = before
    }
  }, [title])

  return (
    <div className="min-h-dvh bg-white text-ink-900">
      <a
        href="#main"
        className="sr-only z-50 rounded-lg bg-white px-4 py-2 text-sm font-semibold text-brand-800 shadow-lg ring-2 ring-brand-600 focus:not-sr-only focus:fixed focus:left-3 focus:top-3"
      >
        Skip to content
      </a>
      <header className="border-b border-ink-200/70">
        <div className="mx-auto flex h-16 max-w-3xl items-center justify-between gap-3 px-4 sm:px-6">
          <Link to="/" aria-label={`${BRAND_NAME}, home`} className="rounded-lg">
            <BrandLockup />
          </Link>
          <span className="flex items-center gap-1">
          <ThemeToggle />
          <Link to="/" className="inline-flex items-center gap-1.5 rounded-lg px-2 py-2 text-sm font-medium text-ink-700 hover:bg-ink-100 hover:text-ink-950">
            <ArrowLeft className="size-4" aria-hidden="true" />
            Home
          </Link>
          </span>
        </div>
      </header>

      <main id="main" tabIndex={-1} className="mx-auto max-w-3xl px-4 py-10 outline-none sm:px-6 sm:py-14">
        <div role="note" className="flex gap-3 rounded-xl bg-amber-50 p-4 text-sm text-amber-950 ring-1 ring-amber-300">
          <TriangleAlert className="mt-0.5 size-5 shrink-0 text-amber-700" aria-hidden="true" />
          <p>
            <strong>Draft, to be reviewed by a lawyer.</strong> This is not yet a final legal document. Text in
            [square brackets] is a decision still to be made.
          </p>
        </div>
        <h1 className="mt-8 text-3xl font-bold tracking-tight text-ink-950 sm:text-4xl">{title}</h1>
        <p className="mt-2 text-sm text-ink-600">{REVIEWED}</p>
        <div className="legal mt-8 space-y-8 text-base leading-relaxed text-ink-800 [&_h2]:text-xl [&_h2]:font-semibold [&_h2]:text-ink-950 [&_h3]:mt-4 [&_h3]:font-semibold [&_h3]:text-ink-950 [&_li]:mt-1.5 [&_p]:mt-3 [&_ul]:mt-3 [&_ul]:list-disc [&_ul]:pl-6 [&_a]:font-medium [&_a]:text-brand-700 [&_a]:underline [&_a]:underline-offset-2">
          {children}
        </div>
      </main>

      <footer className="border-t border-ink-200/70">
        <nav aria-label="Legal" className="mx-auto flex max-w-3xl flex-wrap gap-x-6 gap-y-2 px-4 py-6 text-sm text-ink-700 sm:px-6">
          <Link to="/" className="hover:text-ink-950">Home</Link>
          <Link to="/privacy" className="hover:text-ink-950">Privacy notice</Link>
          <Link to="/terms" className="hover:text-ink-950">Terms of use</Link>
        </nav>
      </footer>
    </div>
  )
}

export function PrivacyPage() {
  return (
    <LegalLayout title="Privacy notice">
      <section aria-labelledby="p-short">
        <h2 id="p-short">In short</h2>
        <ul>
          <li>Your school decides what is recorded about its students, parents and staff. We store and process it for the school, and for nothing else.</li>
          <li>We do not sell personal data. We do not show advertising. We do not track, monitor or profile children, or aim anything at them.</li>
          <li>Each school’s data is kept apart from every other school’s, and each person sees only what their role allows.</li>
          <li>A parent can ask to see, correct or delete their child’s data, or withdraw consent.</li>
        </ul>
      </section>

      <section aria-labelledby="p-who">
        <h2 id="p-who">Who is responsible</h2>
        <p>
          Under India’s Digital Personal Data Protection Act, 2023 (the “DPDP Act”), the <strong>school</strong> is the
          Data Fiduciary for the records it keeps in {BRAND_NAME}: it decides why and how they are used.
          <strong> {BRAND_NAME}</strong> [legal name and registered address of the company] acts as the school’s Data
          Processor: we process that data only on the school’s instructions, under our agreement with the school.
        </p>
        <p>
          For the data we collect for ourselves — for example the book-a-demo form on our homepage, and the
          administrator who registers a school — {BRAND_NAME} is the Data Fiduciary.
        </p>
      </section>

      <section aria-labelledby="p-what">
        <h2 id="p-what">What is recorded</h2>
        <h3>About students</h3>
        <p>
          Name, date of birth, gender, photo (if the school adds one), admission number, class, section and roll
          number, address, attendance, marks, results, fees and payments, and the notes a school keeps for
          admission. The school decides which of the optional details to fill in.
        </p>
        <h3>About parents and guardians</h3>
        <p>
          Name, relationship to the child, phone number, email and address, who may collect the child, and
          whether they agree to messages by SMS or WhatsApp.
        </p>
        <h3>About staff</h3>
        <p>Name, contact details, photo, role, joining date, attendance and check-in times, salary and loans.</p>
        <h3>When someone signs in</h3>
        <p>
          Email and a password (stored only as a one-way hash, never readable), the time of sign-in, and the
          device’s internet address and browser, kept to protect the account. When a staff member checks in with a
          QR card, the school may require the phone’s location or network at that moment; the location and
          address recorded with that check-in are kept with it, so the school can verify it. We do not track
          where a phone goes at any other time.
        </p>
        <h3>The book-a-demo form</h3>
        <p>Your name, school, city, phone and email, so we can contact you about a demo.</p>
      </section>

      <section aria-labelledby="p-children">
        <h2 id="p-children">Children’s data</h2>
        <p>
          The DPDP Act treats everyone under 18 as a child. A child’s personal data may be processed only with the
          verifiable consent of a parent or lawful guardian, except where the law allows otherwise for educational
          institutions. Because the school is the Data Fiduciary, the school obtains that consent, usually at
          admission. {BRAND_NAME} will provide the school with [the means to record each parent’s consent and its
          purpose — to be built before the Rules’ consent provisions apply].
        </p>
        <p>Whatever the law allows, we do not:</p>
        <ul>
          <li>track or monitor children’s behaviour, or build profiles of them;</li>
          <li>show advertising, to children or anyone else;</li>
          <li>use children’s data for any purpose other than running their school.</li>
        </ul>
        <p>
          [Lawyer to confirm: the exemptions the DPDP Rules, 2025 give educational institutions, their scope, and
          the dates from which each provision applies.]
        </p>
      </section>

      <section aria-labelledby="p-use">
        <h2 id="p-use">How it is used</h2>
        <ul>
          <li>to run the school: admissions, attendance, timetables, exams and results, fees, salary and notices;</li>
          <li>to let parents and students see their own records in the portal;</li>
          <li>to send the messages the school chooses, such as an absence alert or a fee receipt, by SMS or WhatsApp where the parent has not opted out;</li>
          <li>to keep accounts secure and to investigate misuse;</li>
          <li>to answer a demo request.</li>
        </ul>
      </section>

      <section aria-labelledby="p-share">
        <h2 id="p-share">Who it is shared with</h2>
        <p>
          Inside a school, only people whose role needs it: a teacher sees their classes, the accountant the
          fees, a parent only their own children. Outside the school, only these service providers, each bound to
          use the data only for that service:
        </p>
        <ul>
          <li>[Hosting provider and the country where data is stored];</li>
          <li>Razorpay, when a parent pays a fee online through the school’s own Razorpay account (online payment is in testing);</li>
          <li>[SMS and WhatsApp provider], when the school turns on parent alerts (in testing);</li>
          <li>[Email provider], to send password-reset links.</li>
        </ul>
        <p>We share data with authorities only when the law requires it.</p>
      </section>

      <section aria-labelledby="p-protect">
        <h2 id="p-protect">How it is protected</h2>
        <ul>
          <li>Each school’s data is kept apart by the database itself.</li>
          <li>Access depends on role; a parent can reach only their own children.</li>
          <li>Passwords are stored as one-way hashes; payment keys are stored encrypted.</li>
          <li>Repeated wrong passwords pause sign-in; reset links work once and expire within 30 minutes.</li>
          <li>Changes to a person’s role, and corrections to published marks, are recorded.</li>
        </ul>
        <p>[Backups: describe once automated backups and a tested restore are in place.]</p>
      </section>

      <section aria-labelledby="p-keep">
        <h2 id="p-keep">How long it is kept</h2>
        <p>
          A school’s records are kept while the school uses {BRAND_NAME}, for as long as the school needs them for
          its purposes and as the law requires. When a school leaves, [we return its data and delete it within
          N days — to be decided]. Demo requests are kept for [period to be decided].
        </p>
      </section>

      <section aria-labelledby="p-rights">
        <h2 id="p-rights">Your rights</h2>
        <p>Under the DPDP Act you may ask:</p>
        <ul>
          <li>for a summary of the personal data held about you or your child, and how it is used;</li>
          <li>for it to be corrected, completed or brought up to date;</li>
          <li>for it to be erased, where it is no longer needed and the law does not require it to be kept;</li>
          <li>to withdraw consent, as easily as it was given;</li>
          <li>to name someone to act for you if you cannot.</li>
        </ul>
        <p>
          Please ask your child’s school first: the school holds the records. You can also write to us and we will
          pass it to the school and help it answer. If you are not satisfied, you may complain to the Data
          Protection Board of India.
        </p>
      </section>

      <section aria-labelledby="p-breach">
        <h2 id="p-breach">If something goes wrong</h2>
        <p>
          If personal data is exposed, we will tell the affected school without delay, help it inform the people
          affected and the Data Protection Board as the law requires, and explain what happened and what we did.
        </p>
      </section>

      <section aria-labelledby="p-contact">
        <h2 id="p-contact">Contact</h2>
        <p>
          [Grievance officer’s name], {BRAND_NAME}, [address]. Email{' '}
          <a href={`mailto:${CONTACT.email}`}>{CONTACT.email}</a> [placeholder address, to be replaced].
        </p>
      </section>
    </LegalLayout>
  )
}

export function TermsPage() {
  return (
    <LegalLayout title="Terms of use">
      <section aria-labelledby="t-about">
        <h2 id="t-about">About these terms</h2>
        <p>
          These terms cover the use of {BRAND_NAME} by a school and by the people the school gives a sign-in:
          its staff, parents and students. The school’s own agreement with {BRAND_NAME} [subscription agreement, to
          be written] covers price, payment and service levels, and comes first where the two differ.
        </p>
      </section>

      <section aria-labelledby="t-accounts">
        <h2 id="t-accounts">Accounts</h2>
        <ul>
          <li>The school creates the sign-ins for its staff, parents and students, and decides what each role may see and do.</li>
          <li>Keep your password to yourself. Tell your school straight away if you think someone else has used your account.</li>
          <li>A sign-in is for one person. Do not share it, and do not use someone else’s.</li>
        </ul>
      </section>

      <section aria-labelledby="t-school">
        <h2 id="t-school">The school’s responsibilities</h2>
        <ul>
          <li>to have a lawful basis for the data it records, including a parent’s consent for a child’s data where the law requires it;</li>
          <li>to keep its records accurate, and to answer parents’ requests about their children’s data;</li>
          <li>to give sign-ins only to people who should have them, and to remove them when people leave;</li>
          <li>to use its own Razorpay account and messaging provider, where it turns those on, under those providers’ terms.</li>
        </ul>
      </section>

      <section aria-labelledby="t-use">
        <h2 id="t-use">Acceptable use</h2>
        <p>Do not:</p>
        <ul>
          <li>try to reach another school’s data, or another family’s;</li>
          <li>try to break, overload or get round the security of the service;</li>
          <li>upload anything unlawful, or anything you have no right to share;</li>
          <li>use the service to send messages the recipients have not agreed to.</li>
        </ul>
      </section>

      <section aria-labelledby="t-data">
        <h2 id="t-data">The school’s data</h2>
        <p>
          The school’s records belong to the school. We use them only to provide the service, as described in our{' '}
          <Link to="/privacy">privacy notice</Link>. The school can export student lists and reports to Excel at any time.
        </p>
      </section>

      <section aria-labelledby="t-service">
        <h2 id="t-service">The service</h2>
        <ul>
          <li>Features marked “in testing” on our homepage may change or be unavailable.</li>
          <li>We work to keep the service available and correct, but it is provided [as is / with the service levels in the school’s agreement — to be decided].</li>
          <li>We may change these terms; we will tell schools before a change takes effect.</li>
        </ul>
      </section>

      <section aria-labelledby="t-law">
        <h2 id="t-law">Law and disputes</h2>
        <p>These terms are governed by the laws of India. [Courts of jurisdiction — to be decided.]</p>
      </section>

      <section aria-labelledby="t-contact">
        <h2 id="t-contact">Contact</h2>
        <p>
          {BRAND_NAME}, [address]. Email <a href={`mailto:${CONTACT.email}`}>{CONTACT.email}</a> [placeholder
          address, to be replaced].
        </p>
      </section>
    </LegalLayout>
  )
}

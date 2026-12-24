import { useMutation, useQuery } from '@tanstack/react-query'
import { CheckCircle2 } from 'lucide-react'
import { useId, useState, type ReactNode } from 'react'
import { useParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { applyLogoUrl, fetchApplyPage, RESUME_ACCEPT, RESUME_MAX_BYTES, sendApplication } from '@/api/endpoints/hiring'
import type { StaffType } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Skeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { errorText } from '@/features/students/useStudentPdfs'
import { cn } from '@/lib/cn'
import { Required, RequiredNote } from './Required'
import { STAFF_TYPES } from './hiringShared'

function Frame({ children }: { children: ReactNode }) {
  return (
    <div className="flex min-h-dvh items-start justify-center bg-canvas px-4 py-10">
      <main className="w-full max-w-xl rounded-2xl border border-ink-200 bg-white p-6 shadow-sm">{children}</main>
    </div>
  )
}

/**
 * A school's apply link (owner, 2026-12-16, step A2): no sign-in, the link is the key. The candidate reads the
 * school's notice (DPDP), fills the form and sends it; the school sees an Applied candidate. Only the school, its open
 * posts and its notice are shown; nothing about anyone else.
 */
export function ApplyPage() {
  const { code = '' } = useParams()
  const ids = {
    first: useId(), last: useId(), phone: useId(), email: useId(), post: useId(), type: useId(), qualification: useId(),
    years: useId(), resume: useId(), agreed: useId(), keep: useId(), website: useId(),
  }
  const page = useQuery({ queryKey: ['apply', code], queryFn: () => fetchApplyPage(code), retry: false })
  const [form, setForm] = useState({
    firstName: '', lastName: '', phone: '', email: '', post: '', staffType: '' as StaffType | '', qualification: '',
    experienceYears: '', website: '',
  })
  const [agreed, setAgreed] = useState(false)
  const [keepOnFile, setKeepOnFile] = useState(false)
  const [resume, setResume] = useState<File | null>(null)
  const [resumeError, setResumeError] = useState<string | null>(null)
  const [logoOk, setLogoOk] = useState(true)
  const set = (key: keyof typeof form) => (e: { target: { value: string } }) => setForm((f) => ({ ...f, [key]: e.target.value }))

  const years = form.experienceYears.trim()
  const yearsOk = years === '' || (/^\d{1,2}$/.test(years) && Number(years) <= 60)
  const ready = form.firstName.trim() && form.lastName.trim() && form.phone.trim() && form.post && form.staffType
    && yearsOk && !resumeError && agreed
  const send = useMutation({
    mutationFn: () => sendApplication(code, {
      firstName: form.firstName.trim(), lastName: form.lastName.trim(), phone: form.phone.trim(),
      email: form.email.trim() || undefined, post: form.post, staffType: form.staffType as StaffType,
      qualification: form.qualification.trim() || undefined, experienceYears: years === '' ? undefined : Number(years),
      agreed, keepOnFile, website: form.website, resume,
    }),
  })

  const pickResume = (file: File | null) => {
    setResumeError(null)
    setResume(null)
    if (!file) return
    if (!/\.(pdf|docx)$/i.test(file.name)) { setResumeError('Choose a PDF or a Word file (.docx).'); return }
    if (file.size > RESUME_MAX_BYTES) { setResumeError('A resume can be at most 5 MB.'); return }
    setResume(file)
  }

  if (page.isPending) {
    return <Frame><Skeleton className="h-64 w-full" /></Frame>
  }
  if (page.isError) {
    return (
      <Frame>
        <h1 className="text-lg font-semibold text-ink-900">This application link is not open</h1>
        <p className="mt-2 text-sm text-ink-600">
          {page.error instanceof ApiError && page.error.status === 429
            ? 'Too many tries. Please wait a minute and try again.'
            : 'The school may have closed it or made a new one. Please ask the school for the current link.'}
        </p>
      </Frame>
    )
  }
  const p = page.data
  if (send.isSuccess) {
    return (
      <Frame>
        <div className="flex flex-col items-center py-6 text-center">
          <CheckCircle2 className="size-12 text-success-600" aria-hidden="true" />
          <h1 className="mt-3 text-lg font-semibold text-ink-900">Application sent</h1>
          <p className="mt-2 text-sm text-ink-600">{send.data.message}</p>
          <p className="mt-1 text-sm text-ink-500">{p.schoolName}</p>
        </div>
      </Frame>
    )
  }

  return (
    <Frame>
      <header className="flex items-center gap-3">
        {p.hasLogo && logoOk && (
          <img src={applyLogoUrl(code)} alt="" className="size-14 rounded-lg object-contain" onError={() => setLogoOk(false)} />
        )}
        <div>
          <p className="text-sm font-semibold text-ink-500">{p.schoolName}</p>
          <h1 className="text-xl font-semibold text-ink-900">Apply for a job</h1>
        </div>
      </header>

      <form className="mt-5 space-y-3" onSubmit={(e) => { e.preventDefault(); if (ready) send.mutate() }} noValidate>
        {send.isError && (
          <Alert tone="danger">
            {send.error instanceof ApiError && send.error.status === 429
              ? 'Too many tries. Please wait a minute and try again.'
              : errorText(send.error, 'Your application could not be sent. Please try again.')}
          </Alert>
        )}
        <RequiredNote />
        <div className="grid gap-3 sm:grid-cols-2">
          <label htmlFor={ids.post} className="text-sm font-medium text-ink-800 sm:col-span-2">Post you are applying for<Required />
            <select id={ids.post} aria-required="true" value={form.post} onChange={set('post')} className={cn(fieldStyles, 'mt-1')}>
              <option value="">Choose</option>
              {p.openPosts.map((post) => <option key={post} value={post}>{post}</option>)}
            </select>
          </label>
          <label htmlFor={ids.first} className="text-sm font-medium text-ink-800">First name<Required />
            <input id={ids.first} aria-required="true" autoComplete="given-name" value={form.firstName} maxLength={80} onChange={set('firstName')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.last} className="text-sm font-medium text-ink-800">Last name<Required />
            <input id={ids.last} aria-required="true" autoComplete="family-name" value={form.lastName} maxLength={80} onChange={set('lastName')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.phone} className="text-sm font-medium text-ink-800">Phone<Required />
            <input id={ids.phone} aria-required="true" type="tel" inputMode="tel" autoComplete="tel" value={form.phone} maxLength={30} onChange={set('phone')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.email} className="text-sm font-medium text-ink-800">Email (if any)
            <input id={ids.email} type="email" autoComplete="email" value={form.email} maxLength={255} onChange={set('email')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.type} className="text-sm font-medium text-ink-800">Type of job<Required />
            <select id={ids.type} aria-required="true" value={form.staffType} onChange={set('staffType')} className={cn(fieldStyles, 'mt-1')}>
              <option value="">Choose</option>
              {STAFF_TYPES.map((t) => <option key={t.value} value={t.value}>{t.label}</option>)}
            </select>
          </label>
          <label htmlFor={ids.years} className="text-sm font-medium text-ink-800">Years of experience (if any)
            <input id={ids.years} inputMode="numeric" value={form.experienceYears} maxLength={2} onChange={set('experienceYears')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.qualification} className="text-sm font-medium text-ink-800 sm:col-span-2">Qualification (if any)
            <input id={ids.qualification} value={form.qualification} maxLength={200} placeholder="M.Sc., B.Ed." onChange={set('qualification')} className={cn(fieldStyles, 'mt-1')} />
          </label>
        </div>
        {!yearsOk && <p className="text-xs text-danger-600">Years of experience must be a whole number from 0 to 60.</p>}
        <label htmlFor={ids.resume} className="block text-sm font-medium text-ink-800">Resume (if any)
          <input id={ids.resume} type="file" accept={RESUME_ACCEPT} onChange={(e) => pickResume(e.target.files?.[0] ?? null)}
            className="mt-1 block w-full text-sm text-ink-700 file:mr-3 file:rounded-lg file:border-0 file:bg-ink-100 file:px-3 file:py-2 file:text-sm file:font-medium file:text-ink-800 hover:file:bg-ink-200" />
        </label>
        <p className="text-xs text-ink-500">A PDF or Word (.docx) file, up to 5 MB.</p>
        {resumeError && <p className="text-xs text-danger-600">{resumeError}</p>}

        {/* The spam trap: hidden from people, filled only by robots. */}
        <div aria-hidden="true" className="absolute -left-[9999px] h-px w-px overflow-hidden">
          <label htmlFor={ids.website}>Website
            <input id={ids.website} tabIndex={-1} autoComplete="off" value={form.website} onChange={set('website')} />
          </label>
        </div>

        <section aria-labelledby={`${ids.agreed}-title`} className="rounded-lg border border-ink-200 p-3">
          <h2 id={`${ids.agreed}-title`} className="text-sm font-semibold text-ink-900">{p.notice.title}</h2>
          <ul className="mt-2 list-disc space-y-1 pl-5 text-xs text-ink-700">
            {p.notice.points.map((point) => <li key={point}>{point}</li>)}
          </ul>
          <label htmlFor={ids.agreed} className="mt-3 flex items-start gap-2 text-sm text-ink-800">
            <input id={ids.agreed} type="checkbox" aria-required="true" checked={agreed} onChange={(e) => setAgreed(e.target.checked)} className="mt-0.5 size-4" />
            <span>{p.notice.agreement}<Required /></span>
          </label>
          <label htmlFor={ids.keep} className="mt-2 flex items-start gap-2 text-sm text-ink-800">
            <input id={ids.keep} type="checkbox" checked={keepOnFile} onChange={(e) => setKeepOnFile(e.target.checked)} className="mt-0.5 size-4" />
            <span>Keep my details on file for future openings too (optional).</span>
          </label>
        </section>

        <Button type="submit" className="w-full" disabled={!ready} isLoading={send.isPending}>Send application</Button>
      </form>
    </Frame>
  )
}

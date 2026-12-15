import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Award as AwardIcon, CheckCircle2, Printer } from 'lucide-react'
import { useId, useState } from 'react'
import { fetchSections } from '@/api/endpoints/academics'
import {
  certificateTitle, downloadCertificates, issueCertificates, KIND_LABELS, MAX_AWARD_NAME, MAX_LINE, type Award, type Certificate, type CertificateKind,
} from '@/api/endpoints/certificates'
import { fetchStudents } from '@/api/endpoints/students'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { Modal } from '@/components/ui/Modal'
import { EmptyState, Skeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { errorText } from '@/features/students/useStudentPdfs'
import { cn } from '@/lib/cn'

/** The awards offered here; 100% Attendance comes next (step C3), suggested from the attendance records. */
const AWARDS: { kind: CertificateKind; note: string }[] = [
  { kind: 'STUDENT_OF_CLASS', note: 'The class teacher’s choice for the term or the year.' },
  { kind: 'ACADEMIC_EXCELLENCE', note: 'For excellence in studies.' },
  { kind: 'MOST_IMPROVED', note: 'For the most improvement in studies and conduct.' },
  { kind: 'GOOD_CITIZENSHIP', note: 'For kindness, responsibility and respect for others.' },
  { kind: 'CUSTOM', note: 'Name the award yourself, for example "Best Science Project".' },
]

/**
 * Certificates › Issue (owner, 2026-12-13, step C2): choose the award, the class, then the students; review the list,
 * and only on Confirm are they issued, each with its own serial. Then print them all at once. Nothing is issued
 * without Confirm. Never a QR code or a barcode on a certificate.
 */
export function CertificatesIssuePage() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const ids = { section: useId(), from: useId(), to: useId(), reason: useId(), title: useId() }
  const [kind, setKind] = useState<CertificateKind>('STUDENT_OF_CLASS')
  const [title, setTitle] = useState('')
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const [reason, setReason] = useState('')
  const [sectionId, setSectionId] = useState('')
  const [picked, setPicked] = useState<Set<string>>(new Set())
  const [own, setOwn] = useState<Record<string, string>>({})
  const [reviewing, setReviewing] = useState(false)
  const [done, setDone] = useState<Certificate[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  const sections = useQuery({ queryKey: ['sections'], queryFn: fetchSections })
  const students = useQuery({
    queryKey: ['certificates', 'students', sectionId],
    queryFn: () => fetchStudents({ sectionId, status: 'ACTIVE', size: 100, sort: 'firstName,asc' }),
    enabled: Boolean(sectionId),
  })
  const list = students.data?.content ?? []
  const chosen = list.filter((s) => picked.has(s.id))
  const award = kind === 'CUSTOM' ? title.trim() : KIND_LABELS[kind]
  const heading = award ? certificateTitle(kind, award) : ''
  const periodHalf = Boolean(from) !== Boolean(to)
  const ready = chosen.length > 0 && award.length > 0 && !periodHalf && (!from || !to || to >= from)

  const issue = useMutation({
    mutationFn: () => issueCertificates(chosen.map((s): Award => ({
      studentId: s.id,
      kind,
      title: kind === 'CUSTOM' ? title.trim() : undefined,
      reason: (own[s.id] ?? '').trim() || reason.trim() || undefined,
      periodFrom: from || undefined,
      periodTo: to || undefined,
    }))),
    onSuccess: (issued) => {
      setReviewing(false)
      setDone(issued)
      setPicked(new Set())
      setOwn({})
      void queryClient.invalidateQueries({ queryKey: ['certificates'] })
      toast.success(issued.length === 1 ? 'The certificate is issued.' : `${issued.length} certificates are issued.`)
    },
    onError: (err) => { setReviewing(false); setError(errorText(err, 'Nothing was issued.')) },
  })
  const print = useMutation({
    mutationFn: (certs: Certificate[]) => downloadCertificates(certs.map((c) => c.id)),
    onError: (err) => setError(errorText(err, 'The certificates could not be printed.')),
  })

  const toggle = (id: string) => setPicked((now) => {
    const next = new Set(now)
    if (next.has(id)) next.delete(id)
    else next.add(id)
    return next
  })

  if (done) {
    return (
      <PageContainer>
        <PageHeader title="Issue certificates" description="Choose the award and the students; nothing is issued until you confirm." />
        <Card>
          <CardBody className="space-y-4">
            <p className="flex items-center gap-2 text-base font-semibold text-success-700">
              <CheckCircle2 className="size-5" aria-hidden="true" />
              {done.length === 1 ? 'One certificate issued.' : `${done.length} certificates issued.`}
            </p>
            {error && <Alert tone="danger">{error}</Alert>}
            <ul className="divide-y divide-ink-100 rounded-lg border border-ink-200" aria-label="Issued">
              {done.map((c) => (
                <li key={c.id} className="flex flex-wrap items-center justify-between gap-2 px-4 py-2 text-sm">
                  <span className="font-medium text-ink-900">{c.studentName}</span>
                  <span className="text-ink-600">{certificateTitle(c.kind, c.title)} · {c.serial}</span>
                </li>
              ))}
            </ul>
            <div className="flex flex-wrap gap-2">
              <Button leftIcon={<Printer className="size-4" aria-hidden="true" />} isLoading={print.isPending}
                onClick={() => { setError(null); print.mutate(done) }}>
                {done.length === 1 ? 'Print the certificate' : `Print all ${done.length}`}
              </Button>
              <Button variant="secondary" onClick={() => { setDone(null); setError(null) }}>Issue more</Button>
            </div>
          </CardBody>
        </Card>
      </PageContainer>
    )
  }

  return (
    <PageContainer>
      <PageHeader title="Issue certificates" description="Choose the award and the students; nothing is issued until you confirm." />
      {error && <Alert tone="danger" className="mb-4">{error}</Alert>}
      <div className="grid gap-6 lg:grid-cols-[minmax(0,22rem)_minmax(0,1fr)]">
        <Card className="h-fit">
          <CardHeader title="1. The award" />
          <CardBody className="space-y-4">
            <div role="radiogroup" aria-label="Award" className="space-y-2">
              {AWARDS.map((a) => (
                <button key={a.kind} type="button" role="radio" aria-checked={kind === a.kind}
                  onClick={() => setKind(a.kind)}
                  className={cn('flex w-full items-start gap-3 rounded-lg border px-3 py-2 text-left',
                    kind === a.kind ? 'border-brand-500 bg-brand-50' : 'border-ink-200 hover:bg-ink-50')}>
                  <AwardIcon className={cn('mt-0.5 size-4 shrink-0', kind === a.kind ? 'text-brand-600' : 'text-ink-400')} aria-hidden="true" />
                  <span>
                    <span className="block text-sm font-semibold text-ink-900">{KIND_LABELS[a.kind]}</span>
                    <span className="block text-xs text-ink-600">{a.note}</span>
                  </span>
                </button>
              ))}
            </div>
            {kind === 'CUSTOM' && (
              <label htmlFor={ids.title} className="block text-sm font-medium text-ink-800">
                Name of the award
                <input id={ids.title} value={title} maxLength={MAX_AWARD_NAME} onChange={(e) => setTitle(e.target.value)}
                  placeholder="Best Science Project" className={cn(fieldStyles, 'mt-1')} />
                <span className="mt-1 block text-xs text-ink-500">{title.length} of {MAX_AWARD_NAME} letters</span>
              </label>
            )}
            {heading && (
              <p className="rounded-lg bg-ink-50 px-3 py-2 text-sm text-ink-700">
                Title on the certificate: <span className="font-semibold text-ink-900">{heading}</span>
              </p>
            )}
            <fieldset>
              <legend className="text-sm font-medium text-ink-800">For a period (if you like)</legend>
              <div className="mt-1 grid grid-cols-2 gap-2">
                <label htmlFor={ids.from} className="text-xs text-ink-600">From
                  <input id={ids.from} type="date" value={from} onChange={(e) => setFrom(e.target.value)} className={cn(fieldStyles, 'mt-1')} />
                </label>
                <label htmlFor={ids.to} className="text-xs text-ink-600">To
                  <input id={ids.to} type="date" value={to} onChange={(e) => setTo(e.target.value)} className={cn(fieldStyles, 'mt-1')} />
                </label>
              </div>
              {periodHalf && <p className="mt-1 text-xs text-danger-600">Give both dates, or neither.</p>}
            </fieldset>
            <label htmlFor={ids.reason} className="block text-sm font-medium text-ink-800">
              One short line for every certificate (if you like)
              <textarea id={ids.reason} value={reason} maxLength={MAX_LINE} rows={2} onChange={(e) => setReason(e.target.value)}
                placeholder="for achieving 100% attendance during the academic year 2026-27" className={cn(fieldStyles, 'mt-1 h-auto py-2')} />
            </label>
          </CardBody>
        </Card>

        <Card>
          <CardHeader title="2. The students" description="Choose a class, then tick the students. You can give anyone their own line." />
          <CardBody className="space-y-3">
            <label htmlFor={ids.section} className="block max-w-sm text-sm font-medium text-ink-800">
              Class and section
              <select id={ids.section} value={sectionId} className={cn(fieldStyles, 'mt-1')}
                onChange={(e) => { setSectionId(e.target.value); setPicked(new Set()); setOwn({}) }}>
                <option value="">Choose…</option>
                {(sections.data ?? []).map((s) => <option key={s.id} value={s.id}>{s.displayName}</option>)}
              </select>
            </label>
            {sectionId && students.isPending && <Skeleton className="h-40 w-full" />}
            {sectionId && students.isError && <Alert tone="danger">{errorText(students.error, 'The students could not be loaded.')}</Alert>}
            {sectionId && students.data && list.length === 0 && <EmptyState title="No current students in this class" />}
            {list.length > 0 && (
              <>
                <div className="flex items-center justify-between text-sm">
                  <label className="flex items-center gap-2">
                    <input type="checkbox" checked={chosen.length === list.length}
                      onChange={(e) => setPicked(e.target.checked ? new Set(list.map((s) => s.id)) : new Set())} />
                    Tick all ({list.length})
                  </label>
                  <span className="text-ink-600">{chosen.length} chosen</span>
                </div>
                <ul className="max-h-[28rem] divide-y divide-ink-100 overflow-y-auto rounded-lg border border-ink-200" aria-label="Students">
                  {list.map((s) => (
                    <li key={s.id} className="flex flex-wrap items-center gap-3 px-3 py-2">
                      <label className="flex min-w-48 flex-1 items-center gap-2 text-sm">
                        <input type="checkbox" checked={picked.has(s.id)} onChange={() => toggle(s.id)} />
                        <span className="font-medium text-ink-900">{s.fullName}</span>
                        <span className="text-xs text-ink-500">{s.admissionNumber}</span>
                      </label>
                      {picked.has(s.id) && (
                        <input aria-label={`Own line for ${s.fullName}`} value={own[s.id] ?? ''} maxLength={MAX_LINE}
                          placeholder={reason.trim() ? 'Same line as above' : 'Own line (if you like)'}
                          onChange={(e) => setOwn((o) => ({ ...o, [s.id]: e.target.value }))}
                          className={cn(fieldStyles, 'h-9 max-w-xs flex-1 text-sm')} />
                      )}
                    </li>
                  ))}
                </ul>
              </>
            )}
            <div className="flex justify-end border-t border-ink-100 pt-3">
              <Button disabled={!ready} onClick={() => { setError(null); setReviewing(true) }}>
                {chosen.length === 0 ? 'Review' : `Review ${chosen.length} ${chosen.length === 1 ? 'certificate' : 'certificates'}`}
              </Button>
            </div>
          </CardBody>
        </Card>
      </div>

      <Modal open={reviewing} onClose={() => setReviewing(false)} size="md"
        title={`Issue ${chosen.length} ${chosen.length === 1 ? 'certificate' : 'certificates'}?`}
        description={`${heading}${from && to ? `, ${from} to ${to}` : ''}. Each gets its own serial number; check the names before you confirm.`}
        footer={(
          <>
            <Button variant="secondary" onClick={() => setReviewing(false)}>Go back</Button>
            <Button isLoading={issue.isPending} onClick={() => issue.mutate()}>
              {`Confirm and issue ${chosen.length}`}
            </Button>
          </>
        )}>
        <ul className="max-h-80 divide-y divide-ink-100 overflow-y-auto rounded-lg border border-ink-200" aria-label="To be issued">
          {chosen.map((s) => (
            <li key={s.id} className="px-3 py-2 text-sm">
              <span className="font-medium text-ink-900">{s.fullName}</span>
              {((own[s.id] ?? '').trim() || reason.trim()) && (
                <span className="block text-xs text-ink-600">{(own[s.id] ?? '').trim() || reason.trim()}</span>
              )}
            </li>
          ))}
        </ul>
      </Modal>
    </PageContainer>
  )
}

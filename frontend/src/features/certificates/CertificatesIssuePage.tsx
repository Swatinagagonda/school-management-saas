import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Award as AwardIcon, CheckCircle2, Printer } from 'lucide-react'
import { useId, useState } from 'react'
import { fetchSections } from '@/api/endpoints/academics'
import {
  certificateTitle, downloadCertificates, fetchAttendanceCheck, issueCertificates, KIND_LABELS, MAX_AWARD_NAME, MAX_LINE,
  type AttendanceRow, type Award, type Certificate, type CertificateKind,
} from '@/api/endpoints/certificates'
import { fetchStudents } from '@/api/endpoints/students'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { Modal } from '@/components/ui/Modal'
import { EmptyState, Skeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { errorText } from '@/features/students/useStudentPdfs'
import { cn } from '@/lib/cn'

/** The awards offered here; 100% Attendance is found from the attendance records (step C3). */
const AWARDS: { kind: CertificateKind; note: string }[] = [
  { kind: 'ATTENDANCE_100', note: 'Present or late on every day the register was marked. Found from the register; you tick and confirm.' },
  { kind: 'STUDENT_OF_CLASS', note: 'Chosen by the school for the term or the year.' },
  { kind: 'ACADEMIC_EXCELLENCE', note: 'For excellence in studies.' },
  { kind: 'MOST_IMPROVED', note: 'For the most improvement in studies and conduct.' },
  { kind: 'GOOD_CITIZENSHIP', note: 'For kindness, responsibility and respect for others.' },
  { kind: 'CUSTOM', note: 'Name the award yourself, for example "Best Science Project".' },
]

interface Person { id: string; fullName: string; admissionNumber: string; row?: AttendanceRow }

/** For 100% Attendance only a student the register shows at 100% can be ticked; for other awards, anyone listed. */
function canTick(p: Person): boolean {
  return !p.row || p.row.standing === 'FULL'
}

/** What the register shows for one student, in plain words. */
function standing(r: AttendanceRow, marked: number): { text: string; tone: BadgeTone } {
  switch (r.standing) {
    case 'FULL': return { text: `100% · ${r.attended} of ${marked} days`, tone: 'success' }
    case 'JOINED_LATER': return { text: 'Joined later', tone: 'neutral' }
    case 'LEFT_EARLIER': return { text: 'Left earlier', tone: 'neutral' }
    case 'NEEDS_REVIEW': return { text: 'Needs review: moved class in this period', tone: 'warning' }
    case 'ALREADY_HAS': return { text: 'Already has it', tone: 'info' }
    default: {
      const parts = [
        r.absent && `${r.absent} absent`, r.halfDays && `${r.halfDays} half day`, r.excused && `${r.excused} excused`,
        r.notOnRegister && `${r.notOnRegister} not on register`,
      ].filter(Boolean)
      return { text: marked === 0 ? 'Not 100% · register not marked' : `Not 100% · ${parts.join(', ')}`, tone: 'neutral' }
    }
  }
}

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
  const attendanceMode = kind === 'ATTENDANCE_100'
  const periodOk = Boolean(from && to) && to >= from
  const students = useQuery({
    queryKey: ['certificates', 'students', sectionId],
    queryFn: () => fetchStudents({ sectionId, status: 'ACTIVE', size: 100, sort: 'firstName,asc' }),
    enabled: Boolean(sectionId) && !attendanceMode,
  })
  const check = useQuery({
    queryKey: ['certificates', 'attendance-check', sectionId, from, to],
    queryFn: () => fetchAttendanceCheck(sectionId, from, to),
    enabled: attendanceMode && Boolean(sectionId) && periodOk,
  })
  // The people listed: the class's students, or for 100% Attendance the class as the register shows it.
  const people: Person[] = attendanceMode
    ? (check.data?.students ?? []).map((r) => ({ id: r.studentId, fullName: r.studentName, admissionNumber: r.admissionNumber, row: r }))
    : (students.data?.content ?? []).map((s) => ({ id: s.id, fullName: s.fullName, admissionNumber: s.admissionNumber }))
  const tickable = people.filter(canTick)
  const chosen = tickable.filter((p) => picked.has(p.id))
  const loading = attendanceMode ? check.isFetching && !check.data : Boolean(sectionId) && students.isPending
  const loadError = attendanceMode ? check.error : students.error
  const loaded = attendanceMode ? Boolean(check.data) : Boolean(students.data)
  const award = kind === 'CUSTOM' ? title.trim() : KIND_LABELS[kind]
  const heading = award ? certificateTitle(kind, award) : ''
  const periodHalf = Boolean(from) !== Boolean(to)
  const ready = chosen.length > 0 && award.length > 0 && !periodHalf && (!from || !to || to >= from)
    && (!attendanceMode || periodOk)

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
                  onClick={() => { setKind(a.kind); setPicked(new Set()); setOwn({}) }}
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
              <legend className="text-sm font-medium text-ink-800">{attendanceMode ? 'For the period' : 'For a period (if you like)'}</legend>
              <div className="mt-1 grid grid-cols-2 gap-2">
                <label htmlFor={ids.from} className="text-xs text-ink-600">From
                  <input id={ids.from} type="date" value={from} onChange={(e) => { setFrom(e.target.value); if (attendanceMode) setPicked(new Set()) }} className={cn(fieldStyles, 'mt-1')} />
                </label>
                <label htmlFor={ids.to} className="text-xs text-ink-600">To
                  <input id={ids.to} type="date" value={to} onChange={(e) => { setTo(e.target.value); if (attendanceMode) setPicked(new Set()) }} className={cn(fieldStyles, 'mt-1')} />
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
            {attendanceMode && sectionId && !periodOk && (
              <Alert tone="info">Give both dates of the period; the students with 100% attendance are then found from the register.</Alert>
            )}
            {attendanceMode && check.data && (
              <div className="space-y-2">
                <p className="text-sm text-ink-700">
                  Register marked on <span className="font-semibold text-ink-900">{check.data.markedDays} of {check.data.schoolDays}</span> school days in this period.
                </p>
                {check.data.fewMarked && (
                  <Alert tone="warning">
                    {`The register was not marked on ${check.data.schoolDays - check.data.markedDays} school days in this period. Students are judged only on the days it was marked, so check the register before you issue.`}
                  </Alert>
                )}
              </div>
            )}
            {loading && <Skeleton className="h-40 w-full" />}
            {sectionId && loadError && <Alert tone="danger">{errorText(loadError, 'The students could not be loaded.')}</Alert>}
            {sectionId && loaded && people.length === 0 && <EmptyState title="No current students in this class" />}
            {people.length > 0 && (
              <>
                <div className="flex items-center justify-between text-sm">
                  <label className="flex items-center gap-2">
                    <input type="checkbox" checked={tickable.length > 0 && chosen.length === tickable.length} disabled={tickable.length === 0}
                      onChange={(e) => setPicked(e.target.checked ? new Set(tickable.map((p) => p.id)) : new Set())} />
                    Tick all ({tickable.length})
                  </label>
                  <span className="text-ink-600">{chosen.length} chosen</span>
                </div>
                <ul className="max-h-[28rem] divide-y divide-ink-100 overflow-y-auto rounded-lg border border-ink-200" aria-label="Students">
                  {people.map((p) => {
                    const ok = canTick(p)
                    const status = p.row ? standing(p.row, check.data?.markedDays ?? 0) : null
                    return (
                      <li key={p.id} className="flex flex-wrap items-center gap-3 px-3 py-2">
                        <label className={cn('flex min-w-48 flex-1 items-center gap-2 text-sm', !ok && 'text-ink-500')}>
                          <input type="checkbox" checked={ok && picked.has(p.id)} disabled={!ok} onChange={() => toggle(p.id)} />
                          <span className={cn('font-medium', ok ? 'text-ink-900' : 'text-ink-600')}>{p.fullName}</span>
                          <span className="text-xs text-ink-500">{p.admissionNumber}</span>
                        </label>
                        {status && <Badge tone={status.tone}>{status.text}</Badge>}
                        {ok && picked.has(p.id) && (
                          <input aria-label={`Own line for ${p.fullName}`} value={own[p.id] ?? ''} maxLength={MAX_LINE}
                            placeholder={reason.trim() ? 'Same line as above' : 'Own line (if you like)'}
                            onChange={(e) => setOwn((o) => ({ ...o, [p.id]: e.target.value }))}
                            className={cn(fieldStyles, 'h-9 max-w-xs flex-1 text-sm')} />
                        )}
                      </li>
                    )
                  })}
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

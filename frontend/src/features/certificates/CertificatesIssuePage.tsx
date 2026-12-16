import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Award as AwardIcon, CheckCircle2, Printer } from 'lucide-react'
import { useId, useState } from 'react'
import { fetchSections } from '@/api/endpoints/academics'
import {
  certificateTitle, fetchCertificatesPdf, fetchAttendanceCheck, fetchCertificateExams, fetchMostImproved, fetchToppers,
  issueCertificates, KIND_LABELS, MAX_AWARD_NAME, MAX_LINE,
  type AttendanceRow, type Award, type Certificate, type CertificateFile, type CertificateKind, type SuggestionRow,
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
import { CertificatePreview } from './CertificatePreview'

/** The awards offered here; 100% Attendance is found from the attendance records (step C3). */
const AWARDS: { kind: CertificateKind; note: string }[] = [
  { kind: 'ATTENDANCE_100', note: 'Present or late on every day the register was marked. Found from the register; you tick and confirm.' },
  { kind: 'STUDENT_OF_CLASS', note: 'Chosen by the school for the term or the year.' },
  { kind: 'ACADEMIC_EXCELLENCE', note: 'For excellence in studies. Pick exams to see who is first in class.' },
  { kind: 'MOST_IMPROVED', note: 'For the most improvement in studies and conduct. Pick two exams to see the biggest rise.' },
  { kind: 'GOOD_CITIZENSHIP', note: 'For kindness, responsibility and respect for others.' },
  { kind: 'CUSTOM', note: 'Name the award yourself, for example "Best Science Project".' },
]

/** One student as listed: whether they can be ticked, what the register or the results show, and a suggested line. */
interface Person {
  id: string
  fullName: string
  admissionNumber: string
  tickable: boolean
  status?: { text: string; tone: BadgeTone }
  line?: string
}

/** The awards that can be taken from exam results (step C4); Student of the Class only shows them as a hint. */
const FROM_EXAMS: CertificateKind[] = ['ACADEMIC_EXCELLENCE', 'STUDENT_OF_CLASS', 'MOST_IMPROVED']

/** A date as dd-mm-yyyy, as on the certificate. */
function day(iso: string): string {
  const [y, m, d] = iso.split('-')
  return `${d}-${m}-${y}`
}

/** What the exam results show for one student, in plain words. */
function examStatus(r: SuggestionRow, kind: CertificateKind, tied: boolean): { text: string; tone: BadgeTone } {
  if (r.standing === 'INCOMPLETE') return { text: kind === 'MOST_IMPROVED' ? 'Not complete in both exams' : 'Incomplete result', tone: 'neutral' }
  if (r.standing === 'ALREADY_HAS') return { text: 'Already has it', tone: 'info' }
  if (kind === 'MOST_IMPROVED') {
    const change = `${r.before}% → ${r.percentage}%`
    return r.standing === 'SUGGESTED'
      ? { text: `${tied ? 'Most improved (tied)' : 'Most improved'} · ${change}`, tone: 'success' }
      : { text: change, tone: 'neutral' }
  }
  return r.standing === 'SUGGESTED'
    ? { text: `${tied ? 'First in class (tied)' : 'First in class'} · ${r.percentage}%`, tone: 'success' }
    : { text: `Rank ${r.rank} · ${r.percentage}%`, tone: 'neutral' }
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
  const [preview, setPreview] = useState<CertificateFile | null>(null)
  const [examIds, setExamIds] = useState<string[]>([])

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
  // Exam results (step C4): the published exams, then the toppers or the most improved.
  const usesExams = FROM_EXAMS.includes(kind)
  const exams = useQuery({
    queryKey: ['certificates', 'exams', sectionId],
    queryFn: () => fetchCertificateExams(sectionId),
    enabled: usesExams && Boolean(sectionId),
  })
  const examsReady = kind === 'MOST_IMPROVED' ? examIds.length === 2 : usesExams && examIds.length > 0
  const suggestions = useQuery({
    queryKey: ['certificates', 'suggestions', kind === 'MOST_IMPROVED' ? 'improved' : 'toppers', sectionId, examIds],
    queryFn: () => (kind === 'MOST_IMPROVED'
      ? fetchMostImproved(sectionId, examIds[0] ?? '', examIds[1] ?? '')
      : fetchToppers(sectionId, examIds)),
    enabled: Boolean(sectionId) && examsReady,
  })
  // Academic Excellence and Most Improved, once exams are picked, list the class as the results show it.
  const examMode = examsReady && kind !== 'STUDENT_OF_CLASS'
  const sugRows = suggestions.data?.students ?? []
  const tiedFirst = sugRows.filter((r) => r.standing === 'SUGGESTED' || (kind !== 'MOST_IMPROVED' && r.rank === 1)).length > 1
  const firstInClass = new Set(kind === 'STUDENT_OF_CLASS' ? sugRows.filter((r) => r.rank === 1).map((r) => r.studentId) : [])

  // The people listed: the class's students, the class as the register shows it, or as the results show it.
  const people: Person[] = attendanceMode
    ? (check.data?.students ?? []).map((r) => ({
        id: r.studentId, fullName: r.studentName, admissionNumber: r.admissionNumber,
        tickable: r.standing === 'FULL', status: standing(r, check.data?.markedDays ?? 0),
      }))
    : examMode
      ? sugRows.map((r) => ({
          id: r.studentId, fullName: r.studentName, admissionNumber: r.admissionNumber,
          tickable: r.standing === 'SUGGESTED', status: examStatus(r, kind, tiedFirst), line: r.line ?? undefined,
        }))
      : (students.data?.content ?? []).map((s) => ({
          id: s.id, fullName: s.fullName, admissionNumber: s.admissionNumber, tickable: true,
          status: firstInClass.has(s.id) ? { text: 'First in class in these exams', tone: 'brand' as BadgeTone } : undefined,
        }))
  const tickable = people.filter((p) => p.tickable)
  const chosen = tickable.filter((p) => picked.has(p.id))
  const lineFor = (p: Person) => own[p.id] ?? p.line ?? ''
  const loading = attendanceMode ? check.isFetching && !check.data
    : examMode ? suggestions.isFetching && !suggestions.data : Boolean(sectionId) && students.isPending
  const loadError = attendanceMode ? check.error : examMode ? suggestions.error : students.error
  const loaded = attendanceMode ? Boolean(check.data) : examMode ? Boolean(suggestions.data) : Boolean(students.data)
  const periodFrom = examMode ? suggestions.data?.from : from || undefined
  const periodTo = examMode ? suggestions.data?.to : to || undefined
  const award = kind === 'CUSTOM' ? title.trim() : KIND_LABELS[kind]
  const heading = award ? certificateTitle(kind, award) : ''
  const periodHalf = Boolean(from) !== Boolean(to)
  const ready = chosen.length > 0 && award.length > 0
    && (examMode ? Boolean(suggestions.data) : !periodHalf && (!from || !to || to >= from))
    && (!attendanceMode || periodOk)

  const issue = useMutation({
    mutationFn: () => issueCertificates(chosen.map((s): Award => ({
      studentId: s.id,
      kind,
      title: kind === 'CUSTOM' ? title.trim() : undefined,
      reason: lineFor(s).trim() || reason.trim() || undefined,
      periodFrom,
      periodTo,
      examIds: examMode ? examIds : undefined,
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
    mutationFn: (certs: Certificate[]) => fetchCertificatesPdf(certs.map((c) => c.id)),
    onSuccess: (file) => setPreview(file),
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
        <CertificatePreview file={preview} onClose={() => setPreview(null)} />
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
                  onClick={() => { setKind(a.kind); setPicked(new Set()); setOwn({}); setExamIds([]) }}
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
            {examMode ? (
              <p className="text-sm text-ink-700">
                Period: <span className="font-medium text-ink-900">{suggestions.data ? `${day(suggestions.data.from)} to ${day(suggestions.data.to)}` : '…'}</span> (the exams' own dates)
              </p>
            ) : (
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
            )}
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
                onChange={(e) => { setSectionId(e.target.value); setPicked(new Set()); setOwn({}); setExamIds([]) }}>
                <option value="">Choose…</option>
                {(sections.data ?? []).map((s) => <option key={s.id} value={s.id}>{s.displayName}</option>)}
              </select>
            </label>
            {usesExams && sectionId && exams.data && (
              <fieldset className="rounded-lg border border-ink-200 px-3 py-2">
                <legend className="px-1 text-sm font-medium text-ink-800">
                  {kind === 'MOST_IMPROVED' ? 'Compare two published exams' : kind === 'STUDENT_OF_CLASS'
                    ? 'Exams to show who is first in class (a hint only)' : 'Published exams (several are combined by weightage)'}
                </legend>
                {exams.data.length === 0 && <p className="text-sm text-ink-600">No published exams for this class this year.</p>}
                <div className="flex flex-wrap gap-x-4 gap-y-1">
                  {exams.data.map((x) => {
                    const on = examIds.includes(x.id)
                    const full = kind === 'MOST_IMPROVED' && examIds.length >= 2 && !on
                    return (
                      <label key={x.id} className={cn('flex items-center gap-2 text-sm', full && 'text-ink-400')}>
                        <input type="checkbox" checked={on} disabled={full}
                          onChange={() => { setPicked(new Set()); setOwn({}); setExamIds((now) => (on ? now.filter((i) => i !== x.id) : [...now, x.id])) }} />
                        {x.name}
                        <span className="text-xs text-ink-500">{x.weightage}%</span>
                      </label>
                    )
                  })}
                </div>
              </fieldset>
            )}
            {usesExams && sectionId && exams.isError && <Alert tone="danger">{errorText(exams.error, 'The exams could not be loaded.')}</Alert>}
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
                    const ok = p.tickable
                    const status = p.status
                    return (
                      <li key={p.id} className="flex flex-wrap items-center gap-3 px-3 py-2">
                        <label className={cn('flex min-w-48 flex-1 items-center gap-2 text-sm', !ok && 'text-ink-500')}>
                          <input type="checkbox" checked={ok && picked.has(p.id)} disabled={!ok} onChange={() => toggle(p.id)} />
                          <span className={cn('font-medium', ok ? 'text-ink-900' : 'text-ink-600')}>{p.fullName}</span>
                          <span className="text-xs text-ink-500">{p.admissionNumber}</span>
                        </label>
                        {status && <Badge tone={status.tone}>{status.text}</Badge>}
                        {ok && picked.has(p.id) && (
                          <input aria-label={`Own line for ${p.fullName}`} value={lineFor(p)} maxLength={MAX_LINE}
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
        description={`${heading}${periodFrom && periodTo ? `, ${day(periodFrom)} to ${day(periodTo)}` : ''}. Each gets its own serial number; check the names before you confirm.`}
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
              {(lineFor(s).trim() || reason.trim()) && (
                <span className="block text-xs text-ink-600">{lineFor(s).trim() || reason.trim()}</span>
              )}
            </li>
          ))}
        </ul>
      </Modal>
    </PageContainer>
  )
}

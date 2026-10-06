import { useQuery } from '@tanstack/react-query'
import { useParams, useSearchParams } from 'react-router-dom'
import { fetchAdmitCards, fetchCombinedResult, fetchExamTimetable, fetchMarksheets, fetchTabulation } from '@/api/endpoints/examPrints'
import type {
  AdmitCard,
  CombinedCard,
  CombinedMark,
  CombinedResultPrint,
  CombinedSubject,
  ExamPaper,
  Letterhead,
  MarksheetPrint,
  MarksheetsPrint,
  SubjectResultResponse,
} from '@/api/types'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { LetterheadBlock, Paper, PrintShell } from '@/features/finance/print/PrintShell'
import { printDate } from '@/features/finance/print/format'
import { localToday } from '@/lib/dates'
import { INCOMPLETE_NOTE, OUTCOME_LABELS } from '../outcome'
import { attendanceLine } from './attendanceLine'

/*
 * The exam printouts (STEP 2F-a). The server assembles every figure; these
 * pages only lay it out on A4. None of them looks at fees: an admit card, a
 * marksheet or the date sheet is never withheld for an unpaid bill.
 */

/** "09:30:00" -> "09:30". */
function time(value?: string | null): string {
  return value ? value.slice(0, 5) : ''
}

function timeRange(p: ExamPaper): string {
  if (!p.startTime) return '—'
  return p.endTime ? `${time(p.startTime)}–${time(p.endTime)}` : time(p.startTime)
}

function PaperTable({ papers }: { papers: ExamPaper[] }) {
  return (
    <table className="mt-1 w-full border-collapse text-left">
      <thead>
        <tr className="border-y border-[#111]">
          <th className="py-1">Date</th>
          <th className="py-1">Day</th>
          <th className="py-1">Time</th>
          <th className="py-1">Subject</th>
          <th className="py-1">Room</th>
          <th className="py-1 text-right">Max marks</th>
        </tr>
      </thead>
      <tbody>
        {papers.map((p, i) => (
          <tr key={i} className="border-b border-[#ddd]">
            <td className="py-1 tabular-nums">{p.date ? printDate(p.date) : 'To be announced'}</td>
            <td className="py-1">{p.day ?? ''}</td>
            <td className="py-1 tabular-nums">{timeRange(p)}</td>
            <td className="py-1 font-semibold">{p.subjectName}</td>
            <td className="py-1">{p.room ?? '—'}</td>
            <td className="py-1 text-right tabular-nums">{p.maxMarks}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}

function Heading({ school, title, lines }: { school: Letterhead; title: string; lines: string[] }) {
  return (
    <header className="flex flex-wrap items-start justify-between gap-3 border-b-2 border-[#111] pb-3">
      <LetterheadBlock school={school} />
      <div className="text-right">
        <p className="text-base font-bold">{title}</p>
        {lines.filter(Boolean).map((line) => (
          <p key={line} className="font-semibold">{line}</p>
        ))}
      </div>
    </header>
  )
}

function Signatures({ labels }: { labels: string[] }) {
  return (
    <div className="mt-10 grid gap-6" style={{ gridTemplateColumns: `repeat(${labels.length}, minmax(0, 1fr))` }}>
      {labels.map((label) => (
        <p key={label} className="border-t border-[#111] pt-1 text-center text-[11px]">{label}</p>
      ))}
    </div>
  )
}

// =========================================================================
// Date sheet: /print/exam-timetable/:examId?classId=
// =========================================================================

export function ExamTimetablePrintPage() {
  const { examId } = useParams()
  const [params] = useSearchParams()
  const classId = params.get('classId') ?? undefined
  const query = useQuery({
    queryKey: ['exam-prints', 'timetable', examId, classId],
    queryFn: () => fetchExamTimetable(examId!, classId),
    enabled: Boolean(examId),
  })
  const sheet = query.data

  return (
    <PrintShell title={sheet ? `Date sheet · ${sheet.examName}` : 'Date sheet'} isLoading={query.isPending} error={query.error}>
      {sheet && (
        <Paper className="w-full max-w-[210mm] px-8 py-6 text-[12px] leading-snug">
          <Heading
            school={sheet.school}
            title="Date sheet"
            lines={[sheet.examName, `Session ${sheet.sessionName}`]}
          />
          {sheet.classes.length === 0 ? (
            <p className="mt-6 text-center">No papers have been set for this exam yet.</p>
          ) : (
            sheet.classes.map((c) => (
              <section key={c.className} className="mt-5 break-inside-avoid" aria-label={c.className}>
                <h2 className="font-bold">{c.className}</h2>
                <PaperTable papers={c.papers} />
              </section>
            ))
          )}
          <p className="mt-6 text-[11px] text-[#555]">Printed {printDate(localToday())}</p>
        </Paper>
      )}
    </PrintShell>
  )
}

// =========================================================================
// Admit cards: /print/admit-cards/:examId?classId=|sectionId=
// =========================================================================

export function AdmitCardsPrintPage() {
  const { examId } = useParams()
  const [params] = useSearchParams()
  const classId = params.get('classId') ?? undefined
  const sectionId = params.get('sectionId') ?? undefined
  const query = useQuery({
    queryKey: ['exam-prints', 'admit-cards', examId, classId, sectionId],
    queryFn: () => fetchAdmitCards(examId!, { classId, sectionId }),
    enabled: Boolean(examId),
  })
  const data = query.data
  // Two cards to an A4 sheet.
  const pairs: AdmitCard[][] = []
  if (data) {
    for (let i = 0; i < data.cards.length; i += 2) pairs.push(data.cards.slice(i, i + 2))
  }

  return (
    <PrintShell
      title={data ? `Admit cards · ${data.examName} · ${data.className}` : 'Admit cards'}
      isLoading={query.isPending}
      error={query.error}
    >
      {data && data.cards.length === 0 && (
        <p className="py-16 text-center text-sm text-ink-500">Nobody is enrolled in this class or section.</p>
      )}
      {data &&
        pairs.map((pair, i) => (
          <Paper key={i} className="w-full max-w-[210mm] break-after-page px-6 py-4 text-[12px] leading-snug">
            {pair.map((card) => (
              <section
                key={card.studentId}
                aria-label={`Admit card for ${card.name}`}
                className="mb-4 break-inside-avoid border-2 border-[#111] px-5 py-4 last:mb-0"
              >
                <div className="flex items-start justify-between gap-3 border-b border-[#111] pb-2">
                  <LetterheadBlock school={data.school} compact />
                  <div className="text-right">
                    <p className="text-sm font-bold uppercase tracking-wide">Admit card</p>
                    <p className="font-semibold">{data.examName}</p>
                    <p className="text-[11px]">Session {data.sessionName}</p>
                  </div>
                </div>
                <div className="mt-3 flex items-start gap-4">
                  <PersonPhoto name={card.name} photoUrl={card.photoUrl} size="xl" className="size-24! rounded-md!" />
                  <dl className="grid flex-1 grid-cols-2 gap-x-6 gap-y-1">
                    <Field label="Name" value={card.name} strong />
                    <Field label="Admission no." value={card.admissionNumber} />
                    <Field label="Class" value={`${card.className} ${card.sectionName}`} />
                    <Field label="Roll no." value={card.rollNumber ?? '—'} />
                  </dl>
                </div>
                <PaperTable papers={data.papers} />
                <p className="mt-2 text-[11px] text-[#555]">Bring this card to every paper.</p>
                <Signatures labels={['Class teacher', 'Principal']} />
              </section>
            ))}
          </Paper>
        ))}
    </PrintShell>
  )
}

// =========================================================================
// Marksheets: /print/marksheets/:examId?sectionId=&studentId=
// =========================================================================

export function MarksheetsPrintPage() {
  const { examId } = useParams()
  const [params] = useSearchParams()
  const sectionId = params.get('sectionId') ?? ''
  const studentId = params.get('studentId') ?? undefined
  const query = useQuery({
    queryKey: ['exam-prints', 'marksheets', examId, sectionId, studentId],
    queryFn: () => fetchMarksheets(examId!, sectionId, studentId),
    enabled: Boolean(examId && sectionId),
  })
  const data = query.data

  return (
    <PrintShell
      title={data ? `Marksheets · ${data.examName} · ${data.className} ${data.sectionName}` : 'Marksheets'}
      isLoading={query.isPending}
      error={query.error}
    >
      {data && data.sheets.length === 0 && (
        <p className="py-16 text-center text-sm text-ink-500">No results for this section.</p>
      )}
      {data?.sheets.map((sheet) => (
        <Paper key={sheet.result.studentId} className="w-full max-w-[210mm] break-after-page">
          <MarksheetSheet data={data} sheet={sheet} />
        </Paper>
      ))}
    </PrintShell>
  )
}

function subjectOutcome(s: SubjectResultResponse): string {
  if (s.absent) return 'Absent'
  if (s.passed == null) return '—'
  return s.passed ? 'Pass' : 'Fail'
}

function MarksheetSheet({ data, sheet }: { data: MarksheetsPrint; sheet: MarksheetPrint }) {
  const r = sheet.result
  const position = data.showPosition && r.sectionRank != null ? `${r.sectionRank} of ${r.sectionSize}` : null
  const remarks = r.subjects.filter((s) => s.remarks)

  return (
    <section className="px-8 py-7 text-[12px] leading-snug" aria-label={`Marksheet for ${r.studentName}`}>
      <Heading school={data.school} title="Report card" lines={[data.examName, `Session ${data.sessionName}`]} />

      <div className="mt-4 flex items-start gap-4">
        <PersonPhoto name={r.studentName} photoUrl={sheet.photoUrl} size="lg" className="size-16! rounded-md!" />
        <dl className="grid flex-1 grid-cols-2 gap-x-6 gap-y-1 sm:grid-cols-4">
          <Field label="Name" value={r.studentName} strong />
          <Field label="Admission no." value={r.admissionNumber} />
          <Field label="Class" value={`${r.className} ${r.sectionName}`} />
          <Field label="Roll no." value={sheet.rollNumber ?? '—'} />
        </dl>
      </div>

      <table className="mt-4 w-full border-collapse text-left">
        <thead>
          <tr className="border-y border-[#111]">
            <th className="py-1">Subject</th>
            <th className="py-1 text-right">Marks</th>
            <th className="py-1 text-right">Out of</th>
            <th className="py-1 text-right">Pass mark</th>
            <th className="py-1 text-right">%</th>
            <th className="py-1 text-center">Grade</th>
            <th className="py-1">Result</th>
            <th className="py-1 text-right">Highest in section</th>
          </tr>
        </thead>
        <tbody>
          {r.subjects.map((s) => (
            <tr key={s.subjectId} className="border-b border-[#ddd]">
              <td className="py-1.5 font-semibold">{s.subjectName}</td>
              <td className="py-1.5 text-right tabular-nums">{s.absent ? 'Absent' : (s.marksObtained ?? '—')}</td>
              <td className="py-1.5 text-right tabular-nums">{s.maxMarks}</td>
              <td className="py-1.5 text-right tabular-nums">{s.passingMarks}</td>
              <td className="py-1.5 text-right tabular-nums">{s.percentage ?? '—'}</td>
              <td className="py-1.5 text-center">{s.grade ?? '—'}</td>
              <td className="py-1.5">{subjectOutcome(s)}</td>
              <td className="py-1.5 text-right tabular-nums">{data.highest[s.subjectId] ?? '—'}</td>
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr className="border-b-2 border-[#111] font-bold">
            <td className="py-1.5">Total</td>
            <td className="py-1.5 text-right tabular-nums">{r.totalMarks}</td>
            <td className="py-1.5 text-right tabular-nums">{r.totalMaxMarks}</td>
            <td colSpan={5} />
          </tr>
        </tfoot>
      </table>
      {r.subjectsAbsent > 0 && (
        <p className="mt-1 text-[11px] text-[#555]">
          A paper marked Absent is left out of the total and the percentage. {INCOMPLETE_NOTE}
        </p>
      )}

      <dl className="mt-4 grid grid-cols-2 gap-x-6 gap-y-1 sm:grid-cols-4">
        <Field label="Percentage" value={`${r.percentage}%`} strong />
        <Field label="Grade" value={r.grade ?? '—'} strong />
        <Field label="Result" value={OUTCOME_LABELS[r.outcome]} strong />
        {position && <Field label="Position in section" value={position} strong />}
        <Field
          label={`Attendance ${printDate(sheet.countedFrom)} to ${printDate(data.attendanceTo)}`}
          value={attendanceLine(sheet)}
        />
      </dl>

      {remarks.length > 0 && (
        <div className="mt-4">
          <p className="font-bold">Teachers' remarks</p>
          <ul className="mt-1 list-disc pl-5">
            {remarks.map((s) => (
              <li key={s.subjectId}>
                <span className="font-semibold">{s.subjectName}:</span> {s.remarks}
              </li>
            ))}
          </ul>
        </div>
      )}

      <Signatures labels={['Class teacher', 'Principal', 'Parent']} />
      <p className="mt-3 text-[11px] text-[#555]">Printed {printDate(localToday())}</p>
    </section>
  )
}

// =========================================================================
// Tabulation sheet: /print/tabulation/:examId?sectionId=
// =========================================================================

export function TabulationPrintPage() {
  const { examId } = useParams()
  const [params] = useSearchParams()
  const sectionId = params.get('sectionId') ?? ''
  const query = useQuery({
    queryKey: ['exam-prints', 'tabulation', examId, sectionId],
    queryFn: () => fetchTabulation(examId!, sectionId),
    enabled: Boolean(examId && sectionId),
  })
  const data = query.data
  const rows = data
    ? [...data.rows].sort((a, b) => {
        const ra = data.rollNumbers[a.studentId]
        const rb = data.rollNumbers[b.studentId]
        if (ra && rb) return ra.localeCompare(rb, undefined, { numeric: true })
        if (ra || rb) return ra ? -1 : 1
        return a.studentName.localeCompare(b.studentName)
      })
    : []

  return (
    <PrintShell
      title={data ? `Tabulation sheet · ${data.examName} · ${data.className} ${data.sectionName}` : 'Tabulation sheet'}
      orientation="landscape"
      isLoading={query.isPending}
      error={query.error}
    >
      {data && (
        <Paper className="w-full max-w-[297mm] px-6 py-5 text-[11px] leading-snug">
          <Heading
            school={data.school}
            title="Tabulation sheet"
            lines={[`${data.examName} · ${data.className} ${data.sectionName}`, `Session ${data.sessionName}`]}
          />
          <table className="mt-3 w-full border-collapse text-left">
            <thead>
              <tr className="border-y border-[#111]">
                <th className="py-1">Roll</th>
                <th className="py-1">Student</th>
                {data.subjects.map((s) => (
                  <th key={s.subjectId} className="py-1 text-right">
                    {s.name}
                    <span className="block font-normal text-[#555]">/{s.maxMarks}</span>
                  </th>
                ))}
                <th className="py-1 text-right">Total</th>
                <th className="py-1 text-right">%</th>
                <th className="py-1 text-center">Grade</th>
                <th className="py-1">Result</th>
                <th className="py-1 text-right">Position</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((r) => (
                <tr key={r.studentId} className="break-inside-avoid border-b border-[#ddd]">
                  <td className="py-1 tabular-nums">{data.rollNumbers[r.studentId] ?? '—'}</td>
                  <td className="py-1">
                    {r.studentName}
                    <span className="block text-[10px] text-[#555]">{r.admissionNumber}</span>
                  </td>
                  {data.subjects.map((s) => {
                    const mark = r.subjects.find((x) => x.subjectId === s.subjectId)
                    return (
                      <td key={s.subjectId} className="py-1 text-right tabular-nums">
                        {!mark ? '—' : mark.absent ? 'AB' : (mark.marksObtained ?? '—')}
                      </td>
                    )
                  })}
                  <td className="py-1 text-right font-semibold tabular-nums">{r.totalMarks}/{r.totalMaxMarks}</td>
                  <td className="py-1 text-right tabular-nums">{r.percentage}</td>
                  <td className="py-1 text-center">{r.grade ?? '—'}</td>
                  <td className="py-1">{OUTCOME_LABELS[r.outcome]}</td>
                  <td className="py-1 text-right tabular-nums">{r.sectionRank ?? '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <p className="mt-2">
            {data.passed} of {data.rows.length} passed · average {data.classAverage}% · AB = absent from that paper; an
            Incomplete result has no position until that paper is entered
          </p>

          <h2 className="mt-4 font-bold">Position holders</h2>
          {data.positionHolders.length === 0 ? (
            <p>No positions: no marks have been counted.</p>
          ) : (
            <ol className="mt-1">
              {data.positionHolders.map((h) => (
                <li key={`${h.position}-${h.admissionNumber}`}>
                  <span className="font-semibold">{ordinal(h.position)}</span> {h.name} ({h.admissionNumber}) · {h.percentage}%
                </li>
              ))}
            </ol>
          )}
          <Signatures labels={['Class teacher', 'Principal']} />
        </Paper>
      )}
    </PrintShell>
  )
}

// =========================================================================
// Combined result card: /print/combined-result?sectionId=&examIds=a,b&studentId=
// =========================================================================

export function CombinedResultPrintPage() {
  const [params] = useSearchParams()
  const sectionId = params.get('sectionId') ?? ''
  const examIds = (params.get('examIds') ?? '').split(',').filter(Boolean)
  const studentId = params.get('studentId') ?? undefined
  const query = useQuery({
    queryKey: ['exam-prints', 'combined', sectionId, examIds.join(','), studentId],
    queryFn: () => fetchCombinedResult(sectionId, examIds, studentId),
    enabled: Boolean(sectionId && examIds.length > 0),
  })
  const data = query.data

  return (
    <PrintShell
      title={data ? `Result cards · ${data.className} ${data.sectionName} · ${data.sessionName}` : 'Result cards'}
      isLoading={query.isPending}
      error={query.error}
    >
      {data && data.cards.length === 0 && (
        <p className="py-16 text-center text-sm text-ink-500">No students in this section.</p>
      )}
      {data?.cards.map((card) => (
        <Paper key={card.studentId} className="w-full max-w-[210mm] break-after-page">
          <CombinedResultCard data={data} card={card} />
        </Paper>
      ))}
    </PrintShell>
  )
}

function combinedMark(m: CombinedMark): string {
  if (!m.set) return 'Not set'
  if (m.absent) return 'Absent'
  if (m.marksObtained == null) return '—'
  return `${m.marksObtained} / ${m.maxMarks}`
}

function combinedOutcome(s: CombinedSubject): string {
  if (s.absent) return 'Absent'
  if (s.passed == null) return '—'
  return s.passed ? 'Pass' : 'Fail'
}

function CombinedResultCard({ data, card }: { data: CombinedResultPrint; card: CombinedCard }) {
  const position = data.showPosition && card.position != null ? `${card.position} of ${card.sectionSize}` : null
  const weights = data.exams.map((e) => `${e.name} ${Number(e.weightage)}%`).join(' · ')

  return (
    <section className="px-8 py-7 text-[12px] leading-snug" aria-label={`Result card for ${card.name}`}>
      <Heading school={data.school} title={`Result card for session ${data.sessionName}`} lines={[weights]} />

      <div className="mt-4 flex items-start gap-4">
        <PersonPhoto name={card.name} photoUrl={card.photoUrl} size="lg" className="size-16! rounded-md!" />
        <dl className="grid flex-1 grid-cols-2 gap-x-6 gap-y-1 sm:grid-cols-4">
          <Field label="Name" value={card.name} strong />
          <Field label="Admission no." value={card.admissionNumber} />
          <Field label="Class" value={`${data.className} ${data.sectionName}`} />
          <Field label="Roll no." value={card.rollNumber ?? '—'} />
        </dl>
      </div>

      <table className="mt-4 w-full border-collapse text-left">
        <thead>
          <tr className="border-y border-[#111]">
            <th className="py-1">Subject</th>
            {data.exams.map((e) => (
              <th key={e.examId} className="py-1 text-right">
                {e.name}
                <span className="block text-[10px] font-normal text-[#555]">counts {Number(e.weightage)}%</span>
              </th>
            ))}
            <th className="py-1 text-right">Combined</th>
            <th className="py-1 text-right">Out of</th>
            <th className="py-1 text-right">Minimum</th>
            <th className="py-1 text-center">Grade</th>
            <th className="py-1">Remarks</th>
            <th className="py-1">Result</th>
          </tr>
        </thead>
        <tbody>
          {card.subjects.map((s) => (
            <tr key={s.subjectId} className="border-b border-[#ddd]">
              <td className="py-1.5 font-semibold">{s.name}</td>
              {s.marks.map((m) => (
                <td key={m.examId} className={m.set ? 'py-1.5 text-right tabular-nums' : 'py-1.5 text-right text-[#777]'}>
                  {combinedMark(m)}
                </td>
              ))}
              <td className="py-1.5 text-right font-semibold tabular-nums">{s.obtained ?? (s.absent ? 'Absent' : '—')}</td>
              <td className="py-1.5 text-right tabular-nums">{s.total ?? '100.00'}</td>
              <td className="py-1.5 text-right tabular-nums">{s.minimum ?? '—'}</td>
              <td className="py-1.5 text-center">{s.grade ?? '—'}</td>
              <td className="py-1.5">{s.remark ?? '—'}</td>
              <td className="py-1.5">{combinedOutcome(s)}</td>
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr className="border-b-2 border-[#111] font-bold">
            <td className="py-1.5" colSpan={1 + data.exams.length}>Total</td>
            <td className="py-1.5 text-right tabular-nums">{card.totalObtained}</td>
            <td className="py-1.5 text-right tabular-nums">{card.totalMarks}</td>
            <td colSpan={4} />
          </tr>
        </tfoot>
      </table>

      <CombinedNotes data={data} card={card} />

      <dl className="mt-4 grid grid-cols-2 gap-x-6 gap-y-1 sm:grid-cols-4">
        <Field label="Percentage" value={`${card.percentage}%`} strong />
        <Field label="Grade" value={card.grade ? `${card.grade}${card.remark ? ` · ${card.remark}` : ''}` : '—'} strong />
        <Field label="Final result" value={OUTCOME_LABELS[card.outcome]} strong />
        {position && <Field label="Position in section" value={position} strong />}
        <Field
          label={`Attendance ${printDate(card.countedFrom)} to ${printDate(data.attendanceTo)}`}
          value={attendanceLine(card)}
        />
      </dl>

      <ProgressChart subjects={card.subjects} />

      <Signatures labels={['Class teacher', 'Principal', 'Parent']} />
      <p className="mt-3 text-[11px] text-[#555]">Printed {printDate(localToday())}</p>
    </section>
  )
}

/** How the figures were worked, whenever it is not the plain case. */
function CombinedNotes({ data, card }: { data: CombinedResultPrint; card: CombinedCard }) {
  const notes: string[] = [
    'Each exam counts by its weightage; every subject is out of 100.',
  ]
  if (data.weightedAverage) {
    notes.push(
      `The chosen exams' weightages add up to ${Number(data.weightageTotal)}, not 100, so each subject is a weighted average of them.`,
    )
  }
  for (const n of data.notSet) {
    notes.push(`${n.subjectName} was not set in ${n.examNames.join(' and ')}; it is combined over the exams that had it.`)
  }
  if (data.leftOut.length > 0) {
    notes.push(`${data.leftOut.join(' and ')} had no papers for ${data.className} and ${data.leftOut.length > 1 ? 'are' : 'is'} left out.`)
  }
  if (card.outcome === 'INCOMPLETE') notes.push(INCOMPLETE_NOTE)
  return (
    <ul className="mt-1 space-y-0.5 text-[11px] text-[#555]">
      {notes.map((n) => (
        <li key={n}>{n}</li>
      ))}
    </ul>
  )
}

/** Each subject's combined percentage as a bar, with its pass mark; plain enough to print in black. */
function ProgressChart({ subjects }: { subjects: CombinedSubject[] }) {
  const rows = subjects.filter((s) => s.obtained != null)
  if (rows.length === 0) return null
  const rowHeight = 18
  const labelWidth = 110
  const barWidth = 380
  const height = rows.length * rowHeight + 18
  const x = (pct: number) => labelWidth + (Math.min(Math.max(pct, 0), 100) / 100) * barWidth
  return (
    <figure className="mt-5">
      <figcaption className="font-bold">Progress overview</figcaption>
      <svg
        role="img"
        aria-label={`Combined marks out of 100: ${rows.map((s) => `${s.name} ${s.obtained}`).join(', ')}`}
        viewBox={`0 0 ${labelWidth + barWidth + 50} ${height}`}
        className="mt-1 w-full max-w-[150mm]"
      >
        {rows.map((s, i) => {
          const y = i * rowHeight + 4
          const value = Number(s.obtained)
          return (
            <g key={s.subjectId}>
              <text x={0} y={y + 11} fontSize={10} fill="#111">{s.name}</text>
              <rect x={labelWidth} y={y} width={barWidth} height={12} fill="#eee" />
              <rect x={labelWidth} y={y} width={x(value) - labelWidth} height={12} fill={s.passed ? '#555' : '#999'} />
              {s.minimum != null && (
                <line x1={x(Number(s.minimum))} x2={x(Number(s.minimum))} y1={y - 2} y2={y + 14} stroke="#111" strokeWidth={1.5} />
              )}
              <text x={labelWidth + barWidth + 6} y={y + 11} fontSize={10} fill="#111">{s.obtained}</text>
            </g>
          )
        })}
        {[0, 50, 100].map((t) => (
          <text key={t} x={x(t)} y={height - 2} fontSize={9} fill="#555" textAnchor="middle">{t}</text>
        ))}
      </svg>
      <p className="text-[10px] text-[#555]">Bars: combined mark out of 100. Line: the pass mark.</p>
    </figure>
  )
}

function ordinal(n: number): string {
  const suffix = n % 100 >= 11 && n % 100 <= 13 ? 'th' : ({ 1: 'st', 2: 'nd', 3: 'rd' } as Record<number, string>)[n % 10] ?? 'th'
  return `${n}${suffix}`
}

function Field({ label, value, strong = false }: { label: string; value: string; strong?: boolean }) {
  return (
    <div>
      <dt className="text-[10px] uppercase tracking-wide text-[#555]">{label}</dt>
      <dd className={strong ? 'font-bold' : ''}>{value}</dd>
    </div>
  )
}

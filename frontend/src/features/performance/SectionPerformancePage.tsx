import { useQuery } from '@tanstack/react-query'
import { ArrowLeft, ChevronDown, ChevronRight } from 'lucide-react'
import { Fragment, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { fetchSectionPerformance, type ExamHead, type SectionView, type StudentRow } from '@/api/endpoints/performance'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { Table, TBody, Td, Th, THead, Tr } from '@/components/ui/Table'
import { errorText } from '@/features/students/useStudentPdfs'
import { showDate } from '@/lib/dates'

/**
 * One class (owner, 2026-12-16, step P3): for its class teacher, or the principal. Each current student's attendance
 * and overall percentage in each published exam; a student opens to their marks subject by subject. "Needs attention"
 * lists the facts: attendance below the minimum, a fall of 10 points or more between the last two published exams, or
 * below the pass mark in a subject in the latest one. Never a rank.
 */
export function SectionPerformancePage() {
  const { id = '' } = useParams<{ id: string }>()
  const view = useQuery({ queryKey: ['performance', 'section', id], queryFn: () => fetchSectionPerformance(id) })
  const [open, setOpen] = useState<Set<string>>(new Set())
  const toggle = (sid: string) => setOpen((now) => {
    const next = new Set(now)
    if (next.has(sid)) next.delete(sid)
    else next.add(sid)
    return next
  })

  return (
    <PageContainer>
      <Link to="/performance" className="mb-3 inline-flex items-center gap-1 text-sm font-medium text-brand-700 hover:underline">
        <ArrowLeft className="size-4" aria-hidden="true" /> Back to student performance
      </Link>
      {view.isPending && <TableSkeleton />}
      {view.isError && <ErrorState title="This class could not be loaded" message={errorText(view.error, 'Check your connection and try again.')} onRetry={() => void view.refetch()} />}
      {view.data && <Body v={view.data} open={open} toggle={toggle} />}
    </PageContainer>
  )
}

function Body({ v, open, toggle }: { v: SectionView; open: Set<string>; toggle: (id: string) => void }) {
  return (
    <>
      <PageHeader title={`${v.className} – ${v.sectionName}`}
        description={`School year ${v.yearName}, ${showDate(v.from)} to ${showDate(v.to)}. Only published exams; an absent paper is left out, never a zero.`} />
      <Card className="mb-6">
        <CardHeader title="Needs attention" description="Facts only: low attendance, a fall of 10 points or more, or below the pass mark." />
        <CardBody>
          {v.needsAttention.length === 0
            ? <p className="text-sm text-ink-600">No one at the moment.</p>
            : (
              <ul className="divide-y divide-ink-100" aria-label="Needs attention">
                {v.needsAttention.map((a) => (
                  <li key={a.studentId} className="py-2 text-sm">
                    <span className="font-semibold text-ink-900">{a.name}</span>
                    <ul className="mt-0.5 list-disc pl-5 text-ink-700">
                      {a.reasons.map((r) => <li key={r}>{r}</li>)}
                    </ul>
                  </li>
                ))}
              </ul>
            )}
        </CardBody>
      </Card>
      {v.students.length === 0
        ? <EmptyState title="No current students in this class" />
        : (
          <Card>
            <Table>
              <THead>
                <Th>Student</Th>
                <Th align="right">Attendance</Th>
                {v.exams.map((e) => <Th key={e.examId} align="right">{e.examName}</Th>)}
              </THead>
              <TBody>
                {v.students.map((s) => (
                  <Fragment key={s.studentId}>
                    <Tr>
                      <Td className="whitespace-nowrap">
                        {v.exams.length > 0 ? (
                          <Button size="sm" variant="ghost" aria-expanded={open.has(s.studentId)} aria-label={`Marks of ${s.name}`}
                            leftIcon={open.has(s.studentId) ? <ChevronDown className="size-4" aria-hidden="true" /> : <ChevronRight className="size-4" aria-hidden="true" />}
                            onClick={() => toggle(s.studentId)}>
                            {s.name}
                          </Button>
                        ) : <span className="font-medium text-ink-900">{s.name}</span>}
                        <span className="ml-1 text-xs text-ink-500">{s.admissionNumber}</span>
                      </Td>
                      <Td align="right" className={s.belowMinimum ? 'font-semibold text-warning-700' : undefined}>
                        {s.attendance != null ? `${s.attendance}%` : 'Not marked yet'}
                      </Td>
                      {s.exams.map((e) => <Td key={e.examId} align="right">{e.percentage != null ? `${e.percentage}%` : '—'}</Td>)}
                    </Tr>
                    {open.has(s.studentId) && (
                      <Tr>
                        <Td colSpan={2 + v.exams.length} className="bg-ink-50/60">
                          <Marks student={s} exams={v.exams} />
                        </Td>
                      </Tr>
                    )}
                  </Fragment>
                ))}
              </TBody>
            </Table>
          </Card>
        )}
      {v.exams.length === 0 && <Alert tone="info" className="mt-4">No exam is published for this class yet.</Alert>}
    </>
  )
}

/** One student's marks, subject by subject, in each published exam. */
function Marks({ student, exams }: { student: StudentRow; exams: ExamHead[] }) {
  return (
    <div role="region" aria-label={`Marks of ${student.name} by subject`} className="grid gap-4 md:grid-cols-2">
      {exams.map((head, i) => {
        const mine = student.exams[i]
        return (
          <div key={head.examId}>
            <p className="mb-1 text-sm font-semibold text-ink-900">
              {head.examName}{mine?.percentage != null ? `: ${mine.percentage}%` : ''}
            </p>
            <ul className="divide-y divide-ink-100 rounded-lg border border-ink-200 bg-white text-sm">
              {head.papers.map((p) => {
                const m = mine?.marks.find((x) => x.subjectId === p.subjectId)
                return (
                  <li key={p.subjectId} className="flex items-center justify-between gap-3 px-3 py-1.5">
                    <span className="text-ink-800">{p.subjectName}</span>
                    <span className={m?.passed === false ? 'font-semibold text-danger-700' : 'text-ink-900'}>
                      {m?.absent ? 'Absent' : m?.marks != null ? `${m.marks} / ${p.maxMarks}` : 'No mark yet'}
                      {m?.passed === false ? ' · below the pass mark' : ''}
                    </span>
                  </li>
                )
              })}
            </ul>
          </div>
        )
      })}
    </div>
  )
}

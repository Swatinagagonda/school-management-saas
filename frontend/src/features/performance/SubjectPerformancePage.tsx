import { useQuery } from '@tanstack/react-query'
import { ArrowLeft } from 'lucide-react'
import { Link, useParams } from 'react-router-dom'
import { fetchSubjectPerformance, type SubjectView } from '@/api/endpoints/performance'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Card } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { Table, TBody, Td, Th, THead, Tr } from '@/components/ui/Table'
import { errorText } from '@/features/students/useStudentPdfs'

/**
 * One subject in one class (owner, 2026-12-16, step P4): for the teacher who teaches it there, or the principal. Each
 * published exam that set it, the class average in it, and each student's mark; nothing about other subjects and no
 * overall figures. Absent shows as Absent, never a fail. Never a rank.
 */
export function SubjectPerformancePage() {
  const { sectionId = '', subjectId = '' } = useParams<{ sectionId: string; subjectId: string }>()
  const view = useQuery({
    queryKey: ['performance', 'subject', sectionId, subjectId],
    queryFn: () => fetchSubjectPerformance(sectionId, subjectId),
  })
  return (
    <PageContainer>
      <Link to="/performance" className="mb-3 inline-flex items-center gap-1 text-sm font-medium text-brand-700 hover:underline">
        <ArrowLeft className="size-4" aria-hidden="true" /> Back to student performance
      </Link>
      {view.isPending && <TableSkeleton />}
      {view.isError && <ErrorState title="This subject could not be loaded" message={errorText(view.error, 'Check your connection and try again.')} onRetry={() => void view.refetch()} />}
      {view.data && <Body v={view.data} />}
    </PageContainer>
  )
}

function Body({ v }: { v: SubjectView }) {
  return (
    <>
      <PageHeader title={`${v.subjectName}, ${v.className} – ${v.sectionName}`}
        description={`School year ${v.yearName}. Only published exams; an absent paper is left out of the average, never a zero.`} />
      {v.exams.length === 0
        ? <EmptyState title="No published exam has set this subject yet" />
        : (
          <Card>
            <Table>
              <THead>
                <Th>Student</Th>
                {v.exams.map((e) => (
                  <Th key={e.examId} align="right">
                    {e.examName}
                    <span className="block text-xs font-normal normal-case text-ink-500">
                      out of {e.maxMarks}; class average {e.average != null ? `${e.average}%` : '—'}
                    </span>
                  </Th>
                ))}
              </THead>
              <TBody>
                {v.students.map((s) => (
                  <Tr key={s.studentId}>
                    <Td className="whitespace-nowrap font-medium text-ink-900">
                      {s.name} <span className="ml-1 text-xs font-normal text-ink-500">{s.admissionNumber}</span>
                    </Td>
                    {v.exams.map((e, i) => {
                      const m = s.marks[i]
                      return (
                        <Td key={e.examId} align="right" className={m?.passed === false ? 'font-semibold text-danger-700' : undefined}>
                          {m?.absent ? 'Absent' : m?.marks != null ? m.marks : '—'}
                          {m?.passed === false ? ' (below the pass mark)' : ''}
                        </Td>
                      )
                    })}
                  </Tr>
                ))}
              </TBody>
            </Table>
          </Card>
        )}
    </>
  )
}

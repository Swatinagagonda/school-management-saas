import { useQuery } from '@tanstack/react-query'
import { ChevronDown, ChevronRight } from 'lucide-react'
import { Fragment, useState } from 'react'
import { Link } from 'react-router-dom'
import { fetchMySections, fetchMySubjects, fetchSchoolPerformance, type SchoolView, type SectionRow } from '@/api/endpoints/performance'
import { Button } from '@/components/ui/Button'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Card, CardBody } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { Table, TBody, Td, Th, THead, Tr } from '@/components/ui/Table'
import { useAuth } from '@/features/auth/AuthProvider'
import { showDate } from '@/lib/dates'

/**
 * Students › Student performance (owner, 2026-12-16). Read only; facts only (counts and percentages), no ratings or
 * rankings of people; only published exam results. Step P2: the whole school by class, for the principal (and an admin
 * the principal allows); step P3: a class teacher's own class; step P4: a subject teacher's own subjects.
 */
export function StudentPerformancePage() {
  const { can } = useAuth()
  const wholeSchool = can('dashboard:principal') || can('dashboard:admin')
  return (
    <PageContainer>
      <PageHeader title="Student performance"
        description="Attendance and published exam results, as facts: counts and percentages, never a ranking." />
      {wholeSchool ? <SchoolTable /> : <MyClasses />}
    </PageContainer>
  )
}

function SchoolTable() {
  const school = useQuery({ queryKey: ['performance', 'school'], queryFn: fetchSchoolPerformance })
  const [open, setOpen] = useState<Set<string>>(new Set())
  const toggle = (id: string) => setOpen((now) => {
    const next = new Set(now)
    if (next.has(id)) next.delete(id)
    else next.add(id)
    return next
  })
  if (school.isPending) return <TableSkeleton />
  if (school.isError) {
    return <ErrorState title="The figures could not be loaded" message="Check your connection and try again." onRetry={() => void school.refetch()} />
  }
  const view: SchoolView = school.data
  if (view.sections.length === 0) return <EmptyState title="No classes yet" description="Classes and sections appear here once they are set up." />
  return (
    <>
      <p className="mb-3 text-sm text-ink-600">
        School year {view.yearName}, {showDate(view.from)} to {showDate(view.to)}. Minimum attendance {Number(view.minimum)}%.
        Only published exams are counted; an absent paper is left out, never a zero. Classes are listed in their usual
        order. Open a class to see each subject.
      </p>
      <Card>
        <Table>
          <THead>
            <Th>Class</Th>
            <Th align="right">Students</Th>
            <Th align="right">Attendance</Th>
            <Th align="right">Below {Number(view.minimum)}%</Th>
            <Th>Published exams (class average)</Th>
          </THead>
          <TBody>
            {view.sections.map((s) => (
              <Fragment key={s.sectionId}>
              <Tr>
                <Td className="whitespace-nowrap font-medium text-ink-900">
                  {s.exams.length > 0 ? (
                    <Button size="sm" variant="ghost" aria-expanded={open.has(s.sectionId)}
                      aria-label={`Subjects for ${s.className} – ${s.sectionName}`}
                      leftIcon={open.has(s.sectionId) ? <ChevronDown className="size-4" aria-hidden="true" /> : <ChevronRight className="size-4" aria-hidden="true" />}
                      onClick={() => toggle(s.sectionId)}>
                      {s.className} – {s.sectionName}
                    </Button>
                  ) : <>{s.className} – {s.sectionName}</>}
                </Td>
                <Td align="right">{s.students}</Td>
                <Td align="right">{s.attendance != null ? `${s.attendance}%` : 'Not marked yet'}</Td>
                <Td align="right" className={s.belowMinimum > 0 ? 'font-semibold text-warning-700' : undefined}>{s.belowMinimum}</Td>
                <Td>
                  {s.exams.length === 0
                    ? <span className="text-ink-500">None published yet</span>
                    : (
                      <ul className="flex flex-wrap gap-x-4 gap-y-1">
                        {s.exams.map((e) => <li key={e.examId}>{e.examName}: <span className="font-medium">{e.average}%</span></li>)}
                      </ul>
                    )}
                </Td>
              </Tr>
              {open.has(s.sectionId) && (
                <Tr>
                  <Td colSpan={5} className="bg-ink-50/60">
                    <Link to={`/performance/sections/${s.sectionId}`} className="mb-2 inline-block text-sm font-medium text-brand-700 hover:underline">
                      Each student in {s.className} – {s.sectionName}
                    </Link>
                    <Subjects row={s} />
                  </Td>
                </Tr>
              )}
              </Fragment>
            ))}
          </TBody>
        </Table>
      </Card>
    </>
  )
}

/** A teacher's own class (step P3) and the subjects they teach (step P4); a teacher with neither is told so. */
function MyClasses() {
  const mine = useQuery({ queryKey: ['performance', 'my-sections'], queryFn: fetchMySections })
  const subjects = useQuery({ queryKey: ['performance', 'my-subjects'], queryFn: fetchMySubjects })
  if (mine.isPending || subjects.isPending) return <TableSkeleton />
  if (mine.isError || subjects.isError) {
    return <ErrorState title="Your classes could not be loaded" message="Check your connection and try again."
      onRetry={() => { void mine.refetch(); void subjects.refetch() }} />
  }
  if (mine.data.length === 0 && subjects.data.length === 0) {
    return <EmptyState title="Nothing to show yet" description="A class teacher sees their class here, and a subject teacher their subjects." />
  }
  return (
    <div className="grid gap-6 md:grid-cols-2">
      {mine.data.length > 0 && (
        <Card>
          <CardBody>
            <p className="mb-2 text-sm font-semibold text-ink-900">Your class</p>
            <ul className="space-y-1">
              {mine.data.map((c) => (
                <li key={c.sectionId}>
                  <Link to={`/performance/sections/${c.sectionId}`} className="font-medium text-brand-700 hover:underline">
                    {c.className} – {c.sectionName}
                  </Link>
                </li>
              ))}
            </ul>
          </CardBody>
        </Card>
      )}
      {subjects.data.length > 0 && (
        <Card>
          <CardBody>
            <p className="mb-2 text-sm font-semibold text-ink-900">Your subjects</p>
            <ul className="space-y-1">
              {subjects.data.map((x) => (
                <li key={`${x.sectionId}-${x.subjectId}`}>
                  <Link to={`/performance/sections/${x.sectionId}/subjects/${x.subjectId}`} className="font-medium text-brand-700 hover:underline">
                    {x.subjectName}, {x.className} – {x.sectionName}
                  </Link>
                </li>
              ))}
            </ul>
          </CardBody>
        </Card>
      )}
    </div>
  )
}

/** Each published exam of one class, subject by subject: the class average in each, from the students with a mark. */
function Subjects({ row }: { row: SectionRow }) {
  return (
    <div className="grid gap-4 md:grid-cols-2" role="region" aria-label={`Subject averages for ${row.className} – ${row.sectionName}`}>
      {row.exams.map((e) => (
        <div key={e.examId}>
          <p className="mb-1 text-sm font-semibold text-ink-900">{e.examName}: overall {e.average}%</p>
          <ul className="divide-y divide-ink-100 rounded-lg border border-ink-200 bg-white text-sm">
            {e.subjects.map((sub) => (
              <li key={sub.subjectId} className="flex items-center justify-between gap-3 px-3 py-1.5">
                <span className="text-ink-800">{sub.subjectName}</span>
                <span className="text-right">
                  <span className="font-medium text-ink-900">{sub.average != null ? `${sub.average}%` : 'No marks yet'}</span>
                  <span className="block text-xs text-ink-500">
                    {sub.marked} marked{sub.absent > 0 ? ` · ${sub.absent} absent, left out` : ''}
                  </span>
                </span>
              </li>
            ))}
          </ul>
        </div>
      ))}
    </div>
  )
}

/** The dashboard's short summary for the principal (or an allowed admin): a link to the page. */
export function PerformanceDashboardCard() {
  const school = useQuery({ queryKey: ['performance', 'school'], queryFn: fetchSchoolPerformance })
  const below = school.data?.sections.reduce((n, s) => n + s.belowMinimum, 0)
  return (
    <Card>
      <CardBody className="flex flex-wrap items-center justify-between gap-3">
        <span>
          <span className="block text-sm font-semibold text-ink-900">Student performance</span>
          <span className="block text-sm text-ink-600">
            {school.data
              ? `${school.data.sections.length} classes · ${below} ${below === 1 ? 'student' : 'students'} below ${Number(school.data.minimum)}% attendance`
              : 'Attendance and published results by class.'}
          </span>
        </span>
        <Link to="/performance" className="text-sm font-medium text-brand-700 hover:underline">Open</Link>
      </CardBody>
    </Card>
  )
}

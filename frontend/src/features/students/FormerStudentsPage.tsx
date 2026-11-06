import { useQuery } from '@tanstack/react-query'
import { UserMinus } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { fetchSessions } from '@/api/endpoints/schoolAdmin'
import { fetchStudents } from '@/api/endpoints/students'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Pagination } from '@/components/ui/Pagination'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useDebounced } from '@/hooks/useDebounced'
import { showDate } from '@/lib/dates'
import { STUDENT_STATUS_LABEL } from './statusLabels'

const TONES: Record<string, BadgeTone> = { GRADUATED: 'info', TRANSFERRED: 'warning', WITHDRAWN: 'neutral' }

/**
 * Students who have left: Passed out, Transferred or Withdrawn (owner, 2026-11-06). They are never deleted;
 * here they can be found by the school year they left in, or by name or admission number, and each opens
 * their record with their school years, results and fees.
 */
export function FormerStudentsPage() {
  const [search, setSearch] = useState('')
  const debounced = useDebounced(search, 300)
  const [yearId, setYearId] = useState('')
  const [page, setPage] = useState(0)

  const years = useQuery({ queryKey: ['settings', 'sessions'], queryFn: fetchSessions })
  const year = years.data?.find((y) => y.id === yearId)

  const query = useQuery({
    queryKey: ['students', 'former', debounced, yearId, page],
    queryFn: () =>
      fetchStudents({
        former: true,
        search: debounced.trim() || undefined,
        leftFrom: year?.startDate,
        leftTo: year?.endDate,
        page,
        size: 25,
        sort: 'name,asc',
      }),
  })
  const data = query.data

  return (
    <PageContainer>
      <PageHeader
        title="Former students"
        description="Students who passed out, transferred or withdrew. Their records, results and fees are kept."
      />

      <Card>
        <CardHeader
          title="Who left"
          action={
            <div className="flex flex-wrap gap-2">
              <select
                aria-label="Year left"
                className={`${fieldStyles} w-44`}
                value={yearId}
                onChange={(e) => {
                  setYearId(e.target.value)
                  setPage(0)
                }}
              >
                <option value="">Any year</option>
                {years.data?.map((y) => (
                  <option key={y.id} value={y.id}>Left in {y.name}</option>
                ))}
              </select>
              <input
                type="search"
                aria-label="Find by name or admission number"
                placeholder="Name or admission number"
                className={`${fieldStyles} w-56`}
                value={search}
                onChange={(e) => {
                  setSearch(e.target.value)
                  setPage(0)
                }}
              />
            </div>
          }
        />
        <CardBody className="p-0">
          {query.isPending && <TableSkeleton rows={5} columns={4} />}
          {query.isError && <ErrorState message="Former students could not be loaded." onRetry={() => void query.refetch()} />}
          {data && data.content.length === 0 && (
            <EmptyState
              icon={<UserMinus className="size-6" aria-hidden="true" />}
              title={debounced || yearId ? 'Nobody matches' : 'No former students yet'}
              description={
                debounced || yearId
                  ? 'Try another name, admission number or year.'
                  : 'When a student passes out, transfers or withdraws, they are listed here.'
              }
            />
          )}
          {data && data.content.length > 0 && (
            <>
              <ul className="divide-y divide-ink-200">
                {data.content.map((student) => (
                  <li key={student.id} className="flex flex-wrap items-center gap-3 px-5 py-3">
                    <div className="min-w-0 flex-1">
                      <Link to={`/students/${student.id}`} className="text-sm font-medium text-ink-900 hover:text-brand-700">
                        {student.fullName}
                      </Link>
                      <p className="text-xs text-ink-500">
                        {student.admissionNumber}
                        {student.leftOn ? ` · left ${showDate(student.leftOn)}` : ''}
                        {student.leavingReason ? ` · ${student.leavingReason}` : ''}
                      </p>
                    </div>
                    <Badge tone={TONES[student.status] ?? 'neutral'}>{STUDENT_STATUS_LABEL[student.status]}</Badge>
                  </li>
                ))}
              </ul>
              <Pagination
                page={data.page}
                totalPages={data.totalPages}
                totalElements={data.totalElements}
                size={data.size}
                first={data.first}
                last={data.last}
                onChange={setPage}
                isFetching={query.isFetching}
                noun="former students"
              />
            </>
          )}
        </CardBody>
      </Card>
    </PageContainer>
  )
}

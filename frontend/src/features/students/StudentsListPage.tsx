import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { GraduationCap, Plus, Search, X } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchStudents } from '@/api/endpoints/students'
import type { Gender, StudentStatus } from '@/api/types'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'
import { useDebounced } from '@/hooks/useDebounced'

const STATUS_TONES: Record<StudentStatus, BadgeTone> = {
  ACTIVE: 'success',
  INACTIVE: 'neutral',
  GRADUATED: 'info',
  TRANSFERRED: 'warning',
  WITHDRAWN: 'danger',
}

const PAGE_SIZE = 20

export function StudentsListPage() {
  const { can } = useAuth()
  const navigate = useNavigate()

  const [searchInput, setSearchInput] = useState('')
  const [status, setStatus] = useState<StudentStatus | ''>('')
  const [gender, setGender] = useState<Gender | ''>('')
  const [page, setPage] = useState(0)

  // Debounced so typing does not fire a request per keystroke.
  const search = useDebounced(searchInput, 300)

  // Any filter change invalidates the current page number: staying on page 4
  // of a result set that now has one page shows an empty screen.
  useEffect(() => {
    setPage(0)
  }, [search, status, gender])

  const { data, isPending, isError, error, refetch, isFetching } = useQuery({
    queryKey: ['students', { search, status, gender, page }],
    queryFn: () =>
      fetchStudents({
        search: search || undefined,
        status: status || undefined,
        gender: gender || undefined,
        page,
        size: PAGE_SIZE,
      }),
    // Keeps the previous page visible while the next loads, instead of
    // flashing a skeleton on every page change.
    placeholderData: keepPreviousData,
  })

  const hasFilters = Boolean(search || status || gender)

  function clearFilters() {
    setSearchInput('')
    setStatus('')
    setGender('')
  }

  return (
    <PageContainer>
      <PageHeader
        title="Students"
        description={
          data ? `${data.totalElements} student${data.totalElements === 1 ? '' : 's'}` : undefined
        }
        action={
          can('student:create') ? (
            <Button
              onClick={() => navigate('/students/new')}
              leftIcon={<Plus className="size-4" aria-hidden="true" />}
            >
              Admit student
            </Button>
          ) : null
        }
      />

      <Card className="mb-4">
        <CardBody className="grid gap-3 sm:grid-cols-[1fr_auto_auto_auto]">
          <Input
            label="Search"
            hideLabel
            placeholder="Name, admission number or phone"
            leftIcon={<Search className="size-4" aria-hidden="true" />}
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
          />

          <select
            aria-label="Filter by status"
            className="min-h-10 rounded-md border border-ink-300 bg-white px-3 text-sm text-ink-700"
            value={status}
            onChange={(e) => setStatus(e.target.value as StudentStatus | '')}
          >
            <option value="">All statuses</option>
            <option value="ACTIVE">Active</option>
            <option value="INACTIVE">Inactive</option>
            <option value="GRADUATED">Graduated</option>
            <option value="TRANSFERRED">Transferred</option>
            <option value="WITHDRAWN">Withdrawn</option>
          </select>

          <select
            aria-label="Filter by gender"
            className="min-h-10 rounded-md border border-ink-300 bg-white px-3 text-sm text-ink-700"
            value={gender}
            onChange={(e) => setGender(e.target.value as Gender | '')}
          >
            <option value="">All genders</option>
            <option value="MALE">Male</option>
            <option value="FEMALE">Female</option>
            <option value="OTHER">Other</option>
          </select>

          {hasFilters && (
            <Button
              variant="ghost"
              onClick={clearFilters}
              leftIcon={<X className="size-4" aria-hidden="true" />}
            >
              Clear
            </Button>
          )}
        </CardBody>
      </Card>

      <Card>
        <CardBody className="p-0">
          {isPending && <TableSkeleton rows={6} columns={5} />}

          {isError && (
            <ErrorState
              message={error instanceof ApiError ? error.message : 'An unexpected error occurred.'}
              correlationId={error instanceof ApiError ? error.correlationId : undefined}
              onRetry={() => void refetch()}
            />
          )}

          {/* Two distinct empty states: nothing exists yet, versus filters
              matched nothing. Offering "Clear filters" on a brand-new school
              would be nonsense, and vice versa. */}
          {data && data.content.length === 0 && !hasFilters && (
            <EmptyState
              icon={<GraduationCap className="size-6" aria-hidden="true" />}
              title="No students yet"
              description="Admit your first student to start recording attendance and fees."
              action={
                can('student:create') ? (
                  <Button onClick={() => navigate('/students/new')}>Admit student</Button>
                ) : undefined
              }
            />
          )}

          {data && data.content.length === 0 && hasFilters && (
            <EmptyState
              icon={<Search className="size-6" aria-hidden="true" />}
              title="No students match those filters"
              description="Try a different search term, or clear the filters."
              action={<Button variant="secondary" onClick={clearFilters}>Clear filters</Button>}
            />
          )}

          {data && data.content.length > 0 && (
            <>
              {/* Table on wide screens */}
              <div className="hidden overflow-x-auto sm:block">
                <table className="w-full text-sm">
                  <thead className="border-b border-ink-200 text-left text-xs uppercase tracking-wide text-ink-500">
                    <tr>
                      <th scope="col" className="px-5 py-3 font-medium">Name</th>
                      <th scope="col" className="px-5 py-3 font-medium">Admission no.</th>
                      <th scope="col" className="px-5 py-3 font-medium">Age</th>
                      <th scope="col" className="px-5 py-3 font-medium">Guardian</th>
                      <th scope="col" className="px-5 py-3 font-medium">Status</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-ink-200">
                    {data.content.map((student) => (
                      <tr key={student.id} className="hover:bg-ink-50">
                        <td className="px-5 py-3">
                          <Link
                            to={`/students/${student.id}`}
                            className="font-medium text-brand-600 hover:text-brand-700"
                          >
                            {student.fullName}
                          </Link>
                          {student.campusName && (
                            <p className="text-xs text-ink-500">{student.campusName}</p>
                          )}
                        </td>
                        <td className="px-5 py-3 font-mono text-xs text-ink-600">
                          {student.admissionNumber}
                        </td>
                        <td className="px-5 py-3 text-ink-600">{student.age}</td>
                        <td className="px-5 py-3">
                          {student.primaryGuardianName ? (
                            <>
                              <p className="text-ink-700">{student.primaryGuardianName}</p>
                              <p className="text-xs text-ink-500">{student.primaryGuardianPhone}</p>
                            </>
                          ) : (
                            <span className="text-xs text-ink-400">Not recorded</span>
                          )}
                        </td>
                        <td className="px-5 py-3">
                          <Badge tone={STATUS_TONES[student.status]} withDot>
                            {student.status.charAt(0) + student.status.slice(1).toLowerCase()}
                          </Badge>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              {/* Cards on phones: a five-column table is unusable at 360px */}
              <ul className="divide-y divide-ink-200 sm:hidden">
                {data.content.map((student) => (
                  <li key={student.id} className="px-4 py-3">
                    <Link to={`/students/${student.id}`} className="block">
                      <div className="flex items-center justify-between gap-2">
                        <p className="font-medium text-ink-900">{student.fullName}</p>
                        <Badge tone={STATUS_TONES[student.status]}>
                          {student.status.charAt(0) + student.status.slice(1).toLowerCase()}
                        </Badge>
                      </div>
                      <p className="mt-0.5 font-mono text-xs text-ink-500">
                        {student.admissionNumber}
                      </p>
                      {student.primaryGuardianName && (
                        <p className="mt-1 text-xs text-ink-500">
                          {student.primaryGuardianName} · {student.primaryGuardianPhone}
                        </p>
                      )}
                    </Link>
                  </li>
                ))}
              </ul>

              <div className="flex items-center justify-between gap-3 border-t border-ink-200 px-5 py-3">
                <p className="text-xs text-ink-500">
                  Page {data.page + 1} of {data.totalPages}
                  {isFetching && ' · updating'}
                </p>
                <div className="flex gap-2">
                  <Button
                    variant="secondary"
                    size="sm"
                    disabled={data.first}
                    onClick={() => setPage((p) => Math.max(p - 1, 0))}
                  >
                    Previous
                  </Button>
                  <Button
                    variant="secondary"
                    size="sm"
                    disabled={data.last}
                    onClick={() => setPage((p) => p + 1)}
                  >
                    Next
                  </Button>
                </div>
              </div>
            </>
          )}
        </CardBody>
      </Card>
    </PageContainer>
  )
}

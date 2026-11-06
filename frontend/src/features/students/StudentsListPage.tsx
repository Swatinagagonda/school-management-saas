import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { FileSpreadsheet, GraduationCap, IdCard, Plus, Search } from 'lucide-react'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchStudents } from '@/api/endpoints/students'
import type { Gender, StudentStatus } from '@/api/types'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'
import { useDebounced } from '@/hooks/useDebounced'
import { fieldStyles } from '@/components/ui/fieldStyles'
import type { StudentSummary } from '@/api/types'
import { DataTable } from '@/components/data/DataTable'
import { type ClassFilter, type DataColumn, exportColumns, fetchAllPages, NO_CLASS_FILTER, type SortState, usePageFor, usePageSize } from '@/components/data/table'
import { ExportMenu } from '@/components/data/ExportMenu'
import { FilterBar } from '@/components/data/FilterBar'
import { useCampusScope } from '@/features/scope/useCampusScope'
import { localToday } from '@/lib/dates'
import { SectionIdCardsDialog } from './IdCards'
import { StudentRowActions } from './StudentRowActions'
import { showPhone } from '@/lib/phone'
import { STUDENT_STATUS_LABEL } from './statusLabels'

const STATUS_TONES: Record<StudentStatus, BadgeTone> = {
  ACTIVE: 'success',
  INACTIVE: 'neutral',
  GRADUATED: 'info',
  TRANSFERRED: 'warning',
  WITHDRAWN: 'danger',
}

function statusLabel(status: string) {
  return status.charAt(0) + status.slice(1).toLowerCase()
}

/**
 * The order the API is asked for. Age is the other way round from date of
 * birth: youngest first is the latest birthday first.
 */
function apiSort(sort: SortState): string {
  if (sort.key === 'age') return `dateOfBirth,${sort.direction === 'asc' ? 'desc' : 'asc'}`
  return `${sort.key},${sort.direction}`
}

const COLUMNS: DataColumn<StudentSummary>[] = [
  {
    key: 'name',
    header: 'Student',
    sortKey: 'name',
    value: (s) => s.fullName,
    cell: (s) => (
      <div className="flex items-center gap-3">
        <PersonPhoto name={s.fullName} photoUrl={s.photoUrl} size="sm" />
        {/* Capped, so a long campus or parent's name truncates instead of
            widening the column. */}
        <div className="min-w-0 max-w-52">
          <Link to={`/students/${s.id}`} className="font-medium text-ink-900 hover:text-brand-700">
            {s.fullName}
          </Link>
          {s.campusName && <p className="truncate text-xs text-ink-500">{s.campusName}</p>}
          {/* When the table is narrow the Guardian column is left out to keep
              it on screen, and the parent rides here instead. */}
          {s.primaryGuardianName && (
            <p className="truncate text-xs text-ink-500 @4xl:hidden">
              {s.primaryGuardianName} · {showPhone(s.primaryGuardianPhone)}
            </p>
          )}
          {/* The status, under the name at every width. */}
          <Badge tone={STATUS_TONES[s.status]} withDot className="mt-1">
            {STUDENT_STATUS_LABEL[s.status]}
          </Badge>
        </div>
      </div>
    ),
  },
  {
    key: 'admission',
    header: 'Admission no.',
    sortKey: 'admissionNumber',
    width: 170,
    value: (s) => s.admissionNumber,
    cell: (s) => <span className="font-mono text-xs text-ink-600">{s.admissionNumber}</span>,
  },
  {
    key: 'class',
    header: 'Class',
    sortKey: 'class',
    width: 110,
    value: (s) => s.className,
    cell: (s) =>
      s.className ? (
        <span className="whitespace-nowrap text-ink-800">{s.className} {s.sectionName}</span>
      ) : (
        <span className="whitespace-nowrap text-xs text-ink-500">Not placed</span>
      ),
  },
  { key: 'section', header: 'Section', exportOnly: true, value: (s) => s.sectionName },
  { key: 'gender', header: 'Gender', exportOnly: true, value: (s) => statusLabel(s.gender) },
  { key: 'dob', header: 'Date of birth', exportOnly: true, value: (s) => s.dateOfBirth },
  // Under its header, beside Class, rather than at the column's far edge.
  { key: 'age', header: 'Age', kind: 'number', align: 'left', sortKey: 'age', width: 56, value: (s) => s.age },
  { key: 'campus', header: 'Campus', exportOnly: true, value: (s) => s.campusName },
  {
    key: 'guardian',
    header: 'Primary guardian',
    hideWhenNarrow: true,
    value: (s) => s.primaryGuardianName,
    cell: (s) =>
      s.primaryGuardianName ? (
        <>
          <p className="text-ink-800">{s.primaryGuardianName}</p>
          <p className="text-xs text-ink-500">{showPhone(s.primaryGuardianPhone)}</p>
        </>
      ) : (
        <span className="text-xs text-ink-500">Not recorded</span>
      ),
  },
  { key: 'phone', header: 'Guardian phone', exportOnly: true, value: (s) => s.primaryGuardianPhone },
  // On screen the status sits under the name.
  { key: 'status', header: 'Status', exportOnly: true, value: (s) => STUDENT_STATUS_LABEL[s.status] },
  {
    // Its own last column, the same at every width: Edit, then "More". The row opens the profile.
    key: 'actions',
    header: 'Actions',
    screenOnly: true,
    align: 'right',
    width: 56,
    value: () => null,
    cell: (s) => <StudentRowActions student={s} />,
  },
]

export function StudentsListPage() {
  const { can } = useAuth()
  const navigate = useNavigate()
  const { campusId, campuses } = useCampusScope()

  const [searchInput, setSearchInput] = useState('')
  // Current students first (owner, 2026-11-06): those who left are on Former students, or under All statuses.
  const [status, setStatus] = useState<StudentStatus | ''>('ACTIVE')
  const [gender, setGender] = useState<Gender | ''>('')
  const [classFilter, setClassFilter] = useState<ClassFilter>(NO_CLASS_FILTER)
  const [idCards, setIdCards] = useState(false)
  const [pageSize, setPageSize] = usePageSize('students')
  const [sort, setSort] = useState<SortState>({ key: 'name', direction: 'asc' })

  // Debounced so typing does not fire a request per keystroke.
  const search = useDebounced(searchInput, 300)

  const filters = {
    search: search || undefined,
    status: status || undefined,
    gender: gender || undefined,
    campusId: campusId || undefined,
    classId: classFilter.classId || undefined,
    sectionId: classFilter.sectionId || undefined,
    // The export follows the order on screen.
    sort: apiSort(sort),
  }

  const [page, setPage] = usePageFor(JSON.stringify({ filters, pageSize }))

  const { data, isPending, isError, error, refetch, isFetching } = useQuery({
    queryKey: ['students', { ...filters, page, pageSize }],
    queryFn: () => fetchStudents({ ...filters, page, size: pageSize }),
    // Keeps the previous page visible while the next loads, instead of
    // flashing a skeleton on every page change.
    placeholderData: keepPreviousData,
  })

  // Active is where the list starts, so it is not counted as a filter to clear.
  const statusFiltered = status !== 'ACTIVE'
  const hasFilters = Boolean(search || statusFiltered || gender || campusId || classFilter.classId)

  function clearFilters() {
    setSearchInput('')
    setStatus('ACTIVE')
    setGender('')
    setClassFilter(NO_CLASS_FILTER)
  }

  async function buildExport() {
    const { rows, truncated } = await fetchAllPages((p, size) => fetchStudents({ ...filters, page: p, size }))
    const campus = campuses.find((c) => c.id === campusId)?.name
    return {
      truncated,
      request: {
        fileName: `students-${localToday()}`,
        title: 'Students',
        subtitle: [campus, `${rows.length} students`].filter(Boolean).join(' · '),
        columns: exportColumns(COLUMNS),
        rows,
      },
    }
  }

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Students"
        description={
          data ? `${data.totalElements} student${data.totalElements === 1 ? '' : 's'}` : undefined
        }
        action={
          <div className="flex flex-wrap gap-2">
            <ExportMenu build={buildExport} disabled={!data || data.totalElements === 0} />
            {can('id_card:bulk') && (
              <Button
                variant="secondary"
                onClick={() => setIdCards(true)}
                leftIcon={<IdCard className="size-4" aria-hidden="true" />}
              >
                ID cards
              </Button>
            )}
            {can('student:create') && (
              <Button
                variant="secondary"
                onClick={() => navigate('/students/bulk')}
                leftIcon={<FileSpreadsheet className="size-4" aria-hidden="true" />}
              >
                Admit from Excel
              </Button>
            )}
            {can('student:create') && (
              <Button
                onClick={() => navigate('/students/new')}
                leftIcon={<Plus className="size-4" aria-hidden="true" />}
              >
                Admit student
              </Button>
            )}
          </div>
        }
      />

      <FilterBar
        value={classFilter}
        onChange={setClassFilter}
        onClear={clearFilters}
        hasOtherFilters={Boolean(search || statusFiltered || gender)}
      >
        <div className="min-w-52 flex-1 basis-full sm:basis-64">
          <Input
            label="Search"
            hideLabel
            placeholder="Name, admission number or parent's phone"
            leftIcon={<Search className="size-4" aria-hidden="true" />}
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
          />
        </div>

        <div className="min-w-36 flex-1 sm:flex-none">
          <label htmlFor="student-status" className="mb-1 block text-xs font-medium text-ink-600">Status</label>
          <select
            id="student-status"
            className={fieldStyles}
            value={status}
            onChange={(e) => setStatus(e.target.value as StudentStatus | '')}
          >
            <option value="">All statuses</option>
            <option value="ACTIVE">Active</option>
            <option value="INACTIVE">Inactive</option>
            <option value="GRADUATED">Passed out</option>
            <option value="TRANSFERRED">Transferred</option>
            <option value="WITHDRAWN">Withdrawn</option>
          </select>
        </div>

        <div className="min-w-36 flex-1 sm:flex-none">
          <label htmlFor="student-gender" className="mb-1 block text-xs font-medium text-ink-600">Gender</label>
          <select
            id="student-gender"
            className={fieldStyles}
            value={gender}
            onChange={(e) => setGender(e.target.value as Gender | '')}
          >
            <option value="">All genders</option>
            <option value="MALE">Male</option>
            <option value="FEMALE">Female</option>
            <option value="OTHER">Other</option>
          </select>
        </div>
      </FilterBar>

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
            <DataTable
              columns={COLUMNS}
              page={data}
              rowKey={(s) => s.id}
              rowHref={(s) => `/students/${s.id}`}
              caption="Students"
              noun="students"
              onPageChange={setPage}
              pageSize={pageSize}
              onPageSizeChange={setPageSize}
              isFetching={isFetching}
              sort={sort}
              onSortChange={setSort}
              compact
              mobileRow={(student) => (
                <Link to={`/students/${student.id}`} className="block px-4 py-3.5 transition-colors active:bg-ink-50">
                  <div className="flex items-center justify-between gap-2">
                    <p className="font-medium text-ink-900">{student.fullName}</p>
                    <Badge tone={STATUS_TONES[student.status]}>{statusLabel(student.status)}</Badge>
                  </div>
                  <p className="mt-0.5 text-xs text-ink-500">
                    <span className="font-mono">{student.admissionNumber}</span>
                    {student.className && ` · ${student.className} ${student.sectionName ?? ''}`}
                  </p>
                  {student.primaryGuardianName && (
                    <p className="mt-1 text-xs text-ink-500">
                      {student.primaryGuardianName} · {student.primaryGuardianPhone}
                    </p>
                  )}
                </Link>
              )}
            />
          )}
        </CardBody>
      </Card>
      {idCards && <SectionIdCardsDialog initial={classFilter} onClose={() => setIdCards(false)} />}
    </PageContainer>
  )
}

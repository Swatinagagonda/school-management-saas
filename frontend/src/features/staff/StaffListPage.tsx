import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { IdCard, KeyRound, Plus, Search, Users } from 'lucide-react'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchStaff } from '@/api/endpoints/staff'
import type { StaffStatus, StaffSummary, StaffType } from '@/api/types'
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
import { DataTable } from '@/components/data/DataTable'
import { type DataColumn, exportColumns, fetchAllPages, NO_CLASS_FILTER, usePageFor, usePageSize } from '@/components/data/table'
import { ExportMenu } from '@/components/data/ExportMenu'
import { FilterBar } from '@/components/data/FilterBar'
import { useCampusScope } from '@/features/scope/useCampusScope'
import { localToday } from '@/lib/dates'
import { StaffRowActions } from './StaffRowActions'
import { IdCardPreviewDialog } from '@/features/students/IdCards'
import { showPhone } from '@/lib/phone'

const STATUS_TONES: Record<StaffStatus, BadgeTone> = {
  ACTIVE: 'success',
  ON_LEAVE: 'warning',
  RESIGNED: 'neutral',
  TERMINATED: 'danger',
  SUSPENDED: 'danger',
}

const TYPE_LABELS: Record<StaffType, string> = {
  TEACHING: 'Teaching',
  NON_TEACHING: 'Support',
  ADMIN: 'Administration',
}

/** Turns ON_LEAVE into "On leave" without a lookup table per screen. */
function humanise(value: string): string {
  const lower = value.replace(/_/g, ' ').toLowerCase()
  return lower.charAt(0).toUpperCase() + lower.slice(1)
}

const COLUMNS: DataColumn<StaffSummary>[] = [
  {
    key: 'name',
    header: 'Name',
    value: (m) => m.fullName,
    cell: (member) => (
      <div className="flex items-center gap-3">
        <PersonPhoto name={member.fullName} photoUrl={member.photoUrl} size="sm" />
        <div className="min-w-0">
          <Link to={`/staff/${member.id}`} className="font-medium text-ink-900 hover:text-brand-700">
            {member.fullName}
          </Link>
          <p className="flex items-center gap-1.5 text-xs text-ink-500">
            {TYPE_LABELS[member.staffType]}
            {member.hasLogin && (
              <span className="inline-flex items-center gap-0.5 text-brand-600" title="Has a sign-in account">
                <KeyRound className="size-3" aria-hidden="true" />
                <span className="sr-only">Has a sign-in account</span>
              </span>
            )}
          </p>
        </div>
      </div>
    ),
  },
  {
    key: 'employee',
    header: 'Employee no.',
    value: (m) => m.employeeNumber,
    cell: (m) => <span className="font-mono text-xs text-ink-600">{m.employeeNumber}</span>,
  },
  { key: 'type', header: 'Type', exportOnly: true, value: (m) => TYPE_LABELS[m.staffType] },
  {
    key: 'designation',
    header: 'Designation',
    value: (m) => m.designation,
    cell: (m) => (
      <>
        <span className="text-ink-800">{m.designation}</span>
        {m.department && <p className="text-xs text-ink-500">{m.department}</p>}
      </>
    ),
  },
  { key: 'department', header: 'Department', exportOnly: true, value: (m) => m.department },
  { key: 'campus', header: 'Campus', exportOnly: true, value: (m) => m.campusName },
  {
    key: 'contact',
    header: 'Contact',
    value: (m) => m.phone,
    cell: (m) => (
      <>
        {showPhone(m.phone)}
        {m.email && <p className="text-xs text-ink-500">{m.email}</p>}
      </>
    ),
  },
  { key: 'email', header: 'Email', exportOnly: true, value: (m) => m.email },
  {
    key: 'status',
    header: 'Status',
    value: (m) => humanise(m.status),
    cell: (m) => (
      <Badge tone={STATUS_TONES[m.status]} withDot>
        {humanise(m.status)}
      </Badge>
    ),
  },
  {
    key: 'actions',
    header: 'Actions',
    screenOnly: true,
    align: 'right',
    width: 56,
    value: () => null,
    cell: (m) => <StaffRowActions member={m} />,
  },
]

export function StaffListPage() {
  const { can } = useAuth()
  const navigate = useNavigate()
  const { campusId, campuses } = useCampusScope()

  const [idCards, setIdCards] = useState(false)
  const [searchInput, setSearchInput] = useState('')
  const [type, setType] = useState<StaffType | ''>('')
  const [status, setStatus] = useState<StaffStatus | ''>('')
  const [pageSize, setPageSize] = usePageSize('staff')

  const search = useDebounced(searchInput, 300)

  const filters = {
    search: search || undefined,
    type: type || undefined,
    status: status || undefined,
    campusId: campusId || undefined,
  }

  const [page, setPage] = usePageFor(JSON.stringify({ filters, pageSize }))

  const { data, isPending, isError, error, refetch, isFetching } = useQuery({
    queryKey: ['staff', { ...filters, page, pageSize }],
    queryFn: () => fetchStaff({ ...filters, page, size: pageSize }),
    placeholderData: keepPreviousData,
  })

  const hasFilters = Boolean(search || type || status || campusId)

  function clearFilters() {
    setSearchInput('')
    setType('')
    setStatus('')
  }

  async function buildExport() {
    const { rows, truncated } = await fetchAllPages((p, size) => fetchStaff({ ...filters, page: p, size }))
    const campus = campuses.find((c) => c.id === campusId)?.name
    return {
      truncated,
      request: {
        fileName: `staff-${localToday()}`,
        title: 'Teachers and staff',
        subtitle: [campus, `${rows.length} employees`].filter(Boolean).join(' · '),
        columns: exportColumns(COLUMNS),
        rows,
      },
    }
  }

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Teachers and staff"
        description={
          data ? `${data.totalElements} employee${data.totalElements === 1 ? '' : 's'}` : undefined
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
            {can('staff:create') && (
              <Button
                onClick={() => navigate('/staff/new')}
                leftIcon={<Plus className="size-4" aria-hidden="true" />}
              >
                Add staff
              </Button>
            )}
          </div>
        }
      />

      <FilterBar
        value={NO_CLASS_FILTER}
        onChange={() => {}}
        showClass={false}
        onClear={clearFilters}
        hasOtherFilters={Boolean(search || type || status)}
      >
        <div className="min-w-52 flex-1 basis-full sm:basis-64">
          <Input
            label="Search"
            hideLabel
            placeholder="Name, employee number or designation"
            leftIcon={<Search className="size-4" aria-hidden="true" />}
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
          />
        </div>

        <div className="min-w-36 flex-1 sm:flex-none">
          <label htmlFor="staff-type" className="mb-1 block text-xs font-medium text-ink-600">Type</label>
          <select
            id="staff-type"
            className={fieldStyles}
            value={type}
            onChange={(e) => setType(e.target.value as StaffType | '')}
          >
            <option value="">All types</option>
            <option value="TEACHING">Teaching</option>
            <option value="NON_TEACHING">Support</option>
            <option value="ADMIN">Administration</option>
          </select>
        </div>

        <div className="min-w-36 flex-1 sm:flex-none">
          <label htmlFor="staff-status" className="mb-1 block text-xs font-medium text-ink-600">Status</label>
          <select
            id="staff-status"
            className={fieldStyles}
            value={status}
            onChange={(e) => setStatus(e.target.value as StaffStatus | '')}
          >
            <option value="">All statuses</option>
            <option value="ACTIVE">Active</option>
            <option value="ON_LEAVE">On leave</option>
            <option value="RESIGNED">Resigned</option>
            <option value="TERMINATED">Terminated</option>
            <option value="SUSPENDED">Suspended</option>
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

          {data && data.content.length === 0 && !hasFilters && (
            <EmptyState
              icon={<Users className="size-6" aria-hidden="true" />}
              title="No staff yet"
              description="Add your teachers and support staff so they can be assigned classes."
              action={
                can('staff:create') ? (
                  <Button onClick={() => navigate('/staff/new')}>Add staff</Button>
                ) : undefined
              }
            />
          )}

          {data && data.content.length === 0 && hasFilters && (
            <EmptyState
              icon={<Search className="size-6" aria-hidden="true" />}
              title="No staff match those filters"
              description="Try a different search term, or clear the filters."
              action={<Button variant="secondary" onClick={clearFilters}>Clear filters</Button>}
            />
          )}

          {data && data.content.length > 0 && (
            <DataTable
              columns={COLUMNS}
              page={data}
              rowKey={(m) => m.id}
              rowHref={(m) => `/staff/${m.id}`}
              caption="Teachers and staff"
              noun="staff"
              onPageChange={setPage}
              pageSize={pageSize}
              onPageSizeChange={setPageSize}
              isFetching={isFetching}
              mobileRow={(member) => (
                <Link to={`/staff/${member.id}`} className="block px-4 py-3.5 transition-colors active:bg-ink-50">
                  <div className="flex items-center justify-between gap-2">
                    <p className="font-medium text-ink-900">{member.fullName}</p>
                    <Badge tone={STATUS_TONES[member.status]}>{humanise(member.status)}</Badge>
                  </div>
                  <p className="mt-0.5 text-xs text-ink-500">
                    {member.designation} · {TYPE_LABELS[member.staffType]}
                  </p>
                  <p className="mt-0.5 font-mono text-xs text-ink-500">{member.employeeNumber}</p>
                </Link>
              )}
            />
          )}
        </CardBody>
      </Card>
      {idCards && <IdCardPreviewDialog target={{ kind: 'allStaff' }} onClose={() => setIdCards(false)} />}
    </PageContainer>
  )
}

import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { KeyRound, Plus, Search, Users, X } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchStaff } from '@/api/endpoints/staff'
import type { StaffStatus, StaffType } from '@/api/types'
import { Avatar } from '@/components/ui/Avatar'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { Pagination } from '@/components/ui/Pagination'
import { Table, TBody, Td, Th, THead, Tr } from '@/components/ui/Table'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'
import { useDebounced } from '@/hooks/useDebounced'
import { fieldStyles } from '@/components/ui/fieldStyles'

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

const PAGE_SIZE = 20

/** Turns ON_LEAVE into "On leave" without a lookup table per screen. */
function humanise(value: string): string {
  const lower = value.replace(/_/g, ' ').toLowerCase()
  return lower.charAt(0).toUpperCase() + lower.slice(1)
}

export function StaffListPage() {
  const { can } = useAuth()
  const navigate = useNavigate()

  const [searchInput, setSearchInput] = useState('')
  const [type, setType] = useState<StaffType | ''>('')
  const [status, setStatus] = useState<StaffStatus | ''>('')
  const [page, setPage] = useState(0)

  const search = useDebounced(searchInput, 300)

  // Any filter change invalidates the page number: staying on page 4 of a
  // result set that now has one page shows an empty screen.
  useEffect(() => {
    setPage(0)
  }, [search, type, status])

  const { data, isPending, isError, error, refetch, isFetching } = useQuery({
    queryKey: ['staff', { search, type, status, page }],
    queryFn: () =>
      fetchStaff({
        search: search || undefined,
        type: type || undefined,
        status: status || undefined,
        page,
        size: PAGE_SIZE,
      }),
    placeholderData: keepPreviousData,
  })

  const hasFilters = Boolean(search || type || status)

  function clearFilters() {
    setSearchInput('')
    setType('')
    setStatus('')
  }

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Teachers and staff"
        description={
          data ? `${data.totalElements} employee${data.totalElements === 1 ? '' : 's'}` : undefined
        }
        action={
          can('staff:create') ? (
            <Button
              onClick={() => navigate('/staff/new')}
              leftIcon={<Plus className="size-4" aria-hidden="true" />}
            >
              Add staff
            </Button>
          ) : null
        }
      />

      <Card className="mb-4">
        <CardBody className="grid gap-3 sm:grid-cols-[1fr_auto_auto_auto]">
          <Input
            label="Search"
            hideLabel
            placeholder="Name, employee number or designation"
            leftIcon={<Search className="size-4" aria-hidden="true" />}
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
          />

          <select
            aria-label="Filter by type"
            className={fieldStyles}
            value={type}
            onChange={(e) => setType(e.target.value as StaffType | '')}
          >
            <option value="">All types</option>
            <option value="TEACHING">Teaching</option>
            <option value="NON_TEACHING">Support</option>
            <option value="ADMIN">Administration</option>
          </select>

          <select
            aria-label="Filter by status"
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
            <>
              <Table containerClassName="hidden sm:block">
                <THead>
                  <Th>Name</Th>
                  <Th>Employee no.</Th>
                  <Th>Designation</Th>
                  <Th>Contact</Th>
                  <Th>Status</Th>
                </THead>
                <TBody>
                  {data.content.map((member) => (
                    <Tr key={member.id}>
                      <Td>
                        <div className="flex items-center gap-3">
                          <Avatar name={member.fullName} size="sm" />
                          <div className="min-w-0">
                            <Link
                              to={`/staff/${member.id}`}
                              className="font-medium text-ink-900 hover:text-brand-700"
                            >
                              {member.fullName}
                            </Link>
                            <p className="flex items-center gap-1.5 text-xs text-ink-500">
                              {TYPE_LABELS[member.staffType]}
                              {member.hasLogin && (
                                <span
                                  className="inline-flex items-center gap-0.5 text-brand-600"
                                  title="Has a sign-in account"
                                >
                                  <KeyRound className="size-3" aria-hidden="true" />
                                  <span className="sr-only">Has a sign-in account</span>
                                </span>
                              )}
                            </p>
                          </div>
                        </div>
                      </Td>
                      <Td className="font-mono text-xs text-ink-600">{member.employeeNumber}</Td>
                      <Td>
                        <span className="text-ink-800">{member.designation}</span>
                        {member.department && <p className="text-xs text-ink-500">{member.department}</p>}
                      </Td>
                      <Td>
                        {member.phone}
                        {member.email && <p className="text-xs text-ink-500">{member.email}</p>}
                      </Td>
                      <Td>
                        <Badge tone={STATUS_TONES[member.status]} withDot>
                          {humanise(member.status)}
                        </Badge>
                      </Td>
                    </Tr>
                  ))}
                </TBody>
              </Table>

              {/* Cards on phones: a five-column table is unusable at 360px */}
              <ul className="divide-y divide-ink-100 sm:hidden">
                {data.content.map((member) => (
                  <li key={member.id}>
                    <Link to={`/staff/${member.id}`} className="block px-4 py-3.5 transition-colors active:bg-ink-50">
                      <div className="flex items-center justify-between gap-2">
                        <p className="font-medium text-ink-900">{member.fullName}</p>
                        <Badge tone={STATUS_TONES[member.status]}>{humanise(member.status)}</Badge>
                      </div>
                      <p className="mt-0.5 text-xs text-ink-500">
                        {member.designation} · {TYPE_LABELS[member.staffType]}
                      </p>
                      <p className="mt-0.5 font-mono text-xs text-ink-500">
                        {member.employeeNumber}
                      </p>
                    </Link>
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
                isFetching={isFetching}
                noun="staff"
              />
            </>
          )}
        </CardBody>
      </Card>
    </PageContainer>
  )
}

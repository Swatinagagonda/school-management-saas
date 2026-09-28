import { useQuery } from '@tanstack/react-query'
import { X } from 'lucide-react'
import type { ReactNode } from 'react'
import { fetchClasses } from '@/api/endpoints/academics'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { useCampusScope } from '@/features/scope/useCampusScope'
import { NO_CLASS_FILTER, type ClassFilter } from './table'

interface FilterBarProps {
  value: ClassFilter
  onChange: (value: ClassFilter) => void
  /** Staff lists have no class; they show campus only. */
  showClass?: boolean
  /** Page-specific filters (search, status, dates), laid out alongside. */
  children?: ReactNode
  /** Shown when anything is narrowed; clears the page's own filters too. */
  onClear?: () => void
  hasOtherFilters?: boolean
}

/**
 * Campus → Class → Section, the same on every list.
 *
 * Campus is the workspace-wide choice (the header picker writes the same
 * value), so it is shown here only when the school has more than one.
 * Choosing a campus narrows the classes offered; choosing a class offers its
 * sections; changing a level clears the levels under it.
 */
export function FilterBar({
  value,
  onChange,
  showClass = true,
  children,
  onClear,
  hasOtherFilters = false,
}: FilterBarProps) {
  const { can } = useAuth()
  const { campusId, setCampusId, campuses, hasChoice } = useCampusScope()

  const classesQuery = useQuery({
    queryKey: ['academics', 'classes'],
    queryFn: fetchClasses,
    enabled: showClass && can('academics:read'),
    staleTime: 5 * 60_000,
  })

  const classes = (classesQuery.data ?? []).filter(
    (c) => !campusId || c.campusId == null || c.campusId === campusId,
  )
  const chosenClass = classes.find((c) => c.id === value.classId)
  const narrowed = Boolean(campusId || value.classId || value.sectionId || hasOtherFilters)

  return (
    <Card className="mb-4">
      <CardBody className="flex flex-wrap items-end gap-3">
        {hasChoice && (
          <div className="min-w-40 flex-1 sm:flex-none">
            <label htmlFor="filter-campus" className="mb-1 block text-xs font-medium text-ink-600">Campus</label>
            <select
              id="filter-campus"
              className={fieldStyles}
              value={campusId}
              onChange={(e) => {
                setCampusId(e.target.value)
                onChange(NO_CLASS_FILTER)
              }}
            >
              <option value="">All campuses</option>
              {campuses.map((c) => (
                <option key={c.id} value={c.id}>{c.name}</option>
              ))}
            </select>
          </div>
        )}

        {showClass && classesQuery.isSuccess && (
          <>
            <div className="min-w-36 flex-1 sm:flex-none">
              <label htmlFor="filter-class" className="mb-1 block text-xs font-medium text-ink-600">Class</label>
              <select
                id="filter-class"
                className={fieldStyles}
                value={value.classId}
                onChange={(e) => onChange({ classId: e.target.value, sectionId: '' })}
              >
                <option value="">All classes</option>
                {classes.map((c) => (
                  <option key={c.id} value={c.id}>{c.name}</option>
                ))}
              </select>
            </div>
            <div className="min-w-32 flex-1 sm:flex-none">
              <label htmlFor="filter-section" className="mb-1 block text-xs font-medium text-ink-600">Section</label>
              <select
                id="filter-section"
                className={fieldStyles}
                value={value.sectionId}
                disabled={!chosenClass}
                onChange={(e) => onChange({ ...value, sectionId: e.target.value })}
              >
                <option value="">{chosenClass ? 'All sections' : 'Choose a class'}</option>
                {chosenClass?.sections.map((s) => (
                  <option key={s.id} value={s.id}>{s.name}</option>
                ))}
              </select>
            </div>
          </>
        )}

        {children}

        {narrowed && onClear && (
          <Button
            variant="ghost"
            onClick={() => {
              setCampusId('')
              onChange(NO_CLASS_FILTER)
              onClear()
            }}
            leftIcon={<X className="size-4" aria-hidden="true" />}
          >
            Clear
          </Button>
        )}
      </CardBody>
    </Card>
  )
}

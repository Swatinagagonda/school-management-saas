import { ChevronLeft, ChevronRight } from 'lucide-react'
import { Button } from './Button'

interface PaginationProps {
  /** Zero-based, as the API pages. */
  page: number
  totalPages: number
  totalElements?: number
  size?: number
  first: boolean
  last: boolean
  onChange: (page: number) => void
  /** Shown as a quiet "Updating" while the next page loads. */
  isFetching?: boolean
  /** What is being counted, plural: "students". */
  noun?: string
}

/** The footer of every paged list: where you are, and the way on. */
export function Pagination({
  page,
  totalPages,
  totalElements,
  size,
  first,
  last,
  onChange,
  isFetching,
  noun = 'results',
}: PaginationProps) {
  const from = size != null && totalElements != null ? Math.min(page * size + 1, totalElements) : null
  const to = size != null && totalElements != null ? Math.min((page + 1) * size, totalElements) : null

  return (
    <div className="flex flex-col gap-3 border-t border-ink-100 px-5 py-3 sm:flex-row sm:items-center sm:justify-between">
      <p className="text-sm text-ink-500" aria-live="polite">
        {from != null && to != null && totalElements != null ? (
          <>
            Showing <span className="font-medium text-ink-800 tabular">{from}</span>–
            <span className="font-medium text-ink-800 tabular">{to}</span> of{' '}
            <span className="font-medium text-ink-800 tabular">{totalElements}</span> {noun}
          </>
        ) : (
          <>
            Page {page + 1} of {Math.max(totalPages, 1)}
          </>
        )}
        {isFetching && <span className="ml-2 text-ink-500">· Updating</span>}
      </p>
      <div className="flex items-center gap-2">
        <Button
          variant="secondary"
          size="sm"
          disabled={first}
          onClick={() => onChange(Math.max(page - 1, 0))}
          leftIcon={<ChevronLeft className="size-4" aria-hidden="true" />}
        >
          Previous
        </Button>
        <span className="hidden text-sm text-ink-500 tabular sm:inline">
          {page + 1} / {Math.max(totalPages, 1)}
        </span>
        <Button
          variant="secondary"
          size="sm"
          disabled={last}
          onClick={() => onChange(page + 1)}
          rightIcon={<ChevronRight className="size-4" aria-hidden="true" />}
        >
          Next
        </Button>
      </div>
    </div>
  )
}

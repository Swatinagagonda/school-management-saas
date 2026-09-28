import { useQuery } from '@tanstack/react-query'
import { Search, X } from 'lucide-react'
import { useEffect, useId, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { fetchStudents } from '@/api/endpoints/students'
import { useDebounced } from '@/hooks/useDebounced'
import { cn } from '@/lib/cn'

/**
 * Find any student from anywhere: name, admission number or a parent's phone.
 *
 * A combobox: arrow keys move through the matches, Enter opens one, Escape
 * closes. On phones it starts as an icon and opens across the header.
 */
export function GlobalStudentSearch() {
  const navigate = useNavigate()
  const listId = useId()
  const inputRef = useRef<HTMLInputElement>(null)
  const rootRef = useRef<HTMLDivElement>(null)
  const [text, setText] = useState('')
  const [open, setOpen] = useState(false)
  const [expanded, setExpanded] = useState(false) // phones only
  const term = useDebounced(text.trim(), 250)
  // The highlighted match goes back to the first whenever the term changes.
  const [activeState, setActiveState] = useState({ term, index: 0 })
  const active = activeState.term === term ? activeState.index : 0
  const setActive = (update: (i: number) => number) =>
    setActiveState({ term, index: update(active) })

  const results = useQuery({
    queryKey: ['students', 'quick-search', term],
    queryFn: () => fetchStudents({ search: term, size: 8, sort: 'firstName,asc' }),
    enabled: term.length >= 2,
    staleTime: 30_000,
  })
  const matches = term.length >= 2 ? (results.data?.content ?? []) : []

  useEffect(() => {
    if (!open) return
    function onPointerDown(event: PointerEvent) {
      if (!rootRef.current?.contains(event.target as Node)) {
        setOpen(false)
        setExpanded(false)
      }
    }
    document.addEventListener('pointerdown', onPointerDown)
    return () => document.removeEventListener('pointerdown', onPointerDown)
  }, [open])

  function go(id: string) {
    setOpen(false)
    setExpanded(false)
    setText('')
    navigate(`/students/${id}`)
  }

  function onKeyDown(event: React.KeyboardEvent<HTMLInputElement>) {
    if (event.key === 'ArrowDown') {
      event.preventDefault()
      setOpen(true)
      setActive((i) => Math.min(i + 1, Math.max(matches.length - 1, 0)))
    } else if (event.key === 'ArrowUp') {
      event.preventDefault()
      setActive((i) => Math.max(i - 1, 0))
    } else if (event.key === 'Enter') {
      const chosen = matches[active]
      if (chosen) {
        event.preventDefault()
        go(chosen.id)
      }
    } else if (event.key === 'Escape') {
      setOpen(false)
      setExpanded(false)
    }
  }

  const showList = open && term.length >= 2

  return (
    // cn() joins classes without resolving conflicts, so the two positions are
    // chosen here rather than both applied.
    <div
      ref={rootRef}
      className={expanded ? 'absolute inset-x-3 top-3 z-30 sm:relative sm:inset-auto sm:top-auto' : 'relative'}
    >
      {!expanded && (
        <button
          type="button"
          className="flex size-10 items-center justify-center rounded-lg text-ink-600 hover:bg-ink-100 sm:hidden"
          aria-label="Search students"
          onClick={() => {
            setExpanded(true)
            setTimeout(() => inputRef.current?.focus(), 0)
          }}
        >
          <Search className="size-5" aria-hidden="true" />
        </button>
      )}

      <div className={cn('relative', expanded ? 'block' : 'hidden sm:block')}>
        <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-ink-400" aria-hidden="true" />
        <input
          ref={inputRef}
          type="search"
          role="combobox"
          aria-expanded={showList}
          aria-controls={listId}
          aria-autocomplete="list"
          aria-activedescendant={showList && matches[active] ? `${listId}-${active}` : undefined}
          aria-label="Search students by name, admission number or parent's phone"
          placeholder="Search students"
          className="h-10 w-full rounded-lg border border-ink-200 bg-white pl-9 pr-9 text-sm [&::-webkit-search-cancel-button]:hidden text-ink-900 placeholder:text-ink-400 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20 sm:w-56 lg:w-72"
          value={text}
          onChange={(e) => {
            setText(e.target.value)
            setOpen(true)
          }}
          onFocus={() => setOpen(true)}
          onKeyDown={onKeyDown}
        />
        {expanded && (
          <button
            type="button"
            className="absolute right-2 top-1/2 -translate-y-1/2 rounded p-1 text-ink-400 hover:text-ink-700 sm:hidden"
            aria-label="Close search"
            onClick={() => {
              setExpanded(false)
              setOpen(false)
            }}
          >
            <X className="size-4" aria-hidden="true" />
          </button>
        )}

        {showList && (
          <ul
            id={listId}
            role="listbox"
            className="absolute left-0 right-0 top-full z-40 mt-1 max-h-80 overflow-auto rounded-lg border border-ink-200 bg-white py-1 shadow-overlay sm:w-80"
          >
            {results.isFetching && matches.length === 0 && (
              <li className="px-3 py-2 text-sm text-ink-500">Searching…</li>
            )}
            {!results.isFetching && matches.length === 0 && (
              <li className="px-3 py-2 text-sm text-ink-500">No student matches “{term}”.</li>
            )}
            {matches.map((s, i) => (
              <li
                key={s.id}
                id={`${listId}-${i}`}
                role="option"
                aria-selected={i === active}
                className={cn('cursor-pointer px-3 py-2 text-sm', i === active ? 'bg-brand-50' : 'hover:bg-ink-50')}
                onMouseEnter={() => setActive(() => i)}
                onMouseDown={(e) => e.preventDefault()}
                onClick={() => go(s.id)}
              >
                <span className="block font-medium text-ink-900">{s.fullName}</span>
                <span className="block text-xs text-ink-500">
                  {s.admissionNumber}
                  {s.primaryGuardianPhone && ` · ${s.primaryGuardianName ?? 'Parent'} ${s.primaryGuardianPhone}`}
                </span>
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  )
}

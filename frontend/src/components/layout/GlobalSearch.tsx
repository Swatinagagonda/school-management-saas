import { useQuery } from '@tanstack/react-query'
import { GraduationCap, Search, Users, X } from 'lucide-react'
import { useEffect, useId, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { fetchStaff } from '@/api/endpoints/staff'
import { fetchStudents } from '@/api/endpoints/students'
import { useAuth } from '@/features/auth/AuthProvider'
import { useDebounced } from '@/hooks/useDebounced'
import { cn } from '@/lib/cn'

/** One row in the list: a student or a member of staff, flattened for the keyboard. */
interface Hit {
  kind: 'student' | 'staff'
  id: string
  title: string
  subtitle: string
}

const GROUPS = [
  { kind: 'student' as const, label: 'Students', icon: GraduationCap, path: '/students' },
  { kind: 'staff' as const, label: 'Teachers & staff', icon: Users, path: '/staff' },
]

/**
 * Find anyone from anywhere: a student by name, admission number or a parent's
 * phone, or a member of staff by name, employee number, phone or designation.
 *
 * Each kind is searched only if the viewer may read it, so a teacher who
 * cannot see the staff register never sees staff matches -- and never learns
 * a colleague exists from a search box. The backend enforces the same thing;
 * this only keeps the UI honest about it.
 *
 * A combobox: arrow keys move through every match regardless of its group,
 * Enter opens one, Escape closes. On phones it starts as an icon and opens
 * across the header.
 */
export function GlobalSearch() {
  const navigate = useNavigate()
  const { can } = useAuth()
  const listId = useId()
  const inputRef = useRef<HTMLInputElement>(null)
  const rootRef = useRef<HTMLDivElement>(null)
  const [text, setText] = useState('')
  const [open, setOpen] = useState(false)
  const [expanded, setExpanded] = useState(false) // phones only
  const term = useDebounced(text.trim(), 250)

  const maySeeStudents = can('student:read')
  const maySeeStaff = can('staff:read')
  const enabled = term.length >= 2

  // The highlighted match goes back to the first whenever the term changes.
  const [activeState, setActiveState] = useState({ term, index: 0 })
  const active = activeState.term === term ? activeState.index : 0
  const setActive = (update: (i: number) => number) =>
    setActiveState({ term, index: update(active) })

  const students = useQuery({
    queryKey: ['students', 'quick-search', term],
    queryFn: () => fetchStudents({ search: term, size: 5, sort: 'firstName,asc' }),
    enabled: enabled && maySeeStudents,
    staleTime: 30_000,
  })
  const staff = useQuery({
    queryKey: ['staff', 'quick-search', term],
    queryFn: () => fetchStaff({ search: term, size: 5 }),
    enabled: enabled && maySeeStaff,
    staleTime: 30_000,
  })

  const hits: Hit[] = !enabled
    ? []
    : [
        ...(students.data?.content ?? []).map((s): Hit => ({
          kind: 'student',
          id: s.id,
          title: s.fullName,
          subtitle: [
            s.admissionNumber,
            s.primaryGuardianPhone && `${s.primaryGuardianName ?? 'Parent'} ${s.primaryGuardianPhone}`,
          ]
            .filter(Boolean)
            .join(' · '),
        })),
        ...(staff.data?.content ?? []).map((s): Hit => ({
          kind: 'staff',
          id: s.id,
          title: s.fullName,
          subtitle: [s.employeeNumber, s.designation, s.phone].filter(Boolean).join(' · '),
        })),
      ]

  // Still fetching only counts for the kinds actually being asked for.
  const fetching =
    (maySeeStudents && students.isFetching) || (maySeeStaff && staff.isFetching)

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

  function go(hit: Hit) {
    setOpen(false)
    setExpanded(false)
    setText('')
    navigate(`${hit.kind === 'student' ? '/students' : '/staff'}/${hit.id}`)
  }

  function onKeyDown(event: React.KeyboardEvent<HTMLInputElement>) {
    if (event.key === 'ArrowDown') {
      event.preventDefault()
      setOpen(true)
      setActive((i) => Math.min(i + 1, Math.max(hits.length - 1, 0)))
    } else if (event.key === 'ArrowUp') {
      event.preventDefault()
      setActive((i) => Math.max(i - 1, 0))
    } else if (event.key === 'Enter') {
      const chosen = hits[active]
      if (chosen) {
        event.preventDefault()
        go(chosen)
      }
    } else if (event.key === 'Escape') {
      setOpen(false)
      setExpanded(false)
    }
  }

  const showList = open && enabled
  // What this box can actually find, so the placeholder never promises staff
  // to someone who may not see them.
  const what = maySeeStudents && maySeeStaff ? 'students and staff' : maySeeStaff ? 'staff' : 'students'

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
          aria-label={`Search ${what}`}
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
          aria-activedescendant={showList && hits[active] ? `${listId}-${active}` : undefined}
          aria-label={
            maySeeStaff && maySeeStudents
              ? "Search students by name, admission number or parent's phone, and staff by name, employee number or designation"
              : maySeeStaff
                ? 'Search staff by name, employee number, phone or designation'
                : "Search students by name, admission number or parent's phone"
          }
          placeholder={`Search ${what}`}
          className="h-10 w-full rounded-lg border border-ink-200 bg-white pl-9 pr-9 text-sm [&::-webkit-search-cancel-button]:hidden text-ink-900 placeholder:text-ink-500 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20 sm:w-36 md:w-40 lg:w-48 2xl:w-64"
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
            className="absolute left-0 right-0 top-full z-40 mt-1 max-h-96 overflow-auto rounded-lg border border-ink-200 bg-white py-1 shadow-overlay sm:w-96"
          >
            {fetching && hits.length === 0 && (
              <li className="px-3 py-2 text-sm text-ink-500">Searching…</li>
            )}
            {!fetching && hits.length === 0 && (
              <li className="px-3 py-2 text-sm text-ink-500">Nothing matches “{term}”.</li>
            )}

            {GROUPS.filter((group) => hits.some((hit) => hit.kind === group.kind)).map((group) => (
              <li key={group.kind}>
                {/* A heading inside a listbox must not be an option itself. */}
                <p
                  role="presentation"
                  className="flex items-center gap-1.5 px-3 pb-1 pt-2 text-[11px] font-semibold uppercase tracking-wide text-ink-500"
                >
                  <group.icon className="size-3" aria-hidden="true" />
                  {group.label}
                </p>
                <ul role="presentation">
                  {hits.map((hit, i) =>
                    hit.kind !== group.kind ? null : (
                      <li
                        key={`${hit.kind}-${hit.id}`}
                        id={`${listId}-${i}`}
                        role="option"
                        aria-selected={i === active}
                        className={cn(
                          'cursor-pointer px-3 py-2 text-sm',
                          i === active ? 'bg-brand-50' : 'hover:bg-ink-50',
                        )}
                        onMouseEnter={() => setActive(() => i)}
                        onMouseDown={(e) => e.preventDefault()}
                        onClick={() => go(hit)}
                      >
                        <span className="block font-medium text-ink-900">{hit.title}</span>
                        <span className="block text-xs text-ink-500">{hit.subtitle}</span>
                      </li>
                    ),
                  )}
                </ul>
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  )
}

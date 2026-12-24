import { useQuery } from '@tanstack/react-query'
import { CheckCircle2, School, Search, TriangleAlert, User } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { fetchIdCardReadiness } from '@/api/endpoints/studentPdfs'
import { fetchStudents } from '@/api/endpoints/students'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { useDebounced } from '@/hooks/useDebounced'

/**
 * "Ready to print?" (owner, 2026-12-11: ID card management arranged around what a school does): which design prints
 * for students and for staff, and how many still have no photo, with where to change either.
 */
export function ReadyToPrint({ studentDesign, staffDesign, canStaff }: {
  studentDesign: string
  staffDesign: string | null
  canStaff: boolean
}) {
  const ready = useQuery({ queryKey: ['id-cards', 'readiness'], queryFn: fetchIdCardReadiness, staleTime: 30_000 })
  const r = ready.data
  const missing = r ? r.studentsWithoutPhoto + (canStaff ? r.staffWithoutPhoto : 0) : 0
  return (
    <Card className="mb-4" data-testid="ready-to-print">
      <CardBody className="flex flex-wrap items-start gap-x-8 gap-y-3">
        <div className="flex items-center gap-2">
          {r && missing === 0
            ? <CheckCircle2 className="size-5 text-success-600" aria-hidden="true" />
            : <TriangleAlert className="size-5 text-warning-600" aria-hidden="true" />}
          <p className="text-sm font-semibold text-ink-900">Ready to print?</p>
        </div>
        <dl className="flex flex-wrap gap-x-8 gap-y-2 text-sm">
          <div>
            <dt className="text-xs text-ink-600">Student cards print in</dt>
            <dd className="font-medium text-ink-900">{studentDesign}</dd>
          </div>
          {canStaff && staffDesign && (
            <div>
              <dt className="text-xs text-ink-600">Staff cards print in</dt>
              <dd className="font-medium text-ink-900">{staffDesign}</dd>
            </div>
          )}
          {r && (
            <div>
              <dt className="text-xs text-ink-600">Photos</dt>
              <dd className={missing ? 'font-medium text-warning-800' : 'font-medium text-success-700'}>
                {missing === 0 ? 'Everyone has a photo'
                  : [r.studentsWithoutPhoto ? `${r.studentsWithoutPhoto} of ${r.students} students without a photo` : null,
                    canStaff && r.staffWithoutPhoto ? `${r.staffWithoutPhoto} of ${r.staff} staff without a photo` : null]
                    .filter(Boolean).join(' · ')}
              </dd>
            </div>
          )}
        </dl>
        <Link to="/id-cards/design" className="ml-auto self-center text-sm font-medium text-brand-700 hover:underline">
          Change the design
        </Link>
        {missing > 0 && (
          <p className="basis-full text-xs text-ink-600">
            Printing a class shows exactly who has no photo, each linked to their page to add one.
          </p>
        )}
      </CardBody>
    </Card>
  )
}

/**
 * The quick prints (owner, 2026-12-11): every student's card in one file, class by class; and one student's card,
 * found by name or admission number.
 */
export function QuickPrints({ onWholeSchool, onStudent }: {
  onWholeSchool: () => void
  onStudent: (student: { id: string; name: string }) => void
}) {
  const [search, setSearch] = useState('')
  const term = useDebounced(search.trim(), 300)
  const found = useQuery({
    queryKey: ['id-cards', 'find-student', term],
    queryFn: () => fetchStudents({ search: term, size: 6 }),
    enabled: term.length >= 2,
  })
  return (
    <div className="mb-4 grid gap-4 md:grid-cols-2">
      <Card>
        <CardBody className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <School className="size-5 text-brand-600" aria-hidden="true" />
            <div>
              <p className="text-sm font-semibold text-ink-900">The whole school</p>
              <p className="text-xs text-ink-600">Every student's card in one file, class by class.</p>
            </div>
          </div>
          <Button variant="secondary" onClick={onWholeSchool}>Print the whole school</Button>
        </CardBody>
      </Card>
      <Card>
        <CardBody className="space-y-2">
          <div className="flex items-center gap-3">
            <User className="size-5 text-brand-600" aria-hidden="true" />
            <p className="text-sm font-semibold text-ink-900">One student's card</p>
          </div>
          <label className="relative block">
            <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-ink-400" aria-hidden="true" />
            <input value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Name or admission number"
              aria-label="Find a student" className="h-10 w-full rounded-lg border border-ink-200 pl-9 pr-3 text-sm" />
          </label>
          {term.length >= 2 && found.data && (
            <ul className="divide-y divide-ink-100 rounded-lg border border-ink-200" aria-label="Students found">
              {found.data.content.length === 0 && <li className="px-3 py-2 text-sm text-ink-600">No student found.</li>}
              {found.data.content.map((s) => (
                <li key={s.id}>
                  <button type="button" onClick={() => onStudent({ id: s.id, name: s.fullName })}
                    className="flex w-full items-center justify-between px-3 py-2 text-left text-sm hover:bg-ink-50">
                    <span className="font-medium text-ink-900">{s.fullName}</span>
                    <span className="text-xs text-ink-600">{[s.className, s.sectionName].filter(Boolean).join(' ')} · {s.admissionNumber}</span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </CardBody>
      </Card>
    </div>
  )
}

import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Search, X } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { addOptionalTakers, fetchOptionalTakers, removeOptionalTaker } from '@/api/endpoints/finance'
import { fetchStudents } from '@/api/endpoints/students'
import type { FeeHeadResponse } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import { Modal } from '@/components/ui/Modal'
import { useToast } from '@/components/ui/ToastProvider'
import { useDebounced } from '@/hooks/useDebounced'

/**
 * Who takes an optional fee this school year (owner, 2026-12-07): transport, a trip, a club. Only they are billed
 * it, at the amount and as often as their class fee list says. Whoever may change Fee setup adds and removes;
 * everyone who sees fees reads the list.
 */
export function OptionalFeeDialog({ head, canManage, onClose }: {
  head: FeeHeadResponse
  canManage: boolean
  onClose: () => void
}) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [search, setSearch] = useState('')
  const debounced = useDebounced(search.trim(), 300)
  const takers = useQuery({ queryKey: ['fees', 'optional', head.id], queryFn: () => fetchOptionalTakers(head.id) })
  const found = useQuery({
    queryKey: ['students', 'search', debounced],
    queryFn: () => fetchStudents({ search: debounced, size: 8 }),
    enabled: canManage && debounced.length >= 2,
  })
  const refresh = () => void queryClient.invalidateQueries({ queryKey: ['fees', 'optional'] })
  const add = useMutation({
    mutationFn: (studentId: string) => addOptionalTakers(head.id, [studentId]),
    onSuccess: () => {
      setSearch('')
      refresh()
    },
    onError: (err) => toast.error(err instanceof ApiError ? err.message : 'Could not add the student.'),
  })
  const remove = useMutation({
    mutationFn: (studentId: string) => removeOptionalTaker(head.id, studentId),
    onSuccess: refresh,
    onError: (err) => toast.error(err instanceof ApiError ? err.message : 'Could not take the student off.'),
  })

  const list = takers.data?.takers ?? []
  const taking = new Set(list.map((t) => t.studentId))

  return (
    <Modal open onClose={onClose} size="md" title={`Who takes ${head.name}`}
      description="Only these students are billed it, at the amount on their class fees. Bills already made stay as they are.">
      <div className="space-y-4">
        {takers.data && takers.data.onClassFeeLists === 0 && (
          <Alert tone="warning">
            {head.name} is on no class fee list yet, so nobody is billed for it. Add it under Class fees with an amount.
          </Alert>
        )}
        {canManage && (
          <div className="relative">
            <Input label="Add a student" placeholder="Name or admission number" value={search} autoComplete="off"
              onChange={(e) => setSearch(e.target.value)} />
            <Search className="pointer-events-none absolute right-3 top-9 size-4 text-ink-400" aria-hidden="true" />
            {found.data && debounced.length >= 2 && (
              <ul className="mt-2 divide-y divide-ink-100 rounded-lg border border-ink-200" aria-label="Matching students">
                {found.data.content.length === 0 && <li className="px-4 py-3 text-sm text-ink-500">No student matches.</li>}
                {found.data.content.map((s) => (
                  <li key={s.id}>
                    <button type="button" disabled={taking.has(s.id) || add.isPending} onClick={() => add.mutate(s.id)}
                      className="w-full px-4 py-2.5 text-left text-sm hover:bg-ink-50 disabled:text-ink-400">
                      <span className="font-medium">{s.fullName}</span>
                      <span className="ml-2 text-ink-500">{s.admissionNumber}</span>
                      {taking.has(s.id) && <span className="ml-2 text-xs">already takes it</span>}
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </div>
        )}
        <div>
          <h3 className="mb-2 text-sm font-semibold text-ink-900">Taking it this year ({list.length})</h3>
          {list.length === 0 ? (
            <p className="text-sm text-ink-500">Nobody yet.</p>
          ) : (
            <ul className="divide-y divide-ink-100 rounded-lg border border-ink-200">
              {list.map((t) => (
                <li key={t.studentId} className="flex items-center gap-3 px-4 py-2 text-sm">
                  <span className="min-w-0 flex-1">
                    <span className="font-medium text-ink-900">{t.name}</span>
                    <span className="ml-2 text-ink-500">{t.admissionNumber}</span>
                  </span>
                  {canManage && (
                    <Button size="sm" variant="ghost" aria-label={`Take ${t.name} off ${head.name}`}
                      onClick={() => remove.mutate(t.studentId)} leftIcon={<X className="size-4" aria-hidden="true" />}>
                      Take off
                    </Button>
                  )}
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>
    </Modal>
  )
}

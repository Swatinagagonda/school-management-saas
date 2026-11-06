import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { DocumentsProofButton } from './DocumentsProofButton'
import { FileCheck2 } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import {
  fetchStaffDocuments,
  fetchStudentDocuments,
  receiveDocument,
  receiveStaffDocument,
  returnDocument,
  returnStaffDocument,
} from '@/api/endpoints/documents'
import type { StudentDocument } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { localToday, showDate } from '@/lib/dates'
import { originalsToReturn } from './documents'

function line(document: StudentDocument): string {
  if (document.status === 'NOT_RECEIVED') return 'Not received yet'
  const kept = `${document.original ? 'Original' : 'Copy'} · received ${showDate(document.receivedOn)} by ${document.receivedBy}`
  return document.status === 'RETURNED' ? `${kept} · returned ${showDate(document.returnedOn)} by ${document.returnedBy}` : kept
}

/**
 * A student's documents (owner, 2026-11-06): each document on the school's list, received or not yet, with
 * the day, who received it and original or copy. A document brought later is received here. When the
 * student has left, the originals still with the school come first, each with Returned. Only the record:
 * no numbers and no scans.
 */
export function StudentDocumentsCard({ studentId, hasLeft, studentName, kind = 'student' }: {
  /** The student's id, or the staff member's when {@code kind} is "staff" (owner, 2026-11-07). */
  studentId: string
  hasLeft: boolean
  studentName?: string
  kind?: 'student' | 'staff'
}) {
  const { can } = useAuth()
  const staff = kind === 'staff'
  // Staff documents: the admin and principal only, who both see and change them.
  const canRecord = staff ? can('staff_document:manage') : can('student:update')
  const queryClient = useQueryClient()
  const key = [staff ? 'staff' : 'students', studentId, 'documents']
  const query = useQuery({ queryKey: key, queryFn: () => (staff ? fetchStaffDocuments(studentId) : fetchStudentDocuments(studentId)) })
  const [receiving, setReceiving] = useState<string | null>(null)
  const [receivedOn, setReceivedOn] = useState(localToday())
  const [original, setOriginal] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const done = (rows: StudentDocument[]) => {
    queryClient.setQueryData(key, rows)
    setReceiving(null)
    setError(null)
  }
  const receive = useMutation({
    mutationFn: (typeId: string) =>
      staff ? receiveStaffDocument(studentId, typeId, { receivedOn, original }) : receiveDocument(studentId, typeId, { receivedOn, original }),
    onSuccess: done,
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not save this.'),
  })
  const giveBack = useMutation({
    mutationFn: (typeId: string) => (staff ? returnStaffDocument(studentId, typeId) : returnDocument(studentId, typeId)),
    onSuccess: done,
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not save this.'),
  })

  const rows = query.data ?? []
  const toReturn = hasLeft ? originalsToReturn(rows) : []

  function open(document: StudentDocument) {
    setReceiving(document.documentTypeId)
    setReceivedOn(document.receivedOn ?? localToday())
    setOriginal(document.original ?? true)
  }

  return (
    <Card>
      <CardHeader
        title="Documents"
        icon={<FileCheck2 className="size-[18px]" aria-hidden="true" />}
        description={rows.length ? `${rows.filter((r) => r.status !== 'NOT_RECEIVED').length} of ${rows.filter((r) => !r.archived).length} received` : undefined}
        action={studentName ? <DocumentsProofButton studentId={studentId} name={studentName} size="sm" kind={kind} /> : undefined}
      />
      <CardBody className="p-0">
        {error && <div className="px-5 pt-4"><Alert tone="danger">{error}</Alert></div>}

        {toReturn.length > 0 && (
          <div className="border-b border-ink-200 bg-warning-50/60 px-5 py-3" data-testid="originals-to-return">
            <p className="text-sm font-medium text-warning-800">Originals to return</p>
            <ul className="mt-2 space-y-2">
              {toReturn.map((document) => (
                <li key={document.documentTypeId} className="flex flex-wrap items-center gap-2 text-sm">
                  <span className="flex-1 text-ink-800">{document.name}</span>
                  {canRecord && (
                    <Button size="sm" variant="secondary" isLoading={giveBack.isPending && giveBack.variables === document.documentTypeId}
                      onClick={() => giveBack.mutate(document.documentTypeId)}>
                      Returned
                    </Button>
                  )}
                </li>
              ))}
            </ul>
          </div>
        )}

        {query.data && rows.length === 0 && (
          <p className="px-5 py-4 text-sm text-ink-500">The school's document list is empty. Add documents in Settings › Documents.</p>
        )}

        <ul className="divide-y divide-ink-200">
          {rows.map((document) => (
            <li key={document.documentTypeId} className="px-5 py-3">
              <div className="flex flex-wrap items-center gap-2">
                <div className="min-w-0 flex-1">
                  <p className="text-sm font-medium text-ink-900">
                    {document.name}
                    {document.archived && <span className="ml-2 text-xs font-normal text-ink-500">(no longer on the list)</span>}
                  </p>
                  <p className="text-xs text-ink-500">{line(document)}</p>
                </div>
                {document.status === 'RECEIVED' && <Badge tone="success">Received</Badge>}
                {document.status === 'RETURNED' && <Badge tone="neutral">Returned</Badge>}
                {canRecord && receiving !== document.documentTypeId && (
                  <Button size="sm" variant={document.status === 'NOT_RECEIVED' ? 'secondary' : 'ghost'} onClick={() => open(document)}>
                    {document.status === 'NOT_RECEIVED' ? 'Receive' : 'Change'}
                  </Button>
                )}
              </div>
              {receiving === document.documentTypeId && (
                <div className="mt-3 flex flex-wrap items-end gap-3 rounded-lg bg-ink-50 p-3">
                  <div className="space-y-1">
                    <label htmlFor={`received-on-${document.documentTypeId}`} className="block text-xs font-medium text-ink-700">Received on</label>
                    <input id={`received-on-${document.documentTypeId}`} type="date" className={`${fieldStyles} w-40`} value={receivedOn}
                      max={localToday()} onChange={(e) => setReceivedOn(e.target.value)} />
                  </div>
                  <fieldset className="flex items-center gap-4 pb-2 text-sm text-ink-800">
                    <legend className="sr-only">Original or copy</legend>
                    <label className="flex items-center gap-1.5">
                      <input type="radio" name={`kind-${document.documentTypeId}`} checked={original} onChange={() => setOriginal(true)} /> Original
                    </label>
                    <label className="flex items-center gap-1.5">
                      <input type="radio" name={`kind-${document.documentTypeId}`} checked={!original} onChange={() => setOriginal(false)} /> Copy
                    </label>
                  </fieldset>
                  <div className="ml-auto flex gap-2">
                    <Button size="sm" variant="ghost" onClick={() => setReceiving(null)}>Cancel</Button>
                    <Button size="sm" isLoading={receive.isPending} onClick={() => receive.mutate(document.documentTypeId)}>Save</Button>
                  </div>
                </div>
              )}
            </li>
          ))}
        </ul>
      </CardBody>
    </Card>
  )
}

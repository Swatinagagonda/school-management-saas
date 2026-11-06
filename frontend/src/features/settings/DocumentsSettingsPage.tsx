import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowDown, ArrowUp, FileCheck2, Plus } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import {
  addDocumentType,
  fetchDocumentTypes,
  removeDocumentType,
  renameDocumentType,
  reorderDocumentTypes,
} from '@/api/endpoints/documents'
import type { DocumentType } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'

/**
 * The documents this school collects from families (owner, 2026-11-06): its own list, which the admission
 * form and each student's Documents card follow. Only names: the school records that a document was
 * received, never its number or a scan. A document a student's record already has is kept on that record
 * when it is taken off the list.
 */
export function DocumentsSettingsPage() {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const [newName, setNewName] = useState('')
  const [editing, setEditing] = useState<{ id: string; name: string } | null>(null)
  const [error, setError] = useState<string | null>(null)
  // Two lists side by side (owner, 2026-11-07): what families hand in, and what staff hand in.
  const [audience, setAudience] = useState<'STUDENT' | 'STAFF'>('STUDENT')

  const query = useQuery({ queryKey: ['document-types', audience], queryFn: () => fetchDocumentTypes(audience) })
  const list = query.data ?? []
  const refresh = () => {
    setError(null)
    void queryClient.invalidateQueries({ queryKey: ['document-types'] })
    void queryClient.invalidateQueries({ queryKey: ['students'] })
    void queryClient.invalidateQueries({ queryKey: ['staff'] })
  }
  const failed = (err: unknown) => setError(err instanceof ApiError ? err.message : 'Could not save this.')

  const add = useMutation({ mutationFn: (name: string) => addDocumentType(name, audience), onSuccess: () => { setNewName(''); refresh() }, onError: failed })
  const rename = useMutation({
    mutationFn: ({ id, name }: { id: string; name: string }) => renameDocumentType(id, name),
    onSuccess: () => { setEditing(null); refresh() },
    onError: failed,
  })
  const remove = useMutation({ mutationFn: removeDocumentType, onSuccess: refresh, onError: failed })
  const reorder = useMutation({ mutationFn: (ids: string[]) => reorderDocumentTypes(ids, audience), onSuccess: refresh, onError: failed })

  function move(index: number, by: -1 | 1) {
    const ids = list.map((type) => type.id)
    const [moved] = ids.splice(index, 1)
    ids.splice(index + by, 0, moved!)
    reorder.mutate(ids)
  }

  async function onRemove(type: DocumentType) {
    const confirmed = await confirm({
      title: `Take "${type.name}" off the list?`,
      description: audience === 'STAFF'
        ? 'New staff will not be asked for it. Staff who already handed it in keep it on their record.'
        : 'New students will not be asked for it. Students who already handed it in keep it on their record.',
      confirmLabel: 'Take off the list',
      tone: 'danger',
    })
    if (confirmed) remove.mutate(type.id)
  }

  return (
    <PageContainer>
      <PageHeader
        title="Documents"
        description="What your school collects from families and from staff when they join. Only that each was handed in is kept: no numbers, no scans."
      />
      {error && <div className="mb-4"><Alert tone="danger">{error}</Alert></div>}

      <div role="group" aria-label="Whose documents" className="mb-4 inline-flex rounded-lg bg-ink-100 p-1 text-sm">
        {(['STUDENT', 'STAFF'] as const).map((a) => (
          <button
            key={a}
            type="button"
            aria-pressed={audience === a}
            onClick={() => { setAudience(a); setEditing(null); setError(null) }}
            className={`min-h-9 rounded-md px-4 font-medium ${audience === a ? 'bg-white text-ink-900 shadow-xs' : 'text-ink-600'}`}
          >
            {a === 'STUDENT' ? 'Students' : 'Staff'}
          </button>
        ))}
      </div>

      <Card>
        <CardHeader
          title="Your document list"
          icon={<FileCheck2 className="size-[18px]" aria-hidden="true" />}
          description={audience === 'STAFF'
            ? "Shown when a staff member joins and on each staff member's page, for the admin and principal only. Never a number: no Aadhaar numbers, no scans."
            : "Shown on the admission form and on each student's page. Only whether a document was received is recorded: no numbers and no scans."}
        />
        <CardBody className="p-0">
          {query.isPending && <TableSkeleton rows={5} columns={2} />}
          {query.isError && <ErrorState message="The document list could not be loaded." onRetry={() => void query.refetch()} />}
          {query.data && list.length === 0 && <p className="px-5 py-4 text-sm text-ink-500">No documents yet. Add the first one below.</p>}
          <ul className="divide-y divide-ink-200">
            {list.map((type, index) => (
              <li key={type.id} className="flex flex-wrap items-center gap-2 px-5 py-2.5">
                {editing?.id === type.id ? (
                  <form
                    className="flex flex-1 flex-wrap items-center gap-2"
                    onSubmit={(e) => {
                      e.preventDefault()
                      rename.mutate(editing)
                    }}
                  >
                    <input
                      aria-label={`New name for ${type.name}`}
                      className={`${fieldStyles} min-w-48 flex-1`}
                      maxLength={100}
                      value={editing.name}
                      onChange={(e) => setEditing({ id: type.id, name: e.target.value })}
                    />
                    <Button size="sm" type="submit" isLoading={rename.isPending} disabled={!editing.name.trim()}>Save</Button>
                    <Button size="sm" variant="ghost" onClick={() => setEditing(null)}>Cancel</Button>
                  </form>
                ) : (
                  <>
                    <span className="flex-1 text-sm text-ink-900">{type.name}</span>
                    <Button size="sm" variant="ghost" aria-label={`Move ${type.name} up`} disabled={index === 0 || reorder.isPending} onClick={() => move(index, -1)}>
                      <ArrowUp className="size-4" aria-hidden="true" />
                    </Button>
                    <Button size="sm" variant="ghost" aria-label={`Move ${type.name} down`} disabled={index === list.length - 1 || reorder.isPending} onClick={() => move(index, 1)}>
                      <ArrowDown className="size-4" aria-hidden="true" />
                    </Button>
                    <Button size="sm" variant="ghost" onClick={() => setEditing({ id: type.id, name: type.name })}>Rename</Button>
                    <Button size="sm" variant="dangerGhost" onClick={() => void onRemove(type)}>Remove</Button>
                  </>
                )}
              </li>
            ))}
          </ul>
          <form
            className="flex flex-wrap items-center gap-2 border-t border-ink-200 px-5 py-3"
            onSubmit={(e) => {
              e.preventDefault()
              if (newName.trim()) add.mutate(newName.trim())
            }}
          >
            <input
              aria-label="New document"
              placeholder="e.g. Transfer certificate (original)"
              className={`${fieldStyles} min-w-48 flex-1`}
              maxLength={100}
              value={newName}
              onChange={(e) => setNewName(e.target.value)}
            />
            <Button type="submit" size="sm" isLoading={add.isPending} disabled={!newName.trim()} leftIcon={<Plus className="size-4" aria-hidden="true" />}>
              Add document
            </Button>
          </form>
        </CardBody>
      </Card>
    </PageContainer>
  )
}

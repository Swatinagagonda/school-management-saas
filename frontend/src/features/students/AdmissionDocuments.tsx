import { useQuery } from '@tanstack/react-query'
import { FileCheck2 } from 'lucide-react'
import { fetchDocumentTypes } from '@/api/endpoints/documents'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'

/** What was handed in at admission: document id to "original" or "copy"; absent means not received yet. */
export type AdmissionDocumentChoices = Record<string, 'original' | 'copy'>

/**
 * The admission form's "Documents received" (owner, 2026-11-06): the school's own list, each ticked when the
 * family hands it in, as an original or a copy. Optional: anything not ticked stays "Not received yet" and
 * can be received later on the student's page. Only the record, no numbers and no scans.
 */
export function AdmissionDocuments({ value, onChange, audience = 'STUDENT' }: {
  /** Whose list (owner, 2026-11-07): the students' or the staff's. */
  audience?: 'STUDENT' | 'STAFF'
  value: AdmissionDocumentChoices
  onChange: (next: AdmissionDocumentChoices) => void
}) {
  const types = useQuery({ queryKey: ['document-types', audience], queryFn: () => fetchDocumentTypes(audience) })
  if (!types.data || types.data.length === 0) return null

  function set(id: string, choice: 'original' | 'copy' | null) {
    const next = { ...value }
    if (choice) next[id] = choice
    else delete next[id]
    onChange(next)
  }

  return (
    <Card>
      <CardHeader
        title="Documents received"
        icon={<FileCheck2 className="size-[18px]" aria-hidden="true" />}
        description={audience === 'STAFF'
          ? 'Tick what the staff member handed in today. Anything else can be received later on the staff page.'
          : "Tick what the family handed in today. Anything else can be received later on the student's page."}
      />
      <CardBody>
        <ul className="divide-y divide-ink-100">
          {types.data.map((type) => {
            const choice = value[type.id]
            return (
              <li key={type.id} className="flex flex-wrap items-center gap-x-5 gap-y-2 py-2.5">
                <label className="flex min-w-48 flex-1 items-center gap-2.5 text-sm text-ink-800">
                  <input
                    type="checkbox"
                    className="size-4 rounded border-ink-300 text-brand-600"
                    checked={Boolean(choice)}
                    onChange={(e) => set(type.id, e.target.checked ? 'original' : null)}
                  />
                  {type.name}
                </label>
                {choice && (
                  <span className="flex items-center gap-4 text-sm text-ink-700" role="radiogroup" aria-label={`${type.name}: original or copy`}>
                    <label className="flex items-center gap-1.5">
                      <input type="radio" name={`admission-doc-${type.id}`} checked={choice === 'original'} onChange={() => set(type.id, 'original')} />
                      Original
                    </label>
                    <label className="flex items-center gap-1.5">
                      <input type="radio" name={`admission-doc-${type.id}`} checked={choice === 'copy'} onChange={() => set(type.id, 'copy')} />
                      Copy
                    </label>
                  </span>
                )}
              </li>
            )
          })}
        </ul>
      </CardBody>
    </Card>
  )
}

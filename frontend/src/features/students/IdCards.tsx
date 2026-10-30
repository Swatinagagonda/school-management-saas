import { useMutation, useQuery } from '@tanstack/react-query'
import { IdCard } from 'lucide-react'
import { useState } from 'react'
import { fetchClasses } from '@/api/endpoints/academics'
import { downloadSectionIdCards } from '@/api/endpoints/studentPdfs'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useToast } from '@/components/ui/ToastProvider'
import { errorText, useStudentIdCard } from './useStudentPdfs'

/** "ID card (PDF)" on a student's page. */
export function StudentIdCardButton({ studentId, name }: { studentId: string; name: string }) {
  const idCard = useStudentIdCard()
  return (
    <Button
      variant="secondary"
      onClick={() => idCard.mutate({ id: studentId, name })}
      isLoading={idCard.isPending}
      leftIcon={<IdCard className="size-4" aria-hidden="true" />}
    >
      ID card (PDF)
    </Button>
  )
}

/**
 * A whole section's ID cards: choose the class and section (the list's
 * filter, if one is set) and save one PDF, ten cards to an A4 page.
 */
export function SectionIdCardsDialog({ initial, onClose }: {
  initial: { classId: string; sectionId: string }
  onClose: () => void
}) {
  const toast = useToast()
  const classes = useQuery({ queryKey: ['academics', 'classes'], queryFn: fetchClasses, staleTime: 5 * 60_000 })
  const [classId, setClassId] = useState(initial.classId)
  const [sectionId, setSectionId] = useState(initial.sectionId)
  const chosenClass = classes.data?.find((c) => c.id === classId)
  const section = chosenClass?.sections.find((s) => s.id === sectionId)

  const download = useMutation({
    mutationFn: (id: string) => downloadSectionIdCards(id),
    onSuccess: () => {
      toast.success(`ID cards for ${chosenClass?.name ?? ''} ${section?.name ?? ''} are in your downloads.`.replace(/\s+/g, ' '))
      onClose()
    },
  })

  return (
    <Modal
      open
      onClose={onClose}
      size="sm"
      title="ID cards for a section"
      description="Every student studying in the section, ten cards to an A4 page. Cut along the thin lines."
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button
            onClick={() => download.mutate(sectionId)}
            disabled={!sectionId}
            isLoading={download.isPending}
            leftIcon={<IdCard className="size-4" aria-hidden="true" />}
          >
            Download PDF
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        {download.isError && <Alert tone="danger">{errorText(download.error, 'Could not make the ID cards.')}</Alert>}
        <div>
          <label htmlFor="id-cards-class" className="mb-1 block text-sm font-medium text-ink-700">Class</label>
          <select
            id="id-cards-class"
            className={fieldStyles}
            value={classId}
            onChange={(e) => {
              setClassId(e.target.value)
              setSectionId('')
              download.reset()
            }}
          >
            <option value="">Choose a class</option>
            {(classes.data ?? []).map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
          </select>
        </div>
        <div>
          <label htmlFor="id-cards-section" className="mb-1 block text-sm font-medium text-ink-700">Section</label>
          <select
            id="id-cards-section"
            className={fieldStyles}
            value={sectionId}
            disabled={!chosenClass}
            onChange={(e) => {
              setSectionId(e.target.value)
              download.reset()
            }}
          >
            <option value="">{chosenClass ? 'Choose a section' : 'Choose a class first'}</option>
            {(chosenClass?.sections ?? []).map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
          </select>
        </div>
      </div>
    </Modal>
  )
}

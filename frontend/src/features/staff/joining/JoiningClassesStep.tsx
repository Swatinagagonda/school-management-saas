import { useMutation, useQuery } from '@tanstack/react-query'
import { Plus, X } from 'lucide-react'
import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { assignTeacher, fetchCurriculum, fetchSections, unassignTeacher } from '@/api/endpoints/academics'
import { fetchStaffMember } from '@/api/endpoints/staff'
import type { TeacherAssignmentResponse } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { JoiningSteps } from './JoiningSteps'

/**
 * Adding a staff member, step 3: Classes and subjects (owner, 2026-11-07), for teaching staff. Each pair
 * (section, subject) is the same assignment as on Classes & subjects, so the teacher can take attendance,
 * enter marks and post homework from day one. "Skip for now" goes on; it can be done later.
 */
export function JoiningClassesStep() {
  const { id = '' } = useParams()
  const navigate = useNavigate()
  const member = useQuery({ queryKey: ['staff', id], queryFn: () => fetchStaffMember(id), enabled: Boolean(id) })
  const sections = useQuery({ queryKey: ['academics', 'sections'], queryFn: fetchSections })
  const [sectionId, setSectionId] = useState('')
  const [subjectId, setSubjectId] = useState('')
  const [added, setAdded] = useState<TeacherAssignmentResponse[]>([])
  const [error, setError] = useState<string | null>(null)
  const section = sections.data?.find((s) => s.id === sectionId)
  const subjects = useQuery({
    queryKey: ['academics', 'curriculum', section?.classId],
    queryFn: () => fetchCurriculum(section!.classId),
    enabled: Boolean(section),
  })
  const done = `/staff/join/${id}/done`

  const add = useMutation({
    mutationFn: () => assignTeacher({ staffId: id, sectionId, subjectId }),
    onSuccess: (a) => {
      setAdded((list) => [...list, a])
      setSubjectId('')
      setError(null)
    },
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not add this.'),
  })
  const remove = useMutation({
    mutationFn: (a: TeacherAssignmentResponse) => unassignTeacher(a.id),
    onSuccess: (_d, a) => setAdded((list) => list.filter((x) => x.id !== a.id)),
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not remove this.'),
  })

  return (
    <PageContainer width="narrow">
      <JoiningSteps current={3} staffId={id} teaching />
      <PageHeader
        title="Classes and subjects"
        description={member.data ? `What ${member.data.firstName} teaches this year.` : 'What this teacher teaches this year.'}
      />
      <div className="space-y-6">
        {error && <Alert tone="danger">{error}</Alert>}
        <Card>
          <CardHeader title="Add a class and subject" />
          <CardBody className="space-y-4">
            <div className="grid gap-4 sm:grid-cols-2">
              <label className="block text-sm">
                <span className="mb-1 block font-medium text-ink-800">Class and section</span>
                <select className={fieldStyles} value={sectionId} onChange={(e) => { setSectionId(e.target.value); setSubjectId('') }}>
                  <option value="">Choose</option>
                  {sections.data?.map((s) => (
                    <option key={s.id} value={s.id}>{s.displayName}</option>
                  ))}
                </select>
              </label>
              <label className="block text-sm">
                <span className="mb-1 block font-medium text-ink-800">Subject</span>
                <select className={fieldStyles} value={subjectId} disabled={!section} onChange={(e) => setSubjectId(e.target.value)}>
                  <option value="">Choose</option>
                  {subjects.data?.map((s) => (
                    <option key={s.subjectId} value={s.subjectId}>{s.subjectName}</option>
                  ))}
                </select>
              </label>
            </div>
            <Button size="lg" variant="secondary" className="w-full sm:w-auto" onClick={() => add.mutate()} isLoading={add.isPending}
              disabled={!sectionId || !subjectId} leftIcon={<Plus className="size-4" aria-hidden="true" />}>
              Add
            </Button>
            {added.length > 0 && (
              <ul className="divide-y divide-ink-100 rounded-lg border border-ink-200" aria-label="Added">
                {added.map((a) => (
                  <li key={a.id} className="flex items-center gap-2 px-3 py-2 text-sm">
                    <span className="min-w-0 flex-1 truncate">{a.sectionName} · {a.subjectName}</span>
                    <button type="button" className="rounded p-1.5 text-ink-500 hover:text-danger-600" aria-label={`Remove ${a.sectionName} ${a.subjectName}`}
                      onClick={() => remove.mutate(a)}>
                      <X className="size-4" aria-hidden="true" />
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </CardBody>
        </Card>
        <div className="sticky bottom-[calc(4.5rem+env(safe-area-inset-bottom))] z-10 -mx-4 flex justify-end gap-3 border-t border-ink-200 bg-canvas/95 px-4 py-3 backdrop-blur sm:static sm:mx-0 sm:border-0 sm:bg-transparent sm:p-0">
          {added.length === 0 ? (
            <Button type="button" variant="secondary" onClick={() => navigate(done)}>Skip for now</Button>
          ) : (
            <Button type="button" onClick={() => navigate(done)}>Continue</Button>
          )}
        </div>
      </div>
    </PageContainer>
  )
}

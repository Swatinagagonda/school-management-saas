import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, ArrowLeft, BookOpen, UserCheck } from 'lucide-react'
import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import {
  addSubjectToClass,
  assignTeacher,
  fetchClasses,
  fetchCurriculum,
  fetchSectionAssignments,
  fetchSubjects,
  removeSubjectFromClass,
  unassignTeacher,
} from '@/api/endpoints/academics'
import { fetchTeachers } from '@/api/endpoints/staff'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'

/**
 * What one class studies, and who teaches it.
 *
 * Both halves live on one screen because they are one decision in practice:
 * an administrator adds Mathematics to Grade 5 and immediately wants to say
 * who takes it. The server enforces the dependency between them -- a teacher
 * cannot be assigned a subject the class does not study.
 */
export function CurriculumPage() {
  const { id: classId = '' } = useParams()
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const canManage = can('academics:manage')

  const [error, setError] = useState<string | null>(null)
  const [subjectToAdd, setSubjectToAdd] = useState('')
  const [maxMarks, setMaxMarks] = useState('100')
  const [passingMarks, setPassingMarks] = useState('40')
  const [elective, setElective] = useState(false)

  const [assignSectionId, setAssignSectionId] = useState('')
  const [assignSubjectId, setAssignSubjectId] = useState('')
  const [assignStaffId, setAssignStaffId] = useState('')

  const classesQuery = useQuery({ queryKey: ['academics', 'classes'], queryFn: fetchClasses })
  const schoolClass = classesQuery.data?.find((entry) => entry.id === classId)

  const curriculumQuery = useQuery({
    queryKey: ['academics', 'curriculum', classId],
    queryFn: () => fetchCurriculum(classId),
    enabled: Boolean(classId),
  })

  const subjectsQuery = useQuery({
    queryKey: ['academics', 'subjects'],
    queryFn: fetchSubjects,
    enabled: canManage,
  })

  const teachersQuery = useQuery({
    queryKey: ['staff', 'teachers'],
    queryFn: fetchTeachers,
    enabled: canManage,
  })

  // Assignments are per section, so the picker needs whichever section is
  // selected rather than the whole class at once.
  const assignmentsQuery = useQuery({
    queryKey: ['academics', 'assignments', assignSectionId],
    queryFn: () => fetchSectionAssignments(assignSectionId),
    enabled: Boolean(assignSectionId),
  })

  const invalidate = () => {
    void queryClient.invalidateQueries({ queryKey: ['academics'] })
  }

  const addSubject = useMutation({
    mutationFn: () =>
      addSubjectToClass(classId, {
        subjectId: subjectToAdd,
        maxMarks: Number(maxMarks),
        passingMarks: Number(passingMarks),
        elective,
      }),
    onSuccess: () => {
      invalidate()
      setSubjectToAdd('')
      setElective(false)
    },
  })

  const removeSubject = useMutation({
    mutationFn: (subjectId: string) => removeSubjectFromClass(classId, subjectId),
    onSuccess: invalidate,
  })

  const assign = useMutation({
    mutationFn: () =>
      assignTeacher({
        staffId: assignStaffId,
        sectionId: assignSectionId,
        subjectId: assignSubjectId,
      }),
    onSuccess: () => {
      invalidate()
      setAssignStaffId('')
      setAssignSubjectId('')
    },
  })

  const unassign = useMutation({ mutationFn: unassignTeacher, onSuccess: invalidate })

  async function run(action: () => Promise<unknown>, fallback: string) {
    setError(null)
    try {
      await action()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : fallback)
    }
  }

  const selectStyles =
    'w-full rounded-md border border-ink-300 bg-white px-3 py-2 text-sm text-ink-900'
  const inputStyles = selectStyles

  return (
    <PageContainer>
      <Link
        to="/academics/classes"
        className="mb-3 inline-flex items-center gap-1.5 text-sm text-ink-500 hover:text-ink-900"
      >
        <ArrowLeft className="size-4" aria-hidden="true" />
        Classes
      </Link>

      <PageHeader
        title={schoolClass ? `${schoolClass.name} curriculum` : 'Curriculum'}
        description="Subjects studied this session, their mark schemes and who teaches them."
      />

      {error && (
        <div
          role="alert"
          className="mb-4 flex items-start gap-2 rounded-md border border-danger-100 bg-danger-50 px-3 py-2.5 text-sm text-danger-700"
        >
          <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <span>{error}</span>
        </div>
      )}

      {canManage && (
        <Card className="mb-6">
          <CardHeader title="Add a subject" />
          <CardBody>
            <div className="grid gap-4 sm:grid-cols-4">
              <div className="space-y-1.5 sm:col-span-2">
                <label htmlFor="subject" className="block text-sm font-medium text-ink-700">
                  Subject
                </label>
                <select
                  id="subject"
                  className={selectStyles}
                  value={subjectToAdd}
                  onChange={(e) => setSubjectToAdd(e.target.value)}
                >
                  <option value="">Choose a subject</option>
                  {subjectsQuery.data?.map((subject) => (
                    <option key={subject.id} value={subject.id}>
                      {subject.name} ({subject.code})
                    </option>
                  ))}
                </select>
              </div>

              <div className="space-y-1.5">
                <label htmlFor="maxMarks" className="block text-sm font-medium text-ink-700">
                  Maximum marks
                </label>
                <input
                  id="maxMarks"
                  type="number"
                  className={inputStyles}
                  value={maxMarks}
                  onChange={(e) => setMaxMarks(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <label htmlFor="passingMarks" className="block text-sm font-medium text-ink-700">
                  Passing marks
                </label>
                <input
                  id="passingMarks"
                  type="number"
                  className={inputStyles}
                  value={passingMarks}
                  onChange={(e) => setPassingMarks(e.target.value)}
                />
              </div>
            </div>

            <div className="mt-4 flex flex-wrap items-center justify-between gap-3">
              <label className="flex items-center gap-2.5 text-sm text-ink-700">
                <input
                  type="checkbox"
                  className="size-4 rounded border-ink-300 text-brand-600"
                  checked={elective}
                  onChange={(e) => setElective(e.target.checked)}
                />
                Optional for this class
              </label>
              <Button
                disabled={!subjectToAdd}
                isLoading={addSubject.isPending}
                onClick={() =>
                  void run(() => addSubject.mutateAsync(), 'Could not add this subject.')
                }
              >
                Add to curriculum
              </Button>
            </div>
          </CardBody>
        </Card>
      )}

      <Card className="mb-6">
        <CardHeader title="Subjects this session" />
        <CardBody className="p-0">
          {curriculumQuery.isPending && <TableSkeleton rows={3} columns={3} />}

          {curriculumQuery.isError && (
            <ErrorState
              message={
                curriculumQuery.error instanceof ApiError
                  ? curriculumQuery.error.message
                  : 'An unexpected error occurred.'
              }
              onRetry={() => void curriculumQuery.refetch()}
            />
          )}

          {curriculumQuery.data && curriculumQuery.data.length === 0 && (
            <EmptyState
              icon={<BookOpen className="size-6" aria-hidden="true" />}
              title="No subjects yet"
              description="Add the subjects this class studies so results can be recorded against them."
            />
          )}

          {curriculumQuery.data && curriculumQuery.data.length > 0 && (
            <ul className="divide-y divide-ink-200">
              {curriculumQuery.data.map((entry) => (
                <li key={entry.subjectId} className="flex flex-wrap items-center gap-3 px-5 py-4">
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-2">
                      <p className="truncate text-sm font-medium text-ink-900">
                        {entry.subjectName}
                      </p>
                      {entry.elective && <Badge tone="neutral">Elective</Badge>}
                    </div>
                    <p className="mt-0.5 text-xs text-ink-500">
                      {entry.subjectCode} · pass {entry.passingMarks} of {entry.maxMarks} ·{' '}
                      {entry.teacherName ?? 'no teacher assigned'}
                    </p>
                  </div>

                  {canManage && (
                    <Button
                      variant="ghost"
                      size="sm"
                      onClick={() =>
                        void run(
                          () => removeSubject.mutateAsync(entry.subjectId),
                          'Could not remove this subject.',
                        )
                      }
                    >
                      Remove
                    </Button>
                  )}
                </li>
              ))}
            </ul>
          )}
        </CardBody>
      </Card>

      {canManage && (
        <Card>
          <CardHeader
            title="Teachers"
            description="An assignment decides whose register and marks this teacher may touch."
          />
          <CardBody>
            <div className="grid gap-4 sm:grid-cols-3">
              <div className="space-y-1.5">
                <label htmlFor="section" className="block text-sm font-medium text-ink-700">
                  Section
                </label>
                <select
                  id="section"
                  className={selectStyles}
                  value={assignSectionId}
                  onChange={(e) => setAssignSectionId(e.target.value)}
                >
                  <option value="">Choose a section</option>
                  {schoolClass?.sections.map((section) => (
                    <option key={section.id} value={section.id}>
                      {section.displayName}
                    </option>
                  ))}
                </select>
              </div>

              <div className="space-y-1.5">
                <label htmlFor="assignSubject" className="block text-sm font-medium text-ink-700">
                  Subject
                </label>
                <select
                  id="assignSubject"
                  className={selectStyles}
                  value={assignSubjectId}
                  onChange={(e) => setAssignSubjectId(e.target.value)}
                >
                  <option value="">Choose a subject</option>
                  {/* Only subjects already in the curriculum: the server
                      rejects anything else, so offering more would be a trap. */}
                  {curriculumQuery.data?.map((entry) => (
                    <option key={entry.subjectId} value={entry.subjectId}>
                      {entry.subjectName}
                    </option>
                  ))}
                </select>
              </div>

              <div className="space-y-1.5">
                <label htmlFor="teacher" className="block text-sm font-medium text-ink-700">
                  Teacher
                </label>
                <select
                  id="teacher"
                  className={selectStyles}
                  value={assignStaffId}
                  onChange={(e) => setAssignStaffId(e.target.value)}
                >
                  <option value="">Choose a teacher</option>
                  {teachersQuery.data?.map((teacher) => (
                    <option key={teacher.id} value={teacher.id}>
                      {teacher.fullName}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            <div className="mt-4 flex justify-end">
              <Button
                disabled={!assignSectionId || !assignSubjectId || !assignStaffId}
                isLoading={assign.isPending}
                leftIcon={<UserCheck className="size-4" aria-hidden="true" />}
                onClick={() => void run(() => assign.mutateAsync(), 'Could not assign this teacher.')}
              >
                Assign
              </Button>
            </div>

            {assignSectionId && (
              <div className="mt-5 border-t border-ink-200 pt-4">
                <p className="mb-2 text-sm font-medium text-ink-900">Current assignments</p>

                {assignmentsQuery.data && assignmentsQuery.data.length === 0 && (
                  <p className="text-sm text-ink-500">
                    Nobody is assigned to this section yet.
                  </p>
                )}

                <ul className="divide-y divide-ink-200">
                  {assignmentsQuery.data?.map((assignment) => (
                    <li key={assignment.id} className="flex items-center gap-3 py-2.5">
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-sm text-ink-900">
                          {assignment.subjectName} — {assignment.teacherName}
                        </p>
                        <p className="text-xs text-ink-500">{assignment.employeeNumber}</p>
                      </div>
                      <Button
                        variant="ghost"
                        size="sm"
                        onClick={() =>
                          void run(
                            () => unassign.mutateAsync(assignment.id),
                            'Could not remove this assignment.',
                          )
                        }
                      >
                        Remove
                      </Button>
                    </li>
                  ))}
                </ul>
              </div>
            )}
          </CardBody>
        </Card>
      )}
    </PageContainer>
  )
}

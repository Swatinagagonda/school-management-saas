import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, GraduationCap, Layers, MoreHorizontal, Plus, Users } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router-dom'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import {
  createClass,
  createSection,
  deleteClass,
  deleteSection,
  fetchClasses,
  updateClass,
  updateSection,
} from '@/api/endpoints/academics'
import { fetchTeachers } from '@/api/endpoints/staff'
import type { SchoolClassResponse, SectionResponse } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { useToast } from '@/components/ui/ToastProvider'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { Menu } from '@/components/ui/Menu'
import { sectionLabel } from '@/lib/sectionLabel'
import { useSaved } from '@/lib/useSaved'
import { ClassSetupGuide } from './ClassSetupGuide'

// Numeric inputs are kept as strings and converted on submit, as the staff
// and student forms do. Zod's coerce widens the form's INPUT type to unknown,
// which then no longer matches what react-hook-form hands the submit handler.
const classSchema = z.object({
  name: z.string().min(1, 'Class name is required').max(60),
  numericLevel: z
    .string()
    .min(1, 'Level is required')
    .refine((value) => Number.isInteger(Number(value)), 'Level must be a whole number')
    .refine(
      (value) => Number(value) >= -5 && Number(value) <= 20,
      'Level must be between -5 and 20',
    ),
})

const sectionSchema = z.object({
  name: z.string().min(1, 'Section name is required').max(30),
  capacity: z
    .string()
    .refine(
      (value) => value === '' || (Number.isInteger(Number(value)) && Number(value) >= 1),
      'Capacity must be a whole number of at least 1',
    ),
  classTeacherId: z.string(),
})

type ClassValues = z.infer<typeof classSchema>
type SectionValues = z.infer<typeof sectionSchema>

/** The "⋯" button holding a row's Edit and Delete, as on the lists. */
const MORE_TRIGGER =
  'inline-flex size-9 items-center justify-center rounded-lg border border-ink-200 bg-white text-ink-500 shadow-xs ' +
  'transition-colors hover:bg-ink-50 hover:text-ink-900 aria-expanded:bg-ink-50'

/** A link that looks like a small secondary button: one control, one Tab stop (not a button inside a link). */
const LINK_BUTTON =
  'inline-flex min-h-9 items-center justify-center whitespace-nowrap rounded-lg border border-ink-200 bg-white px-3 py-1.5 ' +
  'text-sm font-medium text-ink-800 shadow-xs transition-colors hover:border-ink-300 hover:bg-ink-50 active:bg-ink-100'

/**
 * The academic structure of the school: classes and the sections inside them.
 *
 * Occupancy is shown on every section because it is the number that decides
 * whether the next admission can be placed, and the backend refuses an
 * enrolment into a full section rather than silently overfilling it.
 */
export function ClassesPage() {
  const confirm = useConfirm()
  const classButton = useSaved()
  const sectionButton = useSaved()
  const toast = useToast()
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const canManage = can('academics:manage')

  const [classForm, setClassForm] = useState<{ editing: SchoolClassResponse | null } | null>(null)
  const [sectionForm, setSectionForm] = useState<{
    schoolClass: SchoolClassResponse
    editing: SectionResponse | null
  } | null>(null)
  const [formError, setFormError] = useState<string | null>(null)

  const { data, isPending, isError, error, refetch } = useQuery({
    queryKey: ['academics', 'classes'],
    queryFn: fetchClasses,
  })

  // Only fetched when the section form is open: most visits to this page never
  // need the teacher list.
  const { data: teachers } = useQuery({
    queryKey: ['staff', 'teachers'],
    queryFn: fetchTeachers,
    enabled: sectionForm !== null,
  })

  const invalidate = () => {
    void queryClient.invalidateQueries({ queryKey: ['academics'] })
    void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
  }

  /* ----------------------------------------------------------- class form */

  const classFormMethods = useForm<ClassValues>({ resolver: zodResolver(classSchema) })

  const saveClass = useMutation({
    mutationFn: (values: ClassValues) => {
      const payload = { name: values.name, numericLevel: Number(values.numericLevel) }
      return classForm?.editing
        ? updateClass(classForm.editing.id, payload)
        : createClass(payload)
    },
    onSuccess: () => {
      invalidate()
      classButton.markSavedThen(() => setClassForm(null))
    },
  })

  function openClassForm(editing: SchoolClassResponse | null) {
    classButton.finishNow()
    sectionButton.finishNow()
    setFormError(null)
    classFormMethods.reset(
      editing
        ? { name: editing.name, numericLevel: String(editing.numericLevel) }
        : { name: '', numericLevel: '1' },
    )
    setClassForm({ editing })
  }

  async function submitClass(values: ClassValues) {
    setFormError(null)
    try {
      await saveClass.mutateAsync(values)
    } catch (err) {
      setFormError(err instanceof ApiError ? err.message : 'Could not save this class.')
    }
  }

  /* --------------------------------------------------------- section form */

  const sectionFormMethods = useForm<SectionValues>({ resolver: zodResolver(sectionSchema) })

  const saveSection = useMutation({
    mutationFn: (values: SectionValues) => {
      const payload = {
        name: values.name,
        capacity: values.capacity === '' ? null : Number(values.capacity),
        classTeacherId: values.classTeacherId || null,
      }
      return sectionForm?.editing
        ? updateSection(sectionForm.editing.id, payload)
        : createSection(sectionForm!.schoolClass.id, payload)
    },
    onSuccess: () => {
      invalidate()
      sectionButton.markSavedThen(() => setSectionForm(null))
    },
  })

  function openSectionForm(schoolClass: SchoolClassResponse, editing: SectionResponse | null) {
    classButton.finishNow()
    sectionButton.finishNow()
    setFormError(null)
    sectionFormMethods.reset(
      editing
        ? {
            name: editing.name,
            // == null, not === null: the API omits null fields, so no limit arrives as undefined.
            capacity: editing.capacity == null ? '' : String(editing.capacity),
            classTeacherId: editing.classTeacherId ?? '',
          }
        : { name: '', capacity: '', classTeacherId: '' },
    )
    setSectionForm({ schoolClass, editing })
  }

  async function submitSection(values: SectionValues) {
    setFormError(null)
    try {
      await saveSection.mutateAsync(values)
    } catch (err) {
      setFormError(err instanceof ApiError ? err.message : 'Could not save this section.')
    }
  }

  /* ------------------------------------------------------------- deletion */

  const removeClass = useMutation({ mutationFn: deleteClass, onSuccess: invalidate })
  const removeSection = useMutation({ mutationFn: deleteSection, onSuccess: invalidate })

  async function onDeleteClass(schoolClass: SchoolClassResponse) {
    const confirmed = await confirm({
      title: `Delete ${schoolClass.name}?`,
      description: 'Its sections are deleted with it. This cannot be undone.',
      confirmLabel: 'Delete class',
      tone: 'danger',
    })
    if (!confirmed) return

    try {
      await removeClass.mutateAsync(schoolClass.id)
      toast.success(`${schoolClass.name} deleted.`)
    } catch (err) {
      // A class with enrolled students is refused by the server with an
      // explanation, which is more useful than anything invented here.
      toast.error(err instanceof ApiError ? err.message : 'Could not delete this class.')
    }
  }

  async function onDeleteSection(section: SectionResponse) {
    const confirmed = await confirm({
      title: `Delete ${section.displayName}?`,
      description: 'This cannot be undone.',
      confirmLabel: 'Delete section',
      tone: 'danger',
    })
    if (!confirmed) return

    try {
      await removeSection.mutateAsync(section.id)
      toast.success(`${section.displayName} deleted.`)
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not delete this section.')
    }
  }

  /* -------------------------------------------------------------- render */

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Classes & sections"
        description="Your classes and their sections."
        action={
          canManage ? (
            <Button
              onClick={() => openClassForm(null)}
              leftIcon={<Plus className="size-4" aria-hidden="true" />}
            >
              Add class
            </Button>
          ) : undefined
        }
      />

      <ClassSetupGuide onAddClass={() => openClassForm(null)} />

      {formError && (
        <div
          role="alert"
          className="mb-4 flex items-start gap-2 rounded-lg border border-danger-100 bg-danger-50/70 px-3 py-2.5 text-sm text-danger-700"
        >
          <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <span>{formError}</span>
        </div>
      )}

      {classForm && (
        <Card className="mb-6">
          <CardBody>
            <form
              onSubmit={classFormMethods.handleSubmit(submitClass)}
              noValidate
              className="space-y-4"
            >
              <p className="text-sm font-medium text-ink-900">
                {classForm.editing ? `Edit ${classForm.editing.name}` : 'New class'}
              </p>
              <div className="grid gap-4 sm:grid-cols-2">
                <Input
                  label="Name"
                  required
                  hint="For example Grade 5, or Nursery"
                  error={classFormMethods.formState.errors.name?.message}
                  {...classFormMethods.register('name')}
                />
                <Input
                  label="Level"
                  type="number"
                  required
                  hint="Used for ordering; negative for pre-primary years"
                  error={classFormMethods.formState.errors.numericLevel?.message}
                  {...classFormMethods.register('numericLevel')}
                />
              </div>
              <div className="flex justify-end gap-3">
                <Button type="button" variant="secondary" onClick={() => setClassForm(null)}>
                  Cancel
                </Button>
                <Button type="submit" isLoading={saveClass.isPending} saved={classButton.saved}>
                  {classForm.editing ? 'Save changes' : 'Add class'}
                </Button>
              </div>
            </form>
          </CardBody>
        </Card>
      )}

      {sectionForm && (
        <Card className="mb-6">
          <CardBody>
            <form
              onSubmit={sectionFormMethods.handleSubmit(submitSection)}
              noValidate
              className="space-y-4"
            >
              <p className="text-sm font-medium text-ink-900">
                {sectionForm.editing
                  ? `Edit ${sectionForm.editing.displayName}`
                  : `New section in ${sectionForm.schoolClass.name}`}
              </p>
              <div className="grid gap-4 sm:grid-cols-3">
                <Input
                  label="Name"
                  required
                  hint="For example A, or Blue"
                  error={sectionFormMethods.formState.errors.name?.message}
                  {...sectionFormMethods.register('name')}
                />
                <Input
                  label="Capacity"
                  type="number"
                  hint="Leave blank for no limit"
                  error={sectionFormMethods.formState.errors.capacity?.message}
                  {...sectionFormMethods.register('capacity')}
                />
                <div className="space-y-1.5">
                  <label
                    htmlFor="classTeacherId"
                    className="block text-sm font-medium text-ink-700"
                  >
                    Class teacher
                  </label>
                  <select
                    id="classTeacherId"
                    className={fieldStyles}
                    {...sectionFormMethods.register('classTeacherId')}
                  >
                    <option value="">Not assigned</option>
                    {teachers?.map((teacher) => (
                      <option key={teacher.id} value={teacher.id}>
                        {teacher.fullName}
                      </option>
                    ))}
                  </select>
                  <p className="text-xs text-ink-500">Only active teaching staff are listed.</p>
                </div>
              </div>
              <div className="flex justify-end gap-3">
                <Button type="button" variant="secondary" onClick={() => setSectionForm(null)}>
                  Cancel
                </Button>
                <Button type="submit" isLoading={saveSection.isPending} saved={sectionButton.saved}>
                  {sectionForm.editing ? 'Save changes' : 'Add section'}
                </Button>
              </div>
            </form>
          </CardBody>
        </Card>
      )}

      {isPending && (
        <Card>
          <CardBody className="p-0">
            <TableSkeleton rows={3} columns={4} />
          </CardBody>
        </Card>
      )}

      {isError && (
        <Card>
          <CardBody className="p-0">
            <ErrorState
              message={error instanceof ApiError ? error.message : 'An unexpected error occurred.'}
              onRetry={() => void refetch()}
            />
          </CardBody>
        </Card>
      )}

      {data && data.length === 0 && (
        <Card>
          <CardBody className="p-0">
            <EmptyState
              icon={<Layers className="size-6" aria-hidden="true" />}
              title="No classes yet"
              description="Add your first class, then give it sections to place students in."
              action={
                canManage ? <Button onClick={() => openClassForm(null)}>Add class</Button> : undefined
              }
            />
          </CardBody>
        </Card>
      )}

      {data && data.length > 0 && (
        <div className="space-y-4">
          {data.map((schoolClass) => (
            <Card key={schoolClass.id} id={`class-${schoolClass.id}`} className="scroll-mt-24">
              <CardBody>
                <div className="flex flex-wrap items-center gap-3 border-b border-ink-200 pb-3">
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-2">
                      <h2 className="text-sm font-semibold text-ink-900">{schoolClass.name}</h2>
                      <Badge tone="neutral">Level {schoolClass.numericLevel}</Badge>
                    </div>
                    <p className="mt-0.5 flex items-center gap-1 text-xs text-ink-500">
                      <Users className="size-3" aria-hidden="true" />
                      {schoolClass.totalStudents} student
                      {schoolClass.totalStudents === 1 ? '' : 's'} ·{' '}
                      {schoolClass.sections.length} section
                      {schoolClass.sections.length === 1 ? '' : 's'}
                    </p>
                  </div>

                  <div className="flex flex-wrap gap-2">
                    <Link to={`/academics/classes/${schoolClass.id}/curriculum`} className={LINK_BUTTON}>
                      Subjects & teachers
                    </Link>
                    {canManage && (
                      <>
                        <Button
                          variant="secondary"
                          size="sm"
                          onClick={() => openSectionForm(schoolClass, null)}
                        >
                          Add section
                        </Button>
                        <Menu
                          label={`More for ${schoolClass.name}`}
                          floating
                          triggerTitle="More"
                          trigger={<MoreHorizontal className="size-4" aria-hidden="true" />}
                          triggerClassName={MORE_TRIGGER}
                          items={[
                            { kind: 'button', label: 'Edit class', onSelect: () => openClassForm(schoolClass) },
                            { kind: 'button', label: 'Delete class', tone: 'danger', onSelect: () => void onDeleteClass(schoolClass) },
                          ]}
                        />
                      </>
                    )}
                  </div>
                </div>

                {schoolClass.sections.length === 0 ? (
                  <p className="pt-3 text-sm text-ink-500">
                    No sections yet. Students are placed in a section, not directly in a class.
                  </p>
                ) : (
                  <ul className="divide-y divide-ink-200">
                    {schoolClass.sections.map((section) => {
                      const full =
                        section.capacity != null && section.occupied >= section.capacity
                      return (
                        <li
                          key={section.id}
                          className="flex flex-wrap items-center gap-3 py-3"
                        >
                          <div className="min-w-0 flex-1">
                            <div className="flex items-center gap-2">
                              <p className="text-sm font-medium text-ink-900">
                                {sectionLabel(section.name)}
                              </p>
                              {full && <Badge tone="warning">Full</Badge>}
                            </div>
                            <p className="mt-0.5 text-xs text-ink-500">
                              {section.occupied}
                              {section.capacity == null
                                ? ' students · no capacity limit'
                                : ` of ${section.capacity} seats`}
                              {section.classTeacherName
                                ? ` · ${section.classTeacherName}`
                                : ' · no class teacher'}
                            </p>
                          </div>

                          <div className="flex gap-2">
                            <Link to={`/academics/sections/${section.id}`} className={LINK_BUTTON}>
                              Class list
                            </Link>
                            {canManage && (
                              <Menu
                                label={`More for ${schoolClass.name} ${sectionLabel(section.name)}`}
                                floating
                                triggerTitle="More"
                                trigger={<MoreHorizontal className="size-4" aria-hidden="true" />}
                                triggerClassName={MORE_TRIGGER}
                                items={[
                                  { kind: 'button', label: 'Edit section', onSelect: () => openSectionForm(schoolClass, section) },
                                  { kind: 'button', label: 'Delete section', tone: 'danger', onSelect: () => void onDeleteSection(section) },
                                ]}
                              />
                            )}
                          </div>
                        </li>
                      )
                    })}
                  </ul>
                )}
              </CardBody>
            </Card>
          ))}
        </div>
      )}

      {data && data.length > 0 && (
        <p className="mt-6 flex items-center gap-1.5 text-xs text-ink-600">
          <GraduationCap className="size-3.5" aria-hidden="true" />
          Occupancy counts students enrolled in the current academic session.
        </p>
      )}
    </PageContainer>
  )
}

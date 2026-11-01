import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { fetchClassSetup } from '@/api/endpoints/academics'
import type { ClassSetupStatus } from '@/api/types'
import { StepGuide, type GuideStep } from '@/components/ui/StepGuide'
import { useAuth } from '@/features/auth/AuthProvider'

const OPEN_KEY = 'classes.setupGuideOpen'

function readOpen(): boolean {
  try {
    return localStorage.getItem(OPEN_KEY) === '1'
  } catch {
    return false
  }
}

const plural = (n: number, one: string, many: string) => `${n} ${n === 1 ? one : many}`

interface SetupStep extends GuideStep {
  /** What is still missing, in a short sentence; empty when the step is done. */
  missing: string
  next?: { to?: string; onClick?: () => void }
}

/** The four set-up steps, ticked from the server's counts. */
function setupSteps(status: ClassSetupStatus, can: (permission: string) => boolean, onAddClass: () => void): SetupStep[] {
  const manage = can('academics:manage')
  const hasClasses = status.classes > 0
  const sectionGaps = [
    status.classesWithoutSections > 0 && `${plural(status.classesWithoutSections, 'class has', 'classes have')} no sections`,
    status.sectionsWithoutClassTeacher > 0 && `${plural(status.sectionsWithoutClassTeacher, 'section has', 'sections have')} no class teacher`,
  ].filter(Boolean)
  const subjectGaps = [
    status.classesWithoutSubjects > 0 && `${plural(status.classesWithoutSubjects, 'class has', 'classes have')} no subjects`,
    status.classesWithSubjectsUntaught > 0 && `${plural(status.classesWithSubjectsUntaught, 'class has', 'classes have')} subjects without a teacher`,
  ].filter(Boolean)
  const scrollTo = (classId?: string | null) => () =>
    document.getElementById(`class-${classId}`)?.scrollIntoView?.({ behavior: 'smooth', block: 'start' })

  return [
    {
      label: 'Add classes', to: '/academics/classes', allowed: manage, done: hasClasses,
      missing: hasClasses ? '' : 'No classes yet',
      next: { onClick: onAddClass },
    },
    {
      label: 'Sections and class teachers', to: '/academics/classes', allowed: manage,
      done: hasClasses && sectionGaps.length === 0,
      missing: hasClasses ? sectionGaps.join(' · ') : 'Add a class first',
      next: { onClick: scrollTo(status.firstClassMissingSections) },
    },
    {
      label: 'Subjects & teachers', to: '/academics/classes', allowed: manage,
      done: hasClasses && subjectGaps.length === 0,
      missing: hasClasses ? subjectGaps.join(' · ') : 'Add a class first',
      next: status.firstClassMissingTeachers ? { to: `/academics/classes/${status.firstClassMissingTeachers}/curriculum` } : undefined,
    },
    {
      label: 'Students in classes', to: '/academics/classes', allowed: can('student:update'),
      done: status.studentsNotInAClass === 0,
      missing: status.studentsNotInAClass > 0 ? `${plural(status.studentsNotInAClass, "student isn't", "students aren't")} in any class` : '',
      next: status.firstSection ? { to: `/academics/sections/${status.firstSection}?add=1` } : undefined,
    },
  ]
}

/**
 * The class set-up guide at the top of the Classes page (owner, 2026-11-02): Add classes, Sections and class
 * teachers, Subjects & teachers, Students in classes, each ticked by itself when complete. The first step not
 * done says what is missing and has the Next step. All done, it folds to "Class setup complete ✓", which opens
 * again (remembered on this device). Shown to people who can take at least one step; a step they cannot take
 * is greyed, as in the Exams guide.
 */
export function ClassSetupGuide({ onAddClass }: { onAddClass: () => void }) {
  const { can } = useAuth()
  const canAny = can('academics:manage') || can('student:update')
  const query = useQuery({ queryKey: ['academics', 'setup-status'], queryFn: fetchClassSetup, enabled: canAny })
  const [open, setOpen] = useState(readOpen)

  if (!canAny || !query.data) return null
  const steps = setupSteps(query.data, can, onAddClass)
  const currentIndex = steps.findIndex((step) => !step.done)
  const allDone = currentIndex === -1

  function toggle() {
    setOpen((value) => {
      try {
        localStorage.setItem(OPEN_KEY, value ? '0' : '1')
      } catch {
        // Not remembered; it still opens for this visit.
      }
      return !value
    })
  }

  if (allDone && !open) {
    return (
      <p className="mb-6 flex items-center gap-2 text-sm text-ink-700" data-testid="setup-complete">
        <span className="font-medium text-success-700">Class setup complete ✓</span>
        <button type="button" onClick={toggle} className="font-medium text-brand-700 hover:underline">
          Show steps
        </button>
      </p>
    )
  }

  const current = allDone ? undefined : steps[currentIndex]!
  return (
    <div className="mb-6">
      <StepGuide
        label="Class setup steps"
        steps={steps.map((step, index) => ({ ...step, current: index === currentIndex }))}
        // Just "Next step": it fixes the step already marked, and the line below names what is missing.
        next={current?.allowed && current.next ? { label: '', ...current.next } : undefined}
      />
      <p className="-mt-4 text-sm text-ink-600" data-testid="setup-missing">
        {current ? `${current.label}: ${current.missing}.` : 'Class setup complete.'}
        {allDone && (
          <button type="button" onClick={toggle} className="ml-2 font-medium text-brand-700 hover:underline">
            Hide steps
          </button>
        )}
      </p>
    </div>
  )
}

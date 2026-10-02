import { useQuery } from '@tanstack/react-query'
import { fetchClasses, fetchSections } from '@/api/endpoints/academics'
import { fetchExams } from '@/api/endpoints/exams'
import type { ReportParameterSpec } from '@/api/types'
import { fieldStyles } from '@/components/ui/fieldStyles'

const STUDENT_STATUSES = [
  'ACTIVE',
  'INACTIVE',
  'GRADUATED',
  'TRANSFERRED',
  'WITHDRAWN',
] as const

interface ReportParameterFormProps {
  parameters: ReportParameterSpec[]
  values: Record<string, string>
  onChange: (name: string, value: string) => void
}

/**
 * Builds a report's form from the catalogue.
 *
 * There is no per-report form in this codebase, deliberately. The server says
 * what each report takes and this renders it, so the form and the endpoint
 * cannot disagree about the parameters -- and a report added later needs no
 * frontend change at all.
 *
 * The lookup queries are lazy: `enabled` keeps a report with no class picker
 * from fetching every class in the school.
 */
export function ReportParameterForm({
  parameters,
  values,
  onChange,
}: ReportParameterFormProps) {
  const needs = (kind: ReportParameterSpec['kind']) =>
    parameters.some((parameter) => parameter.kind === kind)

  const classesQuery = useQuery({
    queryKey: ['academics', 'classes'],
    queryFn: fetchClasses,
    enabled: needs('CLASS'),
  })

  const sectionsQuery = useQuery({
    queryKey: ['academics', 'sections'],
    queryFn: fetchSections,
    enabled: needs('SECTION'),
  })

  const examsQuery = useQuery({
    queryKey: ['exams'],
    queryFn: fetchExams,
    enabled: needs('EXAM'),
  })

  if (parameters.length === 0) {
    return (
      <p className="text-sm text-ink-500">This report takes no parameters.</p>
    )
  }

  return (
    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
      {parameters.map((parameter) => {
        const id = `report-param-${parameter.name}`
        const value = values[parameter.name] ?? ''

        return (
          <div key={parameter.name}>
            <label
              htmlFor={id}
              className="mb-1.5 block text-sm font-medium text-ink-700"
            >
              {parameter.label}
              {parameter.required && (
                <span className="ml-1 text-danger-600" aria-hidden="true">
                  *
                </span>
              )}
              {/* The asterisk is decorative; screen readers get the real thing. */}
              {parameter.required && <span className="sr-only"> (required)</span>}
            </label>

            {parameter.kind === 'MONTH' || parameter.kind === 'TEXT' ? (
              <input
                id={id}
                type={parameter.kind === 'MONTH' ? 'month' : 'text'}
                value={value}
                required={parameter.required}
                maxLength={parameter.kind === 'TEXT' ? 100 : undefined}
                // Browsers without a month picker show a text box: say the form.
                placeholder={parameter.kind === 'MONTH' ? 'YYYY-MM' : undefined}
                pattern={parameter.kind === 'MONTH' ? '[0-9]{4}-[0-9]{2}' : undefined}
                onChange={(event) => onChange(parameter.name, event.target.value)}
                className={fieldStyles}
                aria-describedby={parameter.help ? `${id}-help` : undefined}
              />
            ) : parameter.kind === 'DATE' ? (
              <input
                id={id}
                type="date"
                value={value}
                required={parameter.required}
                onChange={(event) => onChange(parameter.name, event.target.value)}
                className={fieldStyles}
                aria-describedby={parameter.help ? `${id}-help` : undefined}
              />
            ) : (
              <select
                id={id}
                value={value}
                required={parameter.required}
                onChange={(event) => onChange(parameter.name, event.target.value)}
                className={fieldStyles}
                aria-describedby={parameter.help ? `${id}-help` : undefined}
              >
                {/* An optional parameter needs a way back to "unset". */}
                <option value="">
                  {parameter.required ? 'Select…' : 'All'}
                </option>

                {parameter.kind === 'CLASS' &&
                  (classesQuery.data ?? []).map((schoolClass) => (
                    <option key={schoolClass.id} value={schoolClass.id}>
                      {schoolClass.name}
                    </option>
                  ))}

                {parameter.kind === 'SECTION' &&
                  (sectionsQuery.data ?? []).map((section) => (
                    <option key={section.id} value={section.id}>
                      {section.displayName}
                    </option>
                  ))}

                {parameter.kind === 'EXAM' &&
                  (examsQuery.data ?? []).map((exam) => (
                    <option key={exam.id} value={exam.id}>
                      {exam.name}
                    </option>
                  ))}

                {parameter.kind === 'STUDENT_STATUS' &&
                  STUDENT_STATUSES.map((status) => (
                    <option key={status} value={status}>
                      {status.charAt(0) + status.slice(1).toLowerCase()}
                    </option>
                  ))}
              </select>
            )}

            {parameter.help && (
              <p id={`${id}-help`} className="mt-1 text-xs text-ink-500">
                {parameter.help}
              </p>
            )}
          </div>
        )
      })}
    </div>
  )
}

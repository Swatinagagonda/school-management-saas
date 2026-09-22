import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ReactNode } from 'react'
import { describe, expect, it, vi } from 'vitest'
import type { ReportParameterSpec } from '@/api/types'
import { ReportParameterForm } from './ReportParameterForm'

/**
 * The form is generated from the catalogue, so these assert the generation
 * rather than any particular report: that a spec produces the right control,
 * that required is conveyed to a screen reader and not only with an asterisk,
 * and that an optional parameter keeps a way back to "unset".
 */

vi.mock('@/api/endpoints/academics', () => ({
  fetchClasses: vi.fn().mockResolvedValue([
    { id: 'class-1', name: 'Grade 5' },
  ]),
  fetchSections: vi.fn().mockResolvedValue([]),
}))

vi.mock('@/api/endpoints/exams', () => ({
  fetchExams: vi.fn().mockResolvedValue([]),
}))

function wrapper({ children }: { children: ReactNode }) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>
}

function renderForm(parameters: ReportParameterSpec[], onChange = vi.fn()) {
  render(
    <ReportParameterForm parameters={parameters} values={{}} onChange={onChange} />,
    { wrapper },
  )
  return onChange
}

const fromDate: ReportParameterSpec = {
  name: 'from',
  label: 'From',
  kind: 'DATE',
  required: true,
  help: null,
}

const classPicker: ReportParameterSpec = {
  name: 'classId',
  label: 'Class',
  kind: 'CLASS',
  required: false,
  help: 'Leave blank for the whole school.',
}

describe('ReportParameterForm', () => {
  it('renders a date control for a DATE parameter and reports changes by name', async () => {
    const onChange = renderForm([fromDate])

    const input = screen.getByLabelText(/From/)
    await userEvent.type(input, '2026-04-01')

    // The name is what the query string uses, so it has to survive the form.
    expect(onChange).toHaveBeenCalledWith('from', expect.any(String))
  })

  it('conveys required to assistive tech, not just with an asterisk', () => {
    renderForm([fromDate])

    // The asterisk is aria-hidden; this is the part a screen reader gets.
    expect(screen.getByLabelText(/From.*required/i)).toBeInTheDocument()
  })

  it('gives an optional parameter a way back to unset', async () => {
    renderForm([classPicker])

    const select = await screen.findByLabelText(/Class/)
    // Without this option a user who picked a class could never return to
    // "the whole school" without reloading the page.
    expect(screen.getByRole('option', { name: 'All' })).toBeInTheDocument()
    expect(select).toBeInTheDocument()
  })

  it('shows the help text the catalogue supplied', async () => {
    renderForm([classPicker])

    expect(
      await screen.findByText('Leave blank for the whole school.'),
    ).toBeInTheDocument()
  })

  it('says so plainly when a report takes no parameters', () => {
    renderForm([])

    expect(screen.getByText(/takes no parameters/i)).toBeInTheDocument()
  })
})

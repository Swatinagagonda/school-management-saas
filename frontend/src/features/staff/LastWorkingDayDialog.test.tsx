import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { LastWorkingDayDialog } from './LastWorkingDayDialog'

/* Owner, 2026-12-16, V85: leaving asks for the last working day, today filled in; never before joining. */
describe('Last working day', () => {
  it('today filled in; a day before joining cannot be saved; Save sends the day', async () => {
    const user = userEvent.setup()
    const onConfirm = vi.fn()
    render(<LastWorkingDayDialog name="Ravi K" label="Mark as Resigned" joiningDate="2020-04-01" busy={false}
      warning="Their sign-in account will be suspended and all sessions ended." onClose={vi.fn()} onConfirm={onConfirm} />)
    const day = screen.getByLabelText('Last working day')
    const d = new Date()
    expect(day).toHaveValue(`${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`)
    expect(screen.getByText(/sign-in account will be suspended/)).toBeInTheDocument()
    await user.clear(day)
    await user.type(day, '2019-01-01')
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()
    await user.clear(day)
    await user.type(day, '2026-03-31')
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(onConfirm).toHaveBeenCalledWith('2026-03-31')
  })
})

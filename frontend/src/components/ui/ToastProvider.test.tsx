import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { Button } from './Button'
import { ToastProvider, useToast } from './ToastProvider'

function Harness() {
  const toast = useToast()

  return (
    <>
      <Button onClick={() => toast.success('Student archived.')}>Succeed</Button>
      <Button onClick={() => toast.error('Could not archive this student.')}>Fail</Button>
    </>
  )
}

function renderHarness() {
  render(
    <ToastProvider>
      <Harness />
    </ToastProvider>,
  )
}

describe('ToastProvider', () => {
  it('shows a success message', async () => {
    renderHarness()
    await userEvent.click(screen.getByRole('button', { name: 'Succeed' }))

    expect(await screen.findByText('Student archived.')).toBeInTheDocument()
  })

  it('announces an error assertively, as an alert', async () => {
    renderHarness()
    await userEvent.click(screen.getByRole('button', { name: 'Fail' }))

    // role="alert" is what makes a failure reach someone who is not looking
    // at the corner of the screen it appeared in.
    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('Could not archive this student.')
  })

  it('does not announce a success assertively', async () => {
    renderHarness()
    await userEvent.click(screen.getByRole('button', { name: 'Succeed' }))
    await screen.findByText('Student archived.')

    // An assertive success interrupts whatever the user was being told, to
    // say something they already know they did.
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('Student archived.')
  })

  it('can be dismissed by hand', async () => {
    renderHarness()
    await userEvent.click(screen.getByRole('button', { name: 'Fail' }))
    await screen.findByRole('alert')

    await userEvent.click(screen.getByRole('button', { name: 'Dismiss' }))

    await waitFor(() =>
      expect(screen.queryByText('Could not archive this student.')).not.toBeInTheDocument(),
    )
  })

  it('stacks several toasts rather than replacing one with the next', async () => {
    renderHarness()

    await userEvent.click(screen.getByRole('button', { name: 'Succeed' }))
    await userEvent.click(screen.getByRole('button', { name: 'Fail' }))

    // Two actions in quick succession are two things worth saying. Keying on
    // a timestamp would collide here and silently drop one.
    expect(await screen.findByText('Student archived.')).toBeInTheDocument()
    expect(screen.getByText('Could not archive this student.')).toBeInTheDocument()
  })
})

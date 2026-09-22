import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { Button } from './Button'
import { ConfirmProvider, useConfirm } from './ConfirmProvider'

/**
 * The behaviour that made this worth replacing `window.confirm`: it is a real
 * dialog in the document, so it can be asserted on -- and it has to resolve,
 * whichever way it is dismissed, or the caller's `await` hangs forever.
 */

function Harness({ onResult }: { onResult: (value: boolean) => void }) {
  const confirm = useConfirm()

  return (
    <Button
      onClick={async () => {
        onResult(
          await confirm({
            title: 'Delete Grade 5?',
            description: 'Its sections go with it.',
            confirmLabel: 'Delete class',
            tone: 'danger',
          }),
        )
      }}
    >
      Delete
    </Button>
  )
}

function renderHarness() {
  const onResult = vi.fn()
  render(
    <ConfirmProvider>
      <Harness onResult={onResult} />
    </ConfirmProvider>,
  )
  return onResult
}

describe('ConfirmProvider', () => {
  it('shows a labelled dialog with the caller’s wording', async () => {
    renderHarness()
    await userEvent.click(screen.getByRole('button', { name: 'Delete' }))

    const dialog = await screen.findByRole('dialog')
    // Named by its title, so a screen reader announces what opened rather
    // than just "dialog".
    expect(dialog).toHaveAccessibleName('Delete Grade 5?')
    expect(screen.getByText('Its sections go with it.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Delete class' })).toBeInTheDocument()
  })

  it('resolves true when confirmed', async () => {
    const onResult = renderHarness()
    await userEvent.click(screen.getByRole('button', { name: 'Delete' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Delete class' }))

    await waitFor(() => expect(onResult).toHaveBeenCalledWith(true))
  })

  it('resolves false when cancelled', async () => {
    const onResult = renderHarness()
    await userEvent.click(screen.getByRole('button', { name: 'Delete' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Cancel' }))

    await waitFor(() => expect(onResult).toHaveBeenCalledWith(false))
  })

  it('resolves false on Escape, so a dismissed dialog never hangs the caller', async () => {
    const onResult = renderHarness()
    await userEvent.click(screen.getByRole('button', { name: 'Delete' }))
    await screen.findByRole('dialog')

    await userEvent.keyboard('{Escape}')

    await waitFor(() => expect(onResult).toHaveBeenCalledWith(false))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('can be opened again after being answered', async () => {
    const onResult = renderHarness()

    await userEvent.click(screen.getByRole('button', { name: 'Delete' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Cancel' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())

    // A resolver left behind from the first round would break the second.
    await userEvent.click(screen.getByRole('button', { name: 'Delete' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Delete class' }))

    await waitFor(() => expect(onResult).toHaveBeenNthCalledWith(2, true))
  })

  it('returns focus to the control that opened it', async () => {
    renderHarness()
    const trigger = screen.getByRole('button', { name: 'Delete' })

    await userEvent.click(trigger)
    await userEvent.click(await screen.findByRole('button', { name: 'Cancel' }))

    // Otherwise a keyboard user is dropped at the top of the document, having
    // lost the row they were working on.
    await waitFor(() => expect(trigger).toHaveFocus())
  })
})

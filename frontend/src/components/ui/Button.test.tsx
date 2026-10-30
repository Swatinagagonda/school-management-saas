import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { Button } from './Button'

describe('Button', () => {
  it('renders its label and fires onClick', async () => {
    const onClick = vi.fn()
    render(<Button onClick={onClick}>Add Student</Button>)

    await userEvent.click(screen.getByRole('button', { name: 'Add Student' }))

    expect(onClick).toHaveBeenCalledOnce()
  })

  it('does not fire onClick while loading', async () => {
    const onClick = vi.fn()
    render(
      <Button isLoading onClick={onClick}>
        Saving
      </Button>,
    )

    const button = screen.getByRole('button', { name: /saving/i })
    expect(button).toBeDisabled()
    expect(button).toHaveAttribute('aria-busy', 'true')

    await userEvent.click(button)
    expect(onClick).not.toHaveBeenCalled()
  })

  it('does not fire onClick when disabled', async () => {
    const onClick = vi.fn()
    render(
      <Button disabled onClick={onClick}>
        Delete
      </Button>,
    )

    await userEvent.click(screen.getByRole('button', { name: 'Delete' }))
    expect(onClick).not.toHaveBeenCalled()
  })

  it('defaults to type=button so it never submits a form by accident', () => {
    render(<Button>Cancel</Button>)
    expect(screen.getByRole('button', { name: 'Cancel' })).toHaveAttribute('type', 'button')
  })

  it('saved: says "Saved" with a tick, cannot be clicked, and tells screen readers', async () => {
    const onClick = vi.fn()
    const { rerender } = render(<Button saved={false} onClick={onClick}>Save changes</Button>)
    expect(screen.getByRole('status')).toHaveTextContent('')

    rerender(<Button saved onClick={onClick}>Save changes</Button>)
    const button = screen.getByRole('button', { name: 'Saved' })
    expect(button).toBeDisabled()
    expect(screen.getByRole('status')).toHaveTextContent('Saved')
    await userEvent.click(button)
    expect(onClick).not.toHaveBeenCalled()

    rerender(<Button saved={false} onClick={onClick}>Save changes</Button>)
    expect(screen.getByRole('button', { name: 'Save changes' })).toBeEnabled()
  })

  it('saved while still loading shows the spinner, not "Saved"', () => {
    render(<Button saved isLoading>Save</Button>)
    expect(screen.queryByRole('button', { name: 'Saved' })).not.toBeInTheDocument()
  })

  it('a button that never saves has no status region', () => {
    render(<Button>Delete</Button>)
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })
})

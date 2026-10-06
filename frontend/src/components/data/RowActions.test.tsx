import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import { RowActions } from './RowActions'

describe('RowActions', () => {
  it('is an icon button with the Actions tooltip, names whose row it is, and opens the menu', async () => {
    const onSelect = vi.fn()
    const user = userEvent.setup()
    render(
      <MemoryRouter>
        <RowActions
          name="Asha Rao"
          items={[
            { kind: 'link', label: 'View profile', to: '/students/st-1' },
            { kind: 'button', label: 'Reset portal password', onSelect },
          ]}
        />
      </MemoryRouter>,
    )

    const button = screen.getByRole('button', { name: 'Actions for Asha Rao' })
    // A small icon button: no visible word, "Actions" as its tooltip.
    expect(button).toHaveAttribute('title', 'Actions')
    expect(button.querySelector('svg')).not.toBeNull()
    expect(button).toHaveAttribute('aria-haspopup', 'menu')
    expect(button).toHaveAttribute('aria-expanded', 'false')

    await user.click(button)
    const menu = screen.getByRole('menu', { name: 'Actions for Asha Rao' })
    // Floating: on the page itself, not inside the row, so a scrolling table cannot clip it.
    expect(button.parentElement!.contains(menu)).toBe(false)
    expect(within(menu).getByRole('menuitem', { name: 'View profile' })).toHaveAttribute('href', '/students/st-1')

    await user.click(within(menu).getByRole('menuitem', { name: 'Reset portal password' }))
    expect(onSelect).toHaveBeenCalledTimes(1)
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
  })
})

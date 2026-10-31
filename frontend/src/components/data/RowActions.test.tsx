import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import { RowActions, type RowAction } from './RowActions'
import { TableWidthContext } from './tableWidth'

function actions(onSelect: () => void): RowAction[] {
  return [
    { label: 'View profile', short: 'View', accessibleName: 'View Asha Rao', tone: 'brand', icon: <svg />, to: '/students/st-1' },
    { label: 'Reset portal password', short: 'Reset password', accessibleName: 'Reset portal password for Asha Rao',
      tone: 'warning', icon: <svg />, onSelect },
  ]
}

function renderAt(width: number | null, onSelect = vi.fn()) {
  render(
    <MemoryRouter>
      <TableWidthContext value={width}>
        <RowActions name="Asha Rao" actions={actions(onSelect)} labelsFrom={1000} iconsFrom={680} />
      </TableWidthContext>
    </MemoryRouter>,
  )
  return onSelect
}

describe('RowActions', () => {
  it('is one icon button with the Actions tooltip on a narrow table, naming whose row it is, and opens the menu', async () => {
    const onSelect = renderAt(679)
    const user = userEvent.setup()

    const button = screen.getByRole('button', { name: 'Actions for Asha Rao' })
    // A small icon button: no visible word, "Actions" as its tooltip.
    expect(button).toHaveAttribute('title', 'Actions')
    expect(button.querySelector('svg')).not.toBeNull()
    expect(button).toHaveAttribute('aria-haspopup', 'menu')
    expect(button).toHaveAttribute('aria-expanded', 'false')
    expect(screen.queryByRole('link')).not.toBeInTheDocument()

    await user.click(button)
    const menu = screen.getByRole('menu', { name: 'Actions for Asha Rao' })
    // Floating: on the page itself, not inside the row, so a scrolling table cannot clip it.
    expect(button.parentElement!.contains(menu)).toBe(false)
    expect(within(menu).getByRole('menuitem', { name: 'View profile' })).toHaveAttribute('href', '/students/st-1')

    await user.click(within(menu).getByRole('menuitem', { name: 'Reset portal password' }))
    expect(onSelect).toHaveBeenCalledTimes(1)
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
  })

  it('is the menu until the table has been measured', () => {
    renderAt(null)
    expect(screen.getByRole('button', { name: 'Actions for Asha Rao' })).toBeInTheDocument()
  })

  it('is small coloured icons with tooltips from iconsFrom', async () => {
    const onSelect = renderAt(680)
    const view = screen.getByRole('link', { name: 'View Asha Rao' })
    expect(view).toHaveAttribute('title', 'View')
    expect(view).toHaveTextContent('')
    expect(view).toHaveClass('w-8', 'bg-brand-50')
    const reset = screen.getByRole('button', { name: 'Reset portal password for Asha Rao' })
    expect(reset).toHaveClass('bg-warning-50')
    expect(screen.queryByRole('button', { name: /^Actions for/ })).not.toBeInTheDocument()

    await userEvent.setup().click(reset)
    expect(onSelect).toHaveBeenCalledTimes(1)
  })

  it('is coloured buttons with their words from labelsFrom, with no tooltips', () => {
    renderAt(1000)
    const view = screen.getByRole('link', { name: 'View Asha Rao' })
    expect(view).toHaveTextContent('View')
    expect(view).not.toHaveAttribute('title')
    expect(screen.getByRole('button', { name: 'Reset portal password for Asha Rao' })).toHaveTextContent('Reset password')
    expect(screen.queryByRole('button', { name: /^Actions for/ })).not.toBeInTheDocument()
  })

  it('stays the menu at any width when a list gives no thresholds', () => {
    render(
      <MemoryRouter>
        <TableWidthContext value={2000}>
          <RowActions name="Asha Rao" actions={actions(vi.fn())} />
        </TableWidthContext>
      </MemoryRouter>,
    )
    expect(screen.getByRole('button', { name: 'Actions for Asha Rao' })).toBeInTheDocument()
  })
})

describe('RowActions, steady', () => {
  const steady = (onSelect: () => void): RowAction[] => [
    { label: 'Edit', short: 'Edit', accessibleName: 'Edit Asha Rao', tone: 'success', icon: <svg />, to: '/students/st-1/edit', pinned: true },
    { label: 'Reset portal password', short: 'Reset password', accessibleName: 'Reset portal password for Asha Rao',
      tone: 'warning', icon: <svg />, onSelect },
  ]

  it('pinned actions as buttons with words, the rest in "More", whatever the width; under 48rem the words hide', async () => {
    for (const width of [null, 300, 2000]) {
      const onSelect = vi.fn()
      const { unmount } = render(
        <MemoryRouter>
          <TableWidthContext value={width}><RowActions name="Asha Rao" actions={steady(onSelect)} steady /></TableWidthContext>
        </MemoryRouter>,
      )
      expect(screen.getByRole('link', { name: 'Edit Asha Rao' })).toHaveTextContent('Edit')
      // On a table under 48rem the words hide (still read out), the icons stay, and the tooltip says it.
      expect(screen.getByText('Edit')).toHaveClass('@max-3xl:sr-only')
      expect(screen.getByRole('link', { name: 'Edit Asha Rao' })).toHaveAttribute('title', 'Edit')
      const more = screen.getByRole('button', { name: 'More actions for Asha Rao' })
      expect(more).toHaveAttribute('title', 'More')
      expect(more).toHaveTextContent('More')
      expect(more).toHaveAttribute('aria-haspopup', 'menu')
      await userEvent.click(more)
      await userEvent.click(screen.getByRole('menuitem', { name: 'Reset portal password' }))
      expect(onSelect).toHaveBeenCalledTimes(1)
      unmount()
    }
  })

  it('no More when everything is pinned, and nothing at all with no actions', () => {
    const { unmount } = render(
      <MemoryRouter><RowActions name="Asha Rao" actions={steady(vi.fn()).slice(0, 1)} steady /></MemoryRouter>,
    )
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
    unmount()
    const { container } = render(<MemoryRouter><RowActions name="Asha Rao" actions={[]} steady /></MemoryRouter>)
    expect(container).toBeEmptyDOMElement()
  })
})

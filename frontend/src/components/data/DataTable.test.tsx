import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { DataTable } from './DataTable'
import { exportColumns, pageOf, screenColumns, type DataColumn } from './table'

interface Row {
  id: string
  name: string
  fee: string
}

const columns: DataColumn<Row>[] = [
  { key: 'name', header: 'Name', value: (r) => r.name },
  { key: 'fee', header: 'Fee', kind: 'money', value: (r) => r.fee },
  { key: 'phone', header: 'Phone', exportOnly: true, value: () => '98450' },
  { key: 'act', header: '', screenOnly: true, value: () => null, cell: () => <button type="button">Open</button> },
]

const rows: Row[] = Array.from({ length: 30 }, (_, i) => ({ id: String(i), name: `Pupil ${i + 1}`, fee: '125000.00' }))

describe('pageOf', () => {
  it('slices rows into a server-shaped page', () => {
    const second = pageOf(rows, 1, 25)
    expect(second.content).toHaveLength(5)
    expect(second).toMatchObject({ page: 1, totalPages: 2, totalElements: 30, first: false, last: true })
  })

  it('never goes past the last page', () => {
    expect(pageOf(rows, 9, 10).page).toBe(2)
    expect(pageOf([], 0, 10)).toMatchObject({ totalPages: 1, first: true, last: true })
  })
})

describe('column selection', () => {
  it('keeps screen-only columns off exports and export-only columns off screen', () => {
    expect(screenColumns(columns).map((c) => c.key)).toEqual(['name', 'fee', 'act'])
    expect(exportColumns(columns).map((c) => c.key)).toEqual(['name', 'fee', 'phone'])
  })
})

describe('DataTable', () => {
  beforeEach(() => localStorage.clear())

  it('shows money in rupees and offers the rows-per-page choices', async () => {
    const onPageSizeChange = vi.fn()
    render(
      <MemoryRouter>
        <DataTable
          columns={columns}
          page={pageOf(rows, 0, 10)}
          rowKey={(r) => r.id}
          mobileRow={(r) => r.name}
          onPageChange={() => {}}
          pageSize={10}
          onPageSizeChange={onPageSizeChange}
          noun="pupils"
          caption="Pupils"
        />
      </MemoryRouter>,
    )

    expect(screen.getAllByText('₹1,25,000.00').length).toBeGreaterThan(0)
    expect(screen.queryByText('98450')).not.toBeInTheDocument()
    expect(screen.getByText(/of/, { selector: 'p' })).toHaveTextContent('Showing 1–10 of 30 pupils')

    await userEvent.selectOptions(screen.getByLabelText('Rows per page'), '50')
    expect(onPageSizeChange).toHaveBeenCalledWith(50)
  })
  it('with rowHref, a click on the row opens its record; a click on its button does not', async () => {
    const opened = vi.fn()
    render(
      <MemoryRouter initialEntries={['/pupils']}>
        <Routes>
          <Route path="/pupils" element={
            <DataTable
              columns={columns.map((c) => (c.key === 'act' ? { ...c, cell: () => <button type="button" onClick={opened}>Open</button> } : c))}
              page={pageOf(rows, 0, 10)}
              rowKey={(r) => r.id}
              rowHref={(r) => `/pupils/${r.id}`}
              mobileRow={(r) => r.name}
              onPageChange={() => {}}
              pageSize={10}
              onPageSizeChange={() => {}}
              noun="pupils"
              caption="Pupils"
            />
          } />
          <Route path="/pupils/:id" element={<p>Record page</p>} />
        </Routes>
      </MemoryRouter>,
    )
    const row = screen.getAllByRole('row')[1]!
    expect(row).toHaveClass('cursor-pointer')
    await userEvent.click(within(row).getByRole('button', { name: 'Open' }))
    expect(opened).toHaveBeenCalledTimes(1)
    expect(screen.queryByText('Record page')).not.toBeInTheDocument()

    await userEvent.click(within(row).getAllByRole('cell')[1]!)
    expect(screen.getByText('Record page')).toBeInTheDocument()
  })

  it('with rowHref, Ctrl-click opens the record in a new tab, and selecting text opens nothing', async () => {
    const open = vi.spyOn(window, 'open').mockReturnValue(null)
    render(
      <MemoryRouter initialEntries={['/pupils']}>
        <Routes>
          <Route path="/pupils" element={
            <DataTable
              columns={columns}
              page={pageOf(rows, 0, 10)}
              rowKey={(r) => r.id}
              rowHref={(r) => `/pupils/${r.id}`}
              mobileRow={(r) => r.name}
              onPageChange={() => {}}
              pageSize={10}
              onPageSizeChange={() => {}}
              noun="pupils"
              caption="Pupils"
            />
          } />
          <Route path="/pupils/:id" element={<p>Record page</p>} />
        </Routes>
      </MemoryRouter>,
    )
    const cell = within(screen.getAllByRole('row')[1]!).getAllByRole('cell')[0]!
    const user = userEvent.setup()
    await user.keyboard('{Control>}')
    await user.click(cell)
    await user.keyboard('{/Control}')
    expect(open).toHaveBeenCalledWith('/pupils/0', '_blank', 'noopener')
    expect(screen.queryByText('Record page')).not.toBeInTheDocument()

    open.mockClear()
    const selection = vi.spyOn(window, 'getSelection').mockReturnValue({ toString: () => 'Pupil 1' } as Selection)
    await user.click(cell)
    expect(open).not.toHaveBeenCalled()
    expect(screen.queryByText('Record page')).not.toBeInTheDocument()
    selection.mockRestore()
    open.mockRestore()
  })

  it('without rowHref, rows are plain', () => {
    render(
      <MemoryRouter>
        <DataTable columns={columns} page={pageOf(rows, 0, 10)} rowKey={(r) => r.id} mobileRow={(r) => r.name}
          onPageChange={() => {}} pageSize={10} onPageSizeChange={() => {}} noun="pupils" caption="Pupils" />
      </MemoryRouter>,
    )
    expect(screen.getAllByRole('row')[1]).not.toHaveClass('cursor-pointer')
  })
})

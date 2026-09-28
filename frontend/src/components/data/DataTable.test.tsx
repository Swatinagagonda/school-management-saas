import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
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
      />,
    )

    expect(screen.getAllByText('₹1,25,000.00').length).toBeGreaterThan(0)
    expect(screen.queryByText('98450')).not.toBeInTheDocument()
    expect(screen.getByText(/of/, { selector: 'p' })).toHaveTextContent('Showing 1–10 of 30 pupils')

    await userEvent.selectOptions(screen.getByLabelText('Rows per page'), '50')
    expect(onPageSizeChange).toHaveBeenCalledWith(50)
  })
})

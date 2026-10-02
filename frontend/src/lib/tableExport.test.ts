import { describe, expect, it } from 'vitest'
import { printableHtml, toCsv, type ExportColumn } from './tableExport'

interface Row {
  name: string
  amount: string
  count: number | null
}

const columns: ExportColumn<Row>[] = [
  { header: 'Name', value: (r) => r.name },
  { header: 'Amount', kind: 'money', value: (r) => r.amount },
  { header: 'Count', kind: 'number', value: (r) => r.count },
]

describe('toCsv', () => {
  it('quotes commas, quotes and line breaks, and leaves plain values alone', () => {
    const csv = toCsv(columns, [
      { name: 'Rao, Asha', amount: '125000.00', count: 2 },
      { name: 'Said "Hi"\nthere', amount: '-3000.00', count: null },
    ])
    expect(csv.split('\r\n')).toEqual([
      'Name,Amount,Count',
      '"Rao, Asha",125000.00,2',
      '"Said ""Hi""\nthere",-3000.00,',
    ])
  })

  it('never lets a cell run as a spreadsheet formula', () => {
    const csv = toCsv(columns, [{ name: '=HYPERLINK("x")', amount: '0.00', count: 0 }])
    expect(csv).toContain(`"'=HYPERLINK(""x"")"`)
  })
})

describe('printableHtml', () => {
  it('shows money in rupees and escapes what people typed', () => {
    const html = printableHtml({
      fileName: 'x',
      title: 'Receipts <today>',
      columns,
      rows: [{ name: '<script>alert(1)</script>', amount: '100000.00', count: 1 }],
    })
    expect(html).toContain('₹1,00,000.00')
    expect(html).toContain('&lt;script&gt;')
    expect(html).not.toContain('<script>alert')
    expect(html).toContain('Receipts &lt;today&gt;')
    expect(html).toContain('1 rows')
  })

  it('prints the headline figures above the table, escaped', () => {
    const html = printableHtml({
      fileName: 'x',
      title: 'Expenses',
      columns,
      rows: [],
      summary: [{ label: 'Total', value: '1500.00' }, { label: '<b>', value: 'x' }],
    })
    expect(html).toContain('<b>Total:</b> 1500.00')
    expect(html).toContain('<b>&lt;b&gt;:</b> x')
  })
})

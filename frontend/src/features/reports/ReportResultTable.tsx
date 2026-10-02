import type { ReportTable } from '@/api/types'

/**
 * Renders any report.
 *
 * Every report shares one shape -- columns, summary, rows of pre-formatted
 * strings -- so there is one table rather than five. The cells arrive already
 * rendered by the server, which is what keeps this view and the CSV export
 * showing the same numbers.
 *
 * The table scrolls inside its own container rather than widening the page. A
 * report can have eleven columns and the set is not known in advance, so the
 * card-per-row treatment the timetable uses does not transfer; what matters is
 * that the scroll is the table's and not the document's.
 */
export function ReportResultTable({ table }: { table: ReportTable }) {
  return (
    <div>
      {table.summary.length > 0 && (
        <dl className="mb-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          {table.summary.map((item) => (
            <div
              key={item.label}
              className="rounded-lg border border-ink-200 bg-ink-50 px-4 py-3"
            >
              <dt className="text-xs font-medium uppercase tracking-wide text-ink-500">
                {item.label}
              </dt>
              <dd className="mt-0.5 text-lg font-semibold text-ink-900">
                {item.value}
              </dd>
            </div>
          ))}
        </dl>
      )}

      {table.truncated && (
        <p
          className="mb-4 rounded-lg border border-warning-100 bg-warning-50 px-4 py-3 text-sm text-warning-700"
          role="status"
        >
          Showing the first {table.rows.length.toLocaleString()} of{' '}
          {table.rowCount.toLocaleString()} rows. Excel and print include only
          these; export to CSV for the full report.
        </p>
      )}

      {table.rows.length === 0 ? (
        <p className="rounded-lg border border-ink-200 bg-white px-4 py-6 text-center text-sm text-ink-500">
          This report returned no rows for those parameters.
        </p>
      ) : (
        <div className="scroll-thin overflow-x-auto rounded-xl border border-ink-200/80">
          <table className="w-full border-collapse text-sm">
            <caption className="sr-only">
              {table.title}, {table.rowCount} rows
            </caption>
            <thead>
              <tr className="bg-ink-50/80">
                {table.columns.map((column) => (
                  <th
                    key={column.header}
                    scope="col"
                    className={`whitespace-nowrap border-b border-ink-200 px-3 py-2.5 text-xs font-semibold uppercase tracking-wide text-ink-500 ${
                      column.align === 'RIGHT' ? 'text-right' : 'text-left'
                    }`}
                  >
                    {column.header}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {table.rows.map((row, rowIndex) => (
                // Reports have no natural key -- a row is a rendering, not an
                // entity, and two students can legitimately share every
                // visible value. The index is stable because the list is
                // replaced wholesale on each run rather than reordered.
                <tr key={rowIndex} className="transition-colors even:bg-ink-50/50 hover:bg-brand-50/40">
                  {row.map((cell, cellIndex) => (
                    <td
                      key={cellIndex}
                      className={`whitespace-nowrap border-b border-ink-100 px-3 py-2 text-ink-800 ${
                        table.columns[cellIndex]?.align === 'RIGHT'
                          ? 'text-right tabular-nums'
                          : 'text-left'
                      }`}
                    >
                      {cell}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}

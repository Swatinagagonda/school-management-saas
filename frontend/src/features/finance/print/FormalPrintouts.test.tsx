import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as printApi from '@/api/endpoints/print'
import type { Letterhead } from '@/api/types'
import { printableHtml } from '@/lib/tableExport'
import { LetterheadBlock, Paper, PrintShell, Signatures } from './PrintShell'

vi.mock('@/api/endpoints/print', () => ({ fetchPrintLetterhead: vi.fn(), downloadReportPdf: vi.fn() }))
vi.mock('@/api/client', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/api/client')>()),
  fetchImageDataUrl: vi.fn(() => Promise.resolve(null)),
}))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ user: { firstName: 'Meena', lastName: 'Rao' } }),
}))
// "Printed by" reads the optional sign-in since 2026-11-10 (no conditional hook in printFrame).
vi.mock('@/features/auth/authContext', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/features/auth/authContext')>()),
  useOptionalAuth: () => ({ user: { firstName: 'Meena', lastName: 'Rao' } }),
}))

const api = vi.mocked(printApi)

const SCHOOL: Letterhead = {
  name: 'Green Valley School', address: '12 MG Road', city: 'Mysuru', phone: '0821 400 400',
  email: 'office@greenvalley.example', hasLogo: false, currency: 'INR',
  affiliationNumber: '830123', udiseCode: '29200100101', watermark: true,
}

function renderShell(children = <Paper><LetterheadBlock /><Signatures labels={['Class teacher', 'Principal']} /></Paper>) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <PrintShell title="Report card" isLoading={false} error={null}>{children}</PrintShell>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  api.fetchPrintLetterhead.mockResolvedValue(SCHOOL)
})

describe('The shared letterhead of every printout', () => {
  it('shows the name, address, contact lines and the affiliation and UDISE numbers', async () => {
    renderShell()
    expect(await screen.findByText('12 MG Road, Mysuru')).toBeInTheDocument()
    // Once in the letterhead, once in the watermark.
    expect(screen.getAllByText('Green Valley School')).toHaveLength(2)
    expect(screen.getByText('0821 400 400 · office@greenvalley.example')).toBeInTheDocument()
    expect(screen.getByText('Affiliation No. 830123 · UDISE 29200100101')).toBeInTheDocument()
  })

  it('ends each sheet with "Printed on … by …" and carries the signature lines', async () => {
    renderShell()
    expect(await screen.findByTestId('printed-footer')).toHaveTextContent(/^Printed on \d{2}-\d{2}-\d{4}, .+ by Meena Rao$/)
    expect(screen.getByText('Class teacher')).toBeInTheDocument()
    expect(screen.getByText('Principal')).toBeInTheDocument()
  })

  it("draws a faint watermark, the school's name when it has no logo", async () => {
    renderShell()
    const mark = await screen.findByTestId('print-watermark')
    expect(mark).toHaveTextContent('Green Valley School')
    expect(mark).toHaveAttribute('aria-hidden', 'true')
    expect(Number(mark.style.opacity)).toBeLessThan(0.15)
  })

  it('draws no watermark when the school switched it off', async () => {
    api.fetchPrintLetterhead.mockResolvedValue({ ...SCHOOL, watermark: false })
    renderShell()
    await screen.findByText('Green Valley School')
    expect(screen.queryByTestId('print-watermark')).not.toBeInTheDocument()
  })

  it('leaves the numbers line out when neither number is set', async () => {
    api.fetchPrintLetterhead.mockResolvedValue({ ...SCHOOL, affiliationNumber: null, udiseCode: null })
    renderShell()
    await screen.findByText('12 MG Road, Mysuru')
    expect(screen.queryByText(/Affiliation No\./)).not.toBeInTheDocument()
  })
})

describe('The table printout (reports and lists)', () => {
  const request = {
    fileName: 'students', title: 'Students', columns: [{ header: 'Name', value: (r: { name: string }) => r.name }],
    rows: [{ name: 'Asha Rao' }],
  }

  it('carries the same letterhead, watermark and printed-by line', () => {
    const html = printableHtml({ ...request, letterhead: { school: SCHOOL, logo: null, printedBy: 'Meena Rao' } })
    expect(html).toContain('Green Valley School')
    expect(html).toContain('Affiliation No. 830123 · UDISE 29200100101')
    expect(html).toContain('class="wm"')
    expect(html).toMatch(/1 rows · Printed on .+ by Meena Rao/)
  })

  it('prints as before without a letterhead', () => {
    const html = printableHtml(request)
    expect(html).not.toContain('class="wm"')
    expect(html).toContain('1 rows · printed')
  })
})

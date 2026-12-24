import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as api from '@/api/endpoints/transport'
import { BusesPage } from './BusesPage'
import { ChildrenPage } from './ChildrenPage'
import { RouteEditorPage } from './RouteEditorPage'

vi.mock('@/api/endpoints/transport', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/transport')>()),
  fetchBuses: vi.fn(), addBus: vi.fn(), updateBus: vi.fn(), deleteBus: vi.fn(), fetchRoutes: vi.fn(), fetchRoute: vi.fn(),
  addRoute: vi.fn(), updateRoute: vi.fn(), deleteRoute: vi.fn(), saveStops: vi.fn(), fetchTransportStudents: vi.fn(),
  assignStop: vi.fn(), removeFromBus: vi.fn(),
}))
vi.mock('@/api/endpoints/staff', () => ({
  fetchStaff: vi.fn().mockResolvedValue({ content: [{ id: 'st1', fullName: 'Raju Kumar', designation: 'Driver' }] }),
}))
vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchCampuses: vi.fn().mockResolvedValue([]) }))
vi.mock('@/api/endpoints/academics', () => ({
  fetchSections: vi.fn().mockResolvedValue([{ id: 'sec1', name: 'A', displayName: 'Grade 5 - A', classId: 'c1', className: 'Grade 5' }]),
}))
const confirmed = vi.fn(() => Promise.resolve(true))
vi.mock('@/components/ui/ConfirmProvider', () => ({ useConfirm: () => confirmed }))
// Leaflet needs a real browser; the map is replaced by two buttons that do what a click and a drag do.
vi.mock('./StopsMap', () => ({
  StopsMap: ({ stops, onAdd, onMove }: { stops: { name: string }[]; onAdd?: (a: number, b: number) => void; onMove?: (i: number, a: number, b: number) => void }) => (
    <div>
      <p>Map with {stops.length} stops</p>
      <button type="button" onClick={() => onAdd?.(12.9716, 77.5946)}>Click the map</button>
      <button type="button" onClick={() => onMove?.(0, 12.9, 77.6)}>Drag the first pin</button>
    </div>
  ),
}))

const route = (over: Partial<api.TransportRoute> = {}): api.TransportRoute => ({
  id: 'r1', name: 'North', busId: 'b1', busNumber: 'KA 01', morningStart: '07:15:00', eveningStart: '15:30:00', active: true,
  stops: [
    { id: 's1', position: 1, name: 'Temple Road', latitude: '12.971600', longitude: '77.594600', morningTime: '07:20:00', eveningTime: null, students: 2 },
    { id: 's2', position: 2, name: 'Market Circle', latitude: '12.975000', longitude: '77.600000', morningTime: null, eveningTime: null, students: 0 },
  ],
  students: 2, version: 3, ...over,
})

function show(ui: React.ReactNode, path = '/', pattern = '/') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path={pattern} element={ui} />
          <Route path="/transport/routes" element={<p>Routes list</p>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(api.fetchBuses).mockResolvedValue([])
  vi.mocked(api.fetchRoutes).mockResolvedValue([route()])
  vi.mocked(api.fetchRoute).mockResolvedValue(route())
})

describe('BusesPage', () => {
  it('adds a bus with its driver, the compulsory fields starred and the seats checked', async () => {
    const user = userEvent.setup()
    vi.mocked(api.addBus).mockResolvedValue({ id: 'b1', busNumber: 'KA 01 AB 1234', seats: 40, active: true, routes: 0, version: 0 })
    show(<BusesPage />)
    await user.click(await screen.findByRole('button', { name: 'Add bus' }))
    const dialog = screen.getByRole('dialog')
    expect(within(dialog).getByLabelText('Bus number')).toHaveAttribute('aria-required', 'true')
    await user.type(within(dialog).getByLabelText('Bus number'), 'KA 01 AB 1234')
    await user.type(within(dialog).getByLabelText('Seats'), '0')
    expect(within(dialog).getByText('Seats must be a whole number from 1 to 120.')).toBeInTheDocument()
    expect(within(dialog).getByRole('button', { name: 'Add bus' })).toBeDisabled()
    await user.clear(within(dialog).getByLabelText('Seats'))
    await user.type(within(dialog).getByLabelText('Seats'), '40')
    await user.selectOptions(await within(dialog).findByLabelText('Driver'), 'st1')
    await user.click(within(dialog).getByRole('button', { name: 'Add bus' }))
    await waitFor(() => expect(api.addBus).toHaveBeenCalledWith(expect.objectContaining({
      busNumber: 'KA 01 AB 1234', seats: 40, driverId: 'st1', active: true,
    })))
  })
})

describe('RouteEditorPage', () => {
  it('adds a stop from the map, names it, puts it first, and saves all stops in order with the version seen', async () => {
    const user = userEvent.setup()
    vi.mocked(api.saveStops).mockResolvedValue(route({ version: 4 }))
    show(<RouteEditorPage />, '/transport/routes/r1', '/transport/routes/:id')
    expect(await screen.findByText('Map with 2 stops')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save stops' })).toBeDisabled()
    await user.click(screen.getByRole('button', { name: 'Click the map' }))
    const name = screen.getByLabelText('Name of stop 3')
    await user.clear(name)
    await user.type(name, 'Lake View')
    await user.click(screen.getByRole('button', { name: 'Move stop 3 up' }))
    await user.click(screen.getByRole('button', { name: 'Move stop 2 up' }))
    await user.click(screen.getByRole('button', { name: 'Save stops' }))
    await waitFor(() => expect(api.saveStops).toHaveBeenCalledWith('r1', [
      expect.objectContaining({ name: 'Lake View', latitude: 12.9716, longitude: 77.5946 }),
      expect.objectContaining({ id: 's1', name: 'Temple Road', morningTime: '07:20' }),
      expect.objectContaining({ id: 's2', name: 'Market Circle' }),
    ], 3))
    expect(await screen.findByText('The stops are saved.')).toBeInTheDocument()
  })

  it('a stop children use cannot be removed; two stops with one name are not saved; a conflict says reload', async () => {
    const user = userEvent.setup()
    vi.mocked(api.saveStops).mockRejectedValue(new ApiError(409, 'CONCURRENT_MODIFICATION' as never, 'changed', []))
    show(<RouteEditorPage />, '/transport/routes/r1', '/transport/routes/:id')
    expect(await screen.findByRole('button', { name: 'Remove stop 1' })).toBeDisabled()
    expect(screen.getByText('2 children use this stop.')).toBeInTheDocument()
    const second = screen.getByLabelText('Name of stop 2')
    await user.clear(second)
    await user.type(second, 'temple road')
    expect(screen.getByText('Two stops have the same name; give each its own.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save stops' })).toBeDisabled()
    await user.clear(second)
    await user.type(second, 'Market')
    await user.click(screen.getByRole('button', { name: 'Save stops' }))
    expect(await screen.findByText('Someone else changed this route. Reload to see their changes.')).toBeInTheDocument()
  })
})

describe('ChildrenPage', () => {
  it("sets a child's route and stop, and takes a child off the bus", async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchTransportStudents).mockResolvedValue([
      { studentId: 'k1', name: 'Asha Rao', admissionNumber: 'A-1' },
      { studentId: 'k2', name: 'Bala K', routeId: 'r1', routeName: 'North', stopId: 's1', stopName: 'Temple Road' },
    ])
    vi.mocked(api.assignStop).mockResolvedValue({ studentId: 'k1', name: 'Asha Rao', routeId: 'r1', stopId: 's2' })
    vi.mocked(api.removeFromBus).mockResolvedValue()
    show(<ChildrenPage />)
    expect(await screen.findByText('1 of 2 use the bus.')).toBeInTheDocument()
    expect(api.fetchTransportStudents).toHaveBeenCalledWith(undefined)
    expect(screen.getByRole('columnheader', { name: 'Class' })).toBeInTheDocument()
    await user.type(screen.getByLabelText('Search children'), 'bala')
    expect(screen.queryByText('Asha Rao')).toBeNull()
    await user.clear(screen.getByLabelText('Search children'))
    await screen.findByRole('option', { name: 'Grade 5 - A' })
    await user.selectOptions(screen.getByLabelText('Class'), 'sec1')
    await waitFor(() => expect(api.fetchTransportStudents).toHaveBeenLastCalledWith('sec1'))
    expect(screen.queryByRole('columnheader', { name: 'Class' })).toBeNull()
    expect(screen.getByLabelText('Stop for Asha Rao')).toBeDisabled()
    await user.selectOptions(screen.getByLabelText('Route for Asha Rao'), 'r1')
    await user.selectOptions(screen.getByLabelText('Stop for Asha Rao'), 's2')
    await waitFor(() => expect(api.assignStop).toHaveBeenCalledWith('k1', 'r1', 's2'))
    await user.selectOptions(screen.getByLabelText('Route for Bala K'), '')
    await waitFor(() => expect(api.removeFromBus).toHaveBeenCalledWith('k2'))
  })
})

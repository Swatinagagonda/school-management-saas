import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { useEffect, useRef } from 'react'

export interface BusMapStop { name: string; latitude: number; longitude: number; mine: boolean }

/**
 * A live bus on its route (owner, 2026-12-24, step T3), on OpenStreetMap: the route as a line, its stops as small
 * dots, the child's own stop as a larger pin, and the bus where it last was. The map fits the route once; after that
 * only the bus moves, so a parent who has zoomed in stays zoomed in.
 */
export function BusMap({ stops, bus, height = 360 }: {
  stops: BusMapStop[]
  bus: { latitude: number; longitude: number } | null
  height?: number
}) {
  const box = useRef<HTMLDivElement>(null)
  const map = useRef<L.Map | null>(null)
  const busMarker = useRef<L.Marker | null>(null)

  useEffect(() => {
    if (!box.current || map.current) return
    const m = L.map(box.current, { center: [20.59, 78.96], zoom: 5 })
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
    }).addTo(m)
    map.current = m
    return () => {
      m.remove()
      map.current = null
      busMarker.current = null
    }
  }, [])

  // The route and its stops: drawn once, and the map fitted to them.
  useEffect(() => {
    const m = map.current
    if (!m || stops.length === 0) return
    const points: L.LatLngTuple[] = stops.map((s) => [s.latitude, s.longitude])
    const layer = L.layerGroup().addTo(m)
    if (points.length > 1) L.polyline(points, { color: '#2563eb', weight: 4, opacity: 0.6 }).addTo(layer)
    stops.forEach((s) => {
      L.circleMarker([s.latitude, s.longitude], s.mine
        ? { radius: 10, color: '#fff', weight: 3, fillColor: '#16a34a', fillOpacity: 1 }
        : { radius: 5, color: '#fff', weight: 2, fillColor: '#64748b', fillOpacity: 1 })
        .bindTooltip(s.mine ? `${s.name} (your stop)` : s.name)
        .addTo(layer)
    })
    if (points.length === 1) m.setView(points[0]!, 15)
    else m.fitBounds(L.latLngBounds(points), { padding: [30, 30] })
    return () => { layer.remove() }
  }, [stops])

  // The bus: moved as new places come in.
  useEffect(() => {
    const m = map.current
    if (!m) return
    if (!bus) {
      busMarker.current?.remove()
      busMarker.current = null
      return
    }
    if (!busMarker.current) {
      busMarker.current = L.marker([bus.latitude, bus.longitude], {
        title: 'The bus',
        zIndexOffset: 1000,
        icon: L.divIcon({
          className: '',
          html: '<span style="display:flex;align-items:center;justify-content:center;width:34px;height:34px;border-radius:9999px;background:#f59e0b;border:3px solid #fff;box-shadow:0 1px 4px rgba(0,0,0,.45);font-size:18px">🚌</span>',
          iconSize: [34, 34],
          iconAnchor: [17, 17],
        }),
      }).addTo(m)
    } else {
      busMarker.current.setLatLng([bus.latitude, bus.longitude])
    }
  }, [bus])

  return <div ref={box} style={{ height }} className="z-0 w-full overflow-hidden rounded-lg border border-ink-200" role="application" aria-label="Map of the bus and its route" />
}

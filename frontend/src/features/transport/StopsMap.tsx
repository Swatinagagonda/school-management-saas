import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { useEffect, useRef } from 'react'

export interface MapStop {
  key: string
  name: string
  latitude: number
  longitude: number
}

/** The middle of India, until a route has its first stop. */
const INDIA: L.LatLngTuple = [20.59, 78.96]

/**
 * A route's stops on an OpenStreetMap map (owner, 2026-12-24, step T1): numbered pins in order joined by a line.
 * Clicking the map adds a stop there; dragging a pin moves that stop. Leaflet is used directly (no wrapper library),
 * and the pins are drawn as numbered circles, so no marker images are needed.
 */
export function StopsMap({ stops, onAdd, onMove, focus, height = 420 }: {
  stops: MapStop[]
  onAdd?: (latitude: number, longitude: number) => void
  onMove?: (index: number, latitude: number, longitude: number) => void
  /** A place to centre on (for "Use my location"). */
  focus?: { latitude: number; longitude: number; at: number } | null
  height?: number
}) {
  const box = useRef<HTMLDivElement>(null)
  const map = useRef<L.Map | null>(null)
  const layer = useRef<L.LayerGroup | null>(null)
  const handlers = useRef({ onAdd, onMove })
  const fitted = useRef(false)

  useEffect(() => {
    handlers.current = { onAdd, onMove }
  }, [onAdd, onMove])

  useEffect(() => {
    if (!box.current || map.current) return
    const m = L.map(box.current, { center: INDIA, zoom: 5 })
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
    }).addTo(m)
    m.on('click', (e: L.LeafletMouseEvent) => handlers.current.onAdd?.(round(e.latlng.lat), round(e.latlng.lng)))
    layer.current = L.layerGroup().addTo(m)
    map.current = m
    return () => {
      m.remove()
      map.current = null
    }
  }, [])

  useEffect(() => {
    const m = map.current
    const g = layer.current
    if (!m || !g) return
    g.clearLayers()
    const points: L.LatLngTuple[] = stops.map((s) => [s.latitude, s.longitude])
    if (points.length > 1) {
      L.polyline(points, { color: '#2563eb', weight: 4, opacity: 0.7 }).addTo(g)
    }
    stops.forEach((s, i) => {
      const marker = L.marker([s.latitude, s.longitude], {
        draggable: Boolean(handlers.current.onMove),
        title: `${i + 1}. ${s.name}`,
        icon: L.divIcon({
          className: '',
          html: `<span style="display:flex;align-items:center;justify-content:center;width:26px;height:26px;border-radius:9999px;background:#2563eb;color:#fff;font:600 12px system-ui;border:2px solid #fff;box-shadow:0 1px 3px rgba(0,0,0,.4)">${i + 1}</span>`,
          iconSize: [26, 26],
          iconAnchor: [13, 13],
        }),
      })
      marker.bindTooltip(escapeHtml(s.name || `Stop ${i + 1}`))
      marker.on('dragend', () => {
        const at = marker.getLatLng()
        handlers.current.onMove?.(i, round(at.lat), round(at.lng))
      })
      marker.addTo(g)
    })
    if (!fitted.current && points.length > 0) {
      fitted.current = true
      if (points.length === 1) m.setView(points[0]!, 15)
      else m.fitBounds(L.latLngBounds(points), { padding: [30, 30] })
    }
  }, [stops])

  useEffect(() => {
    if (focus && map.current) map.current.setView([focus.latitude, focus.longitude], 16)
  }, [focus])

  return <div ref={box} style={{ height }} className="z-0 w-full overflow-hidden rounded-lg border border-ink-200" role="application" aria-label="Map of the route's stops" />
}

function round(n: number): number {
  return Math.round(n * 1e6) / 1e6
}

function escapeHtml(text: string): string {
  return text.replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]!)
}

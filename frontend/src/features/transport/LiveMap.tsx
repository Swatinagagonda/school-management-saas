import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { useEffect, useRef } from 'react'

export interface LivePin { key: string; label: string; latitude: number; longitude: number; warn: boolean }

/**
 * Every running bus on one OpenStreetMap map (owner, 2026-12-24, step T5), or one trip's path for its replay: buses
 * as labelled pins (amber when a bus has a warning), and an optional path line with a moving marker. The map fits
 * what it shows the first time; after that only the pins move.
 */
export function LiveMap({ pins, path, at, height = 420 }: {
  pins: LivePin[]
  path?: [number, number][]
  /** The replay's place on the path. */
  at?: [number, number] | null
  height?: number
}) {
  const box = useRef<HTMLDivElement>(null)
  const map = useRef<L.Map | null>(null)
  const layer = useRef<L.LayerGroup | null>(null)
  const cursor = useRef<L.CircleMarker | null>(null)
  const fitted = useRef(false)

  useEffect(() => {
    if (!box.current || map.current) return
    const m = L.map(box.current, { center: [20.59, 78.96], zoom: 5 })
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
    }).addTo(m)
    layer.current = L.layerGroup().addTo(m)
    map.current = m
    return () => {
      m.remove()
      map.current = null
      cursor.current = null
    }
  }, [])

  useEffect(() => {
    const m = map.current
    const g = layer.current
    if (!m || !g) return
    g.clearLayers()
    const all: L.LatLngTuple[] = []
    if (path && path.length > 0) {
      L.polyline(path, { color: '#2563eb', weight: 4, opacity: 0.7 }).addTo(g)
      all.push(...path)
    }
    pins.forEach((p) => {
      all.push([p.latitude, p.longitude])
      L.marker([p.latitude, p.longitude], {
        title: p.label,
        icon: L.divIcon({
          className: '',
          html: `<span style="display:inline-flex;align-items:center;gap:4px;padding:3px 8px;border-radius:9999px;background:${p.warn ? '#f59e0b' : '#2563eb'};color:#fff;font:600 12px system-ui;white-space:nowrap;border:2px solid #fff;box-shadow:0 1px 3px rgba(0,0,0,.4)">🚌 ${escapeHtml(p.label)}</span>`,
          iconAnchor: [12, 12],
        }),
      }).addTo(g)
    })
    if (!fitted.current && all.length > 0) {
      fitted.current = true
      if (all.length === 1) m.setView(all[0]!, 15)
      else m.fitBounds(L.latLngBounds(all), { padding: [40, 40] })
    }
  }, [pins, path])

  useEffect(() => {
    const m = map.current
    if (!m) return
    if (!at) {
      cursor.current?.remove()
      cursor.current = null
      return
    }
    if (!cursor.current) {
      cursor.current = L.circleMarker(at, { radius: 9, color: '#fff', weight: 3, fillColor: '#f59e0b', fillOpacity: 1 }).addTo(m)
    } else {
      cursor.current.setLatLng(at)
    }
  }, [at])

  return <div ref={box} style={{ height }} className="z-0 w-full overflow-hidden rounded-lg border border-ink-200" role="application" aria-label="Map of the buses" />
}

function escapeHtml(text: string): string {
  return text.replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]!)
}

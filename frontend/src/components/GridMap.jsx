import { useEffect, useRef } from 'react'
import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import '../styles/map.css'

const CITY_CENTRE = [12.97, 77.59]
const START_ZOOM = 14

const TILE_URL = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png'
const TILE_ATTRIBUTION =
  '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'

// Lists every side of every zone, keeping a shared side only once.
function uniqueEdges(zones) {
  const edges = new Map()
  for (const { corners } of zones) {
    corners.forEach((start, i) => {
      const end = corners[(i + 1) % corners.length]
      const key = [start.join(), end.join()].sort().join('|')
      if (!edges.has(key)) edges.set(key, [start, end])
    })
  }
  return [...edges.values()]
}

// Shows the city map with an outline and label for each zone.
// React only gives Leaflet an empty <div>; Leaflet draws everything inside it.
function GridMap({ zones }) {
  const containerRef = useRef(null)

  useEffect(() => {
    const map = L.map(containerRef.current, { zoomControl: false }).setView(CITY_CENTRE, START_ZOOM)

    L.control.zoom({ position: 'bottomright' }).addTo(map)

    L.tileLayer(TILE_URL, {
      attribution: TILE_ATTRIBUTION,
      maxZoom: 19,
      className: 'map-tiles', // map.css tints these to match the theme
    }).addTo(map)

    // Each zone gets a light fill and a label.
    const areas = zones.map((zone) =>
      L.polygon(zone.corners, { className: 'zone-area', interactive: false })
        .bindTooltip(`Zone ${zone.id}`, {
          permanent: true,
          direction: 'center',
          className: 'zone-label',
        })
        .addTo(map),
    )

    // Neighbouring zones share a border. Drawing it twice would make the two
    // dash patterns overlap and look solid, so each border line is drawn once.
    for (const edge of uniqueEdges(zones)) {
      L.polyline(edge, { className: 'zone-outline', interactive: false }).addTo(map)
    }

    // The zones surround the city centre, so fitting them also centres the map there.
    if (areas.length > 0) {
      map.fitBounds(L.featureGroup(areas).getBounds(), { padding: [24, 24] })
    }

    // Runs when the component is removed, and between StrictMode's two test mounts.
    // Removing the map frees the <div> so a new map can be created in it.
    return () => map.remove()
  }, [zones])

  return <div ref={containerRef} className="grid-map" />
}

export default GridMap

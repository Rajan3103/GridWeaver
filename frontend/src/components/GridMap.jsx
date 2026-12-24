import { useEffect, useRef } from 'react'
import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { NodeMarker } from '../lib/nodeMarker.js'
import '../styles/map.css'

const CITY_CENTRE = [12.97, 77.59]
const START_ZOOM = 14
const NODE_PANE = 'nodePane'

const TILE_URL = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png'
const TILE_ATTRIBUTION =
  '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'

// True when the user has asked their device for less motion.
// The map then jumps straight to new views instead of animating.
function prefersReducedMotion() {
  return window.matchMedia('(prefers-reduced-motion: reduce)').matches
}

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

// Shows the city map, the zones, and a marker for every node.
// Clicking a marker calls onSelect with its node ID.
// React only gives Leaflet an empty <div>; Leaflet draws everything inside it.
function GridMap({ zones, nodes, selectedId, stateFilter, focusedZone, onSelect }) {
  const containerRef = useRef(null)
  const mapRef = useRef(null)
  const canvasRef = useRef(null) // one shared canvas for all node markers
  const markersRef = useRef(new Map()) // nodeId -> its marker
  const zoneAreasRef = useRef(new Map()) // zone ID -> its outline area
  const onSelectRef = useRef(onSelect)

  // Markers keep their click handler for life, so they call the latest onSelect through this ref.
  useEffect(() => {
    onSelectRef.current = onSelect
  }, [onSelect])

  // 1. Create the map once.
  useEffect(() => {
    const animate = !prefersReducedMotion()
    const map = L.map(containerRef.current, {
      zoomControl: false,
      zoomAnimation: animate,
      fadeAnimation: animate,
      markerZoomAnimation: animate,
      inertia: animate, // the map keeps gliding after a drag
    }).setView(CITY_CENTRE, START_ZOOM)
    L.control.zoom({ position: 'bottomright' }).addTo(map)
    L.tileLayer(TILE_URL, {
      attribution: TILE_ATTRIBUTION,
      maxZoom: 19,
      className: 'map-tiles', // map.css tints these to match the theme
    }).addTo(map)

    // A map layer for node markers that always sits above the zone outlines
    // (Leaflet's overlay layer is 400) and below the zone labels (650).
    map.createPane(NODE_PANE).style.zIndex = 450

    mapRef.current = map
    canvasRef.current = L.canvas({ pane: NODE_PANE, padding: 0.5 })
    const markers = markersRef.current

    // Runs when the component is removed, and between StrictMode's two test mounts.
    // The markers belong to this map, so they are forgotten along with it.
    return () => {
      markers.clear()
      map.remove()
      mapRef.current = null
    }
  }, [])

  // 2. Draw the zones: a light fill, dashed borders and a label for each.
  useEffect(() => {
    const map = mapRef.current
    const layer = L.layerGroup().addTo(map)

    const areas = zones.map((zone) =>
      L.polygon(zone.corners, { className: 'zone-area', interactive: false }).addTo(layer),
    )

    // Neighbouring zones share a border. Drawing it twice would make the two
    // dash patterns overlap and look solid, so each border line is drawn once.
    for (const edge of uniqueEdges(zones)) {
      L.polyline(edge, { className: 'zone-outline', interactive: false }).addTo(layer)
    }

    // Each label sits in the zone's top-left corner, where no nodes are placed.
    for (const zone of zones) {
      const north = Math.max(...zone.corners.map(([lat]) => lat))
      const west = Math.min(...zone.corners.map(([, lng]) => lng))
      L.tooltip({
        permanent: true,
        direction: 'right',
        offset: [2, 14],
        className: 'zone-label',
      })
        .setLatLng([north, west])
        .setContent(`Zone ${zone.id}`)
        .addTo(layer)
    }

    zoneAreasRef.current = new Map(zones.map((zone, i) => [zone.id, areas[i]]))

    return () => layer.remove()
  }, [zones])

  // 2b. Fit the map to the focused zone, or to all zones for the whole city.
  //     The zones surround the city centre, so fitting all of them centres the map there.
  useEffect(() => {
    const map = mapRef.current
    const areas = zoneAreasRef.current
    const focused = areas.get(focusedZone)
    const bounds = focused ? focused.getBounds() : L.featureGroup([...areas.values()]).getBounds()
    if (bounds.isValid()) {
      map.fitBounds(bounds, { padding: [24, 24], animate: !prefersReducedMotion() })
    }
  }, [zones, focusedZone])

  // 3. Keep one marker per node. Existing markers are updated, never rebuilt,
  //    so live updates only redraw what changed.
  useEffect(() => {
    const map = mapRef.current
    const markers = markersRef.current
    const current = new Set()

    for (const node of nodes) {
      current.add(node.nodeId)
      const marker = markers.get(node.nodeId)
      if (marker) {
        marker.setNode(node)
      } else {
        const newMarker = new NodeMarker(node, { renderer: canvasRef.current })
        newMarker.on('click', () => onSelectRef.current(newMarker.getNode().nodeId))
        markers.set(node.nodeId, newMarker.addTo(map))
      }
    }

    // Remove markers for nodes that are no longer in the list.
    for (const [nodeId, marker] of markers) {
      if (!current.has(nodeId)) {
        marker.remove()
        markers.delete(nodeId)
      }
    }
  }, [nodes])

  // 4. Show which node is selected, and dim nodes outside the chosen state or zone.
  useEffect(() => {
    for (const [nodeId, marker] of markersRef.current) {
      const node = marker.getNode()
      const selected = nodeId === selectedId
      const outsideState = stateFilter !== null && node.state !== stateFilter
      const outsideZone = focusedZone !== null && node.zone !== focusedZone
      marker.setDisplay({ selected, dimmed: (outsideState || outsideZone) && !selected })
    }
    markersRef.current.get(selectedId)?.bringToFront()
  }, [nodes, selectedId, stateFilter, focusedZone])

  // 5. Move the map to the selected node if it is out of view, for example after a search.
  useEffect(() => {
    const marker = markersRef.current.get(selectedId)
    if (!marker) return
    const map = mapRef.current
    if (!map.getBounds().pad(-0.1).contains(marker.getLatLng())) {
      map.panTo(marker.getLatLng(), { animate: !prefersReducedMotion() })
    }
  }, [selectedId])

  return <div ref={containerRef} className="grid-map" />
}

export default GridMap

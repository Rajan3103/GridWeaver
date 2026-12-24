import { useEffect, useRef, useState } from 'react'
import * as maplibregl from 'maplibre-gl'
import 'maplibre-gl/dist/maplibre-gl.css'
// MapLibre prepares map data in a background worker script.
// Vite copies that script into the build and gives us its address.
import workerUrl from 'maplibre-gl/dist/maplibre-gl-worker.mjs?url'
import { SELECTED_PREFIX, drawIcon, iconName } from '../lib/markerIcons.js'
import { BASE_LAYERS, DEFAULT_VIEW, MAP_VIEWS, createBaseStyle, layersForView } from '../lib/mapViews.js'
import '../styles/map.css'

maplibregl.setWorkerUrl(workerUrl)

const CITY_CENTRE = [77.59, 12.97] // [longitude, latitude], the order MapLibre uses
const START_ZOOM = 14
// Below this zoom the city is too small to show single nodes,
// so one dot marks the whole grid instead.
const NODE_MIN_ZOOM = 10
// Searching from further out than this flies in to the node.
const CLOSE_ZOOM = 12
// Space kept around the zones when fitting them in view. The top leaves room for the view buttons.
const FIT_PADDING = { top: 64, right: 24, bottom: 24, left: 24 }
// A selected node closer than this to the map's edge (as a share of its size) is brought into view.
const EDGE_MARGIN = 0.1

const NODE_LAYERS = ['nodes', 'nodes-selected']

// Our zones store corners as [lat, lng]; map data needs [lng, lat].
const toLngLat = ([lat, lng]) => [lng, lat]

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

function featureCollection(features) {
  return { type: 'FeatureCollection', features }
}

function nodeFeature(node) {
  return {
    type: 'Feature',
    geometry: { type: 'Point', coordinates: [node.lng, node.lat] },
    properties: { nodeId: node.nodeId, icon: iconName(node) },
  }
}

// The area that holds the given zones.
function zoneBounds(zones) {
  const bounds = new maplibregl.LngLatBounds()
  for (const zone of zones) zone.corners.forEach((corner) => bounds.extend(toLngLat(corner)))
  return bounds
}

// Adds the empty zone and node layers on top of the background map.
// The effects below fill them with data.
function addGridLayers(map) {
  const empty = featureCollection([])
  map.addSource('zones', { type: 'geojson', data: empty })
  map.addSource('zone-edges', { type: 'geojson', data: empty })
  map.addSource('city', { type: 'geojson', data: empty })
  // promoteId lets us update and style each node by its nodeId.
  map.addSource('nodes', { type: 'geojson', data: empty, promoteId: 'nodeId' })

  const peacock = '#0B3A42'
  map.addLayer({
    id: 'zone-fill',
    type: 'fill',
    source: 'zones',
    minzoom: NODE_MIN_ZOOM,
    paint: { 'fill-color': peacock, 'fill-opacity': 0.04 },
  })
  // A pale line under each border, so the dashes still show on dark satellite photos.
  map.addLayer({
    id: 'zone-edge-casing',
    type: 'line',
    source: 'zone-edges',
    minzoom: NODE_MIN_ZOOM,
    paint: { 'line-color': '#F3F8F6', 'line-width': 5, 'line-opacity': 0.55 },
  })
  map.addLayer({
    id: 'zone-edge',
    type: 'line',
    source: 'zone-edges',
    minzoom: NODE_MIN_ZOOM,
    // Dash lengths are in line widths: 8px dashes and 6px gaps at 2.5px wide.
    paint: { 'line-color': peacock, 'line-width': 2.5, 'line-dasharray': [3.2, 2.4] },
  })
  map.addLayer({
    id: 'city',
    type: 'circle',
    source: 'city',
    maxzoom: NODE_MIN_ZOOM,
    paint: {
      'circle-radius': 7,
      'circle-color': '#F0AE1B',
      'circle-stroke-color': peacock,
      'circle-stroke-width': 2,
    },
  })

  const nodeLayout = {
    'icon-allow-overlap': true, // every node is always drawn, even when crowded
    'icon-ignore-placement': true,
  }
  map.addLayer({
    id: 'nodes',
    type: 'symbol',
    source: 'nodes',
    minzoom: NODE_MIN_ZOOM,
    layout: { ...nodeLayout, 'icon-image': ['get', 'icon'] },
    // Nodes outside the chosen state or zone are drawn faintly.
    paint: { 'icon-opacity': ['case', ['boolean', ['feature-state', 'dimmed'], false], 0.2, 1] },
  })
  // The selected node gets its own layer, so it is drawn larger and above all others.
  map.addLayer({
    id: 'nodes-selected',
    type: 'symbol',
    source: 'nodes',
    minzoom: NODE_MIN_ZOOM,
    filter: ['==', ['get', 'nodeId'], ''],
    layout: { ...nodeLayout, 'icon-image': ['concat', SELECTED_PREFIX, ['get', 'icon']] },
  })
}

// Shows the city on a globe, the zones, and a marker for every node.
// Clicking a marker calls onSelect with its node ID.
// React only gives MapLibre an empty <div>; MapLibre draws everything inside it with WebGL.
function GridMap({ zones, nodes, selectedId, stateFilter, focusedZone, onSelect }) {
  const containerRef = useRef(null)
  const mapRef = useRef(null)
  const shownRef = useRef(new Map()) // nodeId -> the node data the map is showing
  const dimmedRef = useRef(new Map()) // nodeId -> whether it is drawn faintly
  const firstFitRef = useRef(true)
  const onSelectRef = useRef(onSelect)
  const [mapReady, setMapReady] = useState(false)
  const [view, setView] = useState(DEFAULT_VIEW)
  const startViewRef = useRef(view)

  // Map click handlers stay for life, so they call the latest onSelect through this ref.
  useEffect(() => {
    onSelectRef.current = onSelect
  }, [onSelect])

  // 1. Create the map once.
  useEffect(() => {
    const container = containerRef.current
    const map = new maplibregl.Map({
      container,
      style: createBaseStyle(startViewRef.current),
      center: CITY_CENTRE,
      zoom: START_ZOOM,
      // MapLibre already follows the device's reduced-motion setting for camera moves.
    })
    map.addControl(new maplibregl.NavigationControl({ visualizePitch: true }), 'bottom-right')

    // Node pictures are drawn the first time the map needs each one.
    map.setMissingStyleImageResolver((id) => {
      if (map.hasImage(id)) return
      const icon = drawIcon(id, Math.max(2, window.devicePixelRatio || 1))
      if (icon) map.addImage(id, icon.image, { pixelRatio: icon.pixelRatio })
    })

    map.on('load', () => {
      addGridLayers(map)
      setMapReady(true)
    })

    const handleNodeClick = (event) => {
      const nodeId = event.features?.[0]?.properties.nodeId
      if (nodeId) onSelectRef.current(nodeId)
    }
    const showPointer = () => (map.getCanvas().style.cursor = 'pointer')
    const hidePointer = () => (map.getCanvas().style.cursor = '')
    for (const layer of [...NODE_LAYERS, 'city']) {
      map.on('mouseenter', layer, showPointer)
      map.on('mouseleave', layer, hidePointer)
    }
    map.on('click', NODE_LAYERS, handleNodeClick)

    // Zone labels are only useful close up; far out they would pile on top of each other.
    const updateDistanceClass = () =>
      container.classList.toggle('is-far', map.getZoom() < NODE_MIN_ZOOM)
    map.on('zoom', updateDistanceClass)
    updateDistanceClass()

    mapRef.current = map
    const shown = shownRef.current
    const dimmed = dimmedRef.current

    // Runs when the component is removed, and between StrictMode's two test mounts.
    // Everything the map was showing goes with it.
    return () => {
      shown.clear()
      dimmed.clear()
      firstFitRef.current = true
      map.remove()
      mapRef.current = null
      setMapReady(false)
    }
  }, [])

  // Switch the background map by showing only the chosen view's tile layers.
  useEffect(() => {
    if (!mapReady) return
    const map = mapRef.current
    const visible = new Set(layersForView(view))
    for (const id of BASE_LAYERS) {
      map.setLayoutProperty(id, 'visibility', visible.has(id) ? 'visible' : 'none')
    }
  }, [view, mapReady])

  // 2. Draw the zones: a light fill, dashed borders and a label for each.
  useEffect(() => {
    if (!mapReady) return
    const map = mapRef.current

    map.getSource('zones').setData(
      featureCollection(
        zones.map((zone) => ({
          type: 'Feature',
          geometry: { type: 'Polygon', coordinates: [[...zone.corners, zone.corners[0]].map(toLngLat)] },
          properties: { zoneId: zone.id },
        })),
      ),
    )

    // Neighbouring zones share a border. Drawing it twice would make the two
    // dash patterns overlap and look solid, so each border line is drawn once.
    map.getSource('zone-edges').setData(
      featureCollection(
        uniqueEdges(zones).map((edge) => ({
          type: 'Feature',
          geometry: { type: 'LineString', coordinates: edge.map(toLngLat) },
          properties: {},
        })),
      ),
    )

    // One dot for the whole grid, seen when zoomed out to the globe. Clicking it flies back in.
    const bounds = zoneBounds(zones)
    map.getSource('city').setData(
      featureCollection(
        bounds.isEmpty()
          ? []
          : [{ type: 'Feature', geometry: { type: 'Point', coordinates: bounds.getCenter().toArray() }, properties: {} }],
      ),
    )
    const flyToCity = () => map.fitBounds(bounds, { padding: FIT_PADDING })
    map.on('click', 'city', flyToCity)

    // Each label sits in the zone's top-left corner, where no nodes are placed.
    // They are HTML so they use the theme fonts. Screen readers skip them:
    // the zone strips in the header already name every zone.
    const labels = zones.map((zone) => {
      const north = Math.max(...zone.corners.map(([lat]) => lat))
      const west = Math.min(...zone.corners.map(([, lng]) => lng))
      const element = document.createElement('div')
      element.className = 'zone-label'
      element.textContent = `Zone ${zone.id}`
      element.setAttribute('aria-hidden', 'true')
      return new maplibregl.Marker({ element, anchor: 'top-left', offset: [4, 4] })
        .setLngLat([west, north])
        .addTo(map)
    })

    return () => {
      map.off('click', 'city', flyToCity)
      labels.forEach((label) => label.remove())
    }
  }, [zones, mapReady])

  // 2b. Fit the map to the focused zone, or to all zones for the whole city.
  useEffect(() => {
    if (!mapReady) return
    const focused = zones.find((zone) => zone.id === focusedZone)
    const bounds = zoneBounds(focused ? [focused] : zones)
    if (bounds.isEmpty()) return
    // The first fit happens as the map opens, so it jumps rather than glides.
    mapRef.current.fitBounds(bounds, { padding: FIT_PADDING, animate: !firstFitRef.current })
    firstFitRef.current = false
  }, [zones, focusedZone, mapReady])

  // 3. Keep the map's node data in step with the list. Only nodes that changed are sent,
  //    so live updates stay quick.
  useEffect(() => {
    if (!mapReady) return
    const source = mapRef.current.getSource('nodes')
    const shown = shownRef.current

    if (shown.size === 0) {
      source.setData(featureCollection(nodes.map(nodeFeature)))
      for (const node of nodes) shown.set(node.nodeId, node)
      return
    }

    const add = []
    const update = []
    const current = new Set()
    for (const node of nodes) {
      current.add(node.nodeId)
      const previous = shown.get(node.nodeId)
      if (!previous) {
        add.push(nodeFeature(node))
      } else if (previous !== node) {
        const change = {
          id: node.nodeId,
          addOrUpdateProperties: [{ key: 'icon', value: iconName(node) }],
        }
        if (previous.lat !== node.lat || previous.lng !== node.lng) {
          change.newGeometry = { type: 'Point', coordinates: [node.lng, node.lat] }
        }
        update.push(change)
      }
      shown.set(node.nodeId, node)
    }
    const remove = [...shown.keys()].filter((nodeId) => !current.has(nodeId))
    remove.forEach((nodeId) => shown.delete(nodeId))

    if (add.length || update.length || remove.length) source.updateData({ add, update, remove })
  }, [nodes, mapReady])

  // 4. Show which node is selected, and dim nodes outside the chosen state or zone.
  useEffect(() => {
    if (!mapReady) return
    const map = mapRef.current
    const dimmedNodes = dimmedRef.current

    for (const node of nodes) {
      const selected = node.nodeId === selectedId
      const outsideState = stateFilter !== null && node.state !== stateFilter
      const outsideZone = focusedZone !== null && node.zone !== focusedZone
      const dimmed = (outsideState || outsideZone) && !selected
      if (dimmedNodes.get(node.nodeId) !== dimmed) {
        map.setFeatureState({ source: 'nodes', id: node.nodeId }, { dimmed })
        dimmedNodes.set(node.nodeId, dimmed)
      }
    }

    // The selected node moves from the normal layer to the highlighted one.
    const id = selectedId ?? ''
    map.setFilter('nodes', ['!=', ['get', 'nodeId'], id])
    map.setFilter('nodes-selected', ['==', ['get', 'nodeId'], id])
  }, [nodes, selectedId, stateFilter, focusedZone, mapReady])

  // 5. Move the map to the selected node if it is out of view, for example after a search.
  useEffect(() => {
    if (!mapReady) return
    const node = shownRef.current.get(selectedId)
    if (!node) return
    const map = mapRef.current
    const lngLat = [node.lng, node.lat]

    // From the globe, fly down to the node.
    if (map.getZoom() < CLOSE_ZOOM) {
      map.flyTo({ center: lngLat, zoom: START_ZOOM + 1 })
      return
    }
    const { x, y } = map.project(lngLat)
    const { clientWidth: width, clientHeight: height } = map.getContainer()
    const inView =
      x > width * EDGE_MARGIN &&
      x < width * (1 - EDGE_MARGIN) &&
      y > height * EDGE_MARGIN &&
      y < height * (1 - EDGE_MARGIN)
    if (!inView) map.panTo(lngLat)
  }, [selectedId, mapReady])

  return (
    <div className="map-shell">
      {/* The view buttons come first so keyboard users reach them before the map. */}
      <div className="map-views" role="group" aria-label="Map view">
        {MAP_VIEWS.map((option) => (
          <button
            key={option.id}
            type="button"
            className="map-view-button"
            aria-pressed={view === option.id}
            onClick={() => setView(option.id)}
          >
            {option.label}
          </button>
        ))}
      </div>
      <div ref={containerRef} className="grid-map" />
    </div>
  )
}

export default GridMap

// The background maps the user can switch between, and the starting map style.
// Every view is a set of image tiles from a free public tile server.
// All views are loaded into the style once; switching a view only shows or hides layers.

const OSM_ATTRIBUTION =
  '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
const ESRI_ATTRIBUTION =
  'Imagery &copy; <a href="https://www.esri.com/">Esri</a>, Maxar, Earthstar Geographics and the GIS User Community'
const ESRI_LABELS_ATTRIBUTION = 'Labels &copy; <a href="https://www.esri.com/">Esri</a>'
const TOPO_ATTRIBUTION =
  `${OSM_ATTRIBUTION}, SRTM | Style &copy; <a href="https://opentopomap.org/">OpenTopoMap</a> (CC-BY-SA)`

const ESRI = 'https://server.arcgisonline.com/ArcGIS/rest/services'

const SOURCES = {
  street: {
    type: 'raster',
    tiles: ['https://tile.openstreetmap.org/{z}/{x}/{y}.png'],
    tileSize: 256,
    maxzoom: 19,
    attribution: OSM_ATTRIBUTION,
  },
  satellite: {
    type: 'raster',
    tiles: [`${ESRI}/World_Imagery/MapServer/tile/{z}/{y}/{x}`],
    tileSize: 256,
    maxzoom: 19,
    attribution: ESRI_ATTRIBUTION,
  },
  roads: {
    type: 'raster',
    tiles: [`${ESRI}/Reference/World_Transportation/MapServer/tile/{z}/{y}/{x}`],
    tileSize: 256,
    maxzoom: 19,
    attribution: ESRI_LABELS_ATTRIBUTION,
  },
  places: {
    type: 'raster',
    tiles: [`${ESRI}/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}`],
    tileSize: 256,
    maxzoom: 19,
    attribution: ESRI_LABELS_ATTRIBUTION,
  },
  terrain: {
    type: 'raster',
    tiles: ['a', 'b', 'c'].map((s) => `https://${s}.tile.opentopomap.org/{z}/{x}/{y}.png`),
    tileSize: 256,
    maxzoom: 17, // the map stretches these tiles when zoomed in further
    attribution: TOPO_ATTRIBUTION,
  },
}

// The order here is the order the buttons appear in.
export const MAP_VIEWS = [
  { id: 'street', label: 'Street', layers: ['street'] },
  { id: 'satellite', label: 'Satellite', layers: ['satellite'] },
  { id: 'hybrid', label: 'Satellite + labels', layers: ['satellite', 'roads', 'places'] },
  { id: 'terrain', label: 'Terrain', layers: ['terrain'] },
]

export const DEFAULT_VIEW = 'street'

// Every tile layer, bottom to top.
export const BASE_LAYERS = Object.keys(SOURCES)

// Which tile layers to show for a view.
export function layersForView(viewId) {
  return MAP_VIEWS.find((view) => view.id === viewId)?.layers ?? []
}

// The starting style: the tile layers, the globe shape and the glow around it.
// GridMap adds the zone and node layers on top once the style has loaded.
export function createBaseStyle(viewId = DEFAULT_VIEW) {
  const visible = new Set(layersForView(viewId))
  return {
    version: 8,
    projection: { type: 'globe' }, // a round Earth when zoomed out, flat when zoomed in
    sky: {
      // A soft blue glow around the globe that fades away as you zoom in to the city.
      'atmosphere-blend': ['interpolate', ['linear'], ['zoom'], 0, 1, 5, 1, 7, 0],
    },
    sources: SOURCES,
    layers: [
      // Fills the globe while tiles load.
      { id: 'background', type: 'background', paint: { 'background-color': '#DBE7E4' } },
      ...BASE_LAYERS.map((id) => ({
        id,
        type: 'raster',
        source: id,
        layout: { visibility: visible.has(id) ? 'visible' : 'none' },
        // Softens the street map so the coloured nodes stand out; other views keep real colours.
        paint:
          id === 'street'
            ? { 'raster-saturation': -0.7, 'raster-contrast': -0.1, 'raster-brightness-min': 0.06 }
            : {},
      })),
    ],
  }
}

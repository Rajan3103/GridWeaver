// Sample city used until the backend is connected in Week 2.

const SOLAR_PER_ZONE = 40
const BATTERIES_PER_ZONE = 20
const SEED = 2026
const TIMESTAMP = '2026-12-19T12:00:00Z'

// Keeps nodes slightly inside their zone, away from the border (in degrees).
const EDGE_MARGIN = 0.001

// Four rectangles that meet at 12.97, 77.59.
// Corners are [lat, lng], in order around the zone, as Leaflet expects.
export const ZONES = [
  {
    id: 'A', // north-west, 88% load
    corners: [[12.99, 77.57], [12.99, 77.59], [12.97, 77.59], [12.97, 77.57]],
    capacityKw: 300,
    demandKw: 264,
  },
  {
    id: 'B', // north-east, 62% load
    corners: [[12.99, 77.59], [12.99, 77.61], [12.97, 77.61], [12.97, 77.59]],
    capacityKw: 300,
    demandKw: 186,
  },
  {
    id: 'C', // south-west, 45% load
    corners: [[12.97, 77.57], [12.97, 77.59], [12.95, 77.59], [12.95, 77.57]],
    capacityKw: 300,
    demandKw: 135,
  },
  {
    id: 'D', // south-east, 72% load
    corners: [[12.97, 77.59], [12.97, 77.61], [12.95, 77.61], [12.95, 77.59]],
    capacityKw: 300,
    demandKw: 216,
  },
]

// Seeded random numbers (the "mulberry32" method): the same seed always
// gives the same numbers, so the city never changes between page loads.
function createRandom(seed) {
  let a = seed
  return () => {
    a = (a + 0x6d2b79f5) | 0
    let t = Math.imul(a ^ (a >>> 15), a | 1)
    t = (t + Math.imul(t ^ (t >>> 7), t | 61)) ^ t
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

// A random number between min and max, rounded to the given decimal places.
function between(random, min, max, decimals) {
  return Number((min + random() * (max - min)).toFixed(decimals))
}

function positionInside(zone, random) {
  const lats = zone.corners.map(([lat]) => lat)
  const lngs = zone.corners.map(([, lng]) => lng)
  return {
    lat: between(random, Math.min(...lats) + EDGE_MARGIN, Math.max(...lats) - EDGE_MARGIN, 5),
    lng: between(random, Math.min(...lngs) + EDGE_MARGIN, Math.max(...lngs) - EDGE_MARGIN, 5),
  }
}

function pickBatteryState(random) {
  const roll = random()
  if (roll < 0.4) return 'CHARGING'
  if (roll < 0.7) return 'DISCHARGING'
  if (roll < 0.95) return 'IDLE'
  return 'FAULT'
}

// Positive power feeds the grid, negative power draws from it.
function pickPowerKw(state, random) {
  switch (state) {
    case 'GENERATING':
      return between(random, 1, 5, 1)
    case 'DISCHARGING':
      return between(random, 0.5, 5, 1)
    case 'CHARGING':
      return -between(random, 0.5, 5, 1)
    default:
      return 0 // IDLE and FAULT
  }
}

function createNode(type, number, zone, random) {
  const isSolar = type === 'SOLAR'
  const solarState = () => (random() < 0.05 ? 'FAULT' : 'GENERATING')
  const state = isSolar ? solarState() : pickBatteryState(random)
  return {
    nodeId: `${isSolar ? 'SOL' : 'BAT'}-${String(number).padStart(5, '0')}`,
    type,
    zone: zone.id,
    ...positionInside(zone, random),
    powerKw: pickPowerKw(state, random),
    chargePct: isSolar ? null : between(random, 15, 95, 0),
    state,
    timestamp: TIMESTAMP,
  }
}

// Builds all 240 nodes: 40 solar panels and 20 batteries in each zone.
export function createMockNodes() {
  const random = createRandom(SEED)
  const nodes = []
  let solarNumber = 0
  let batteryNumber = 0
  for (const zone of ZONES) {
    for (let i = 0; i < SOLAR_PER_ZONE; i++) {
      nodes.push(createNode('SOLAR', ++solarNumber, zone, random))
    }
    for (let i = 0; i < BATTERIES_PER_ZONE; i++) {
      nodes.push(createNode('BATTERY', ++batteryNumber, zone, random))
    }
  }
  return nodes
}

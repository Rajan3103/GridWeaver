import { STATES } from './states.js'

// Checks messages from the backend before the app uses them.
// Anything that is not valid JSON, has an unknown type, or has a node in an
// unknown state is ignored and counted, so one bad message never breaks the page.
//
// The two message types:
//   {"type":"NODE_UPDATES","nodes":[ ...node messages... ]}
//   {"type":"ZONE_LOADS","zones":[{"id":"A","capacityKw":420,"demandKw":361}]}

const NODE_TYPES = ['SOLAR', 'BATTERY']

const isObject = (value) => typeof value === 'object' && value !== null && !Array.isArray(value)
const isNumber = (value) => typeof value === 'number' && Number.isFinite(value)
const isText = (value) => typeof value === 'string' && value.trim() !== ''

// Returns a clean copy of one node message, or null if it breaks the format.
export function readNode(data) {
  if (!isObject(data)) return null
  const { nodeId, type, zone, lat, lng, powerKw, chargePct, state, timestamp } = data
  if (!isText(nodeId) || !isText(zone) || !isText(timestamp)) return null
  if (!NODE_TYPES.includes(type)) return null
  // The state must exist and suit the type: solar panels cannot be CHARGING, for example.
  if (!Object.hasOwn(STATES, state) || !STATES[state].types.includes(type)) return null
  if (!isNumber(lat) || !isNumber(lng) || Math.abs(lat) > 90 || Math.abs(lng) > 180) return null
  if (!isNumber(powerKw) || Number.isNaN(Date.parse(timestamp))) return null

  let charge = null // solar panels have no charge
  if (type === 'BATTERY') {
    if (!isNumber(chargePct) || chargePct < 0 || chargePct > 100) return null
    charge = chargePct
  }
  return { nodeId, type, zone, lat, lng, powerKw, chargePct: charge, state, timestamp }
}

// Returns a clean copy of one zone load, or null if it breaks the format.
export function readZoneLoad(data) {
  if (!isObject(data)) return null
  const { id, capacityKw, demandKw } = data
  if (!isText(id) || !isNumber(capacityKw) || !isNumber(demandKw)) return null
  if (capacityKw < 0 || demandKw < 0) return null
  return { id, capacityKw, demandKw }
}

// Reads one WebSocket message.
// Good message: { ok: true, type, items, ignored } where items are the clean nodes
//   or zone loads, and ignored counts the items inside that were left out.
// Bad message: { ok: false, reason } and nothing in it is used.
export function parseGridMessage(text) {
  if (typeof text !== 'string') return { ok: false, reason: 'not text' }

  let data
  try {
    data = JSON.parse(text)
  } catch {
    return { ok: false, reason: 'not valid JSON' }
  }
  if (!isObject(data)) return { ok: false, reason: 'not an object' }

  const read = { NODE_UPDATES: ['nodes', readNode], ZONE_LOADS: ['zones', readZoneLoad] }[data.type]
  if (!read) return { ok: false, reason: 'unknown type' }

  const [field, readItem] = read
  if (!Array.isArray(data[field])) return { ok: false, reason: `missing ${field} list` }

  const items = data[field].map(readItem).filter(Boolean)
  return { ok: true, type: data.type, items, ignored: data[field].length - items.length }
}

// Fake live data, used when no backend address is set in VITE_WS_URL.
// Each call changes a few random nodes a little and returns them in the same
// NODE_UPDATES message the backend sends, so the app treats both the same way.

const BATTERY_STATES = ['CHARGING', 'DISCHARGING', 'IDLE']

// Chances per update, between 0 and 1.
const SOLAR_FAULT_CHANCE = 0.03
const BATTERY_FAULT_CHANCE = 0.02
const BATTERY_SWITCH_CHANCE = 0.1
const REPAIR_CHANCE = 0.3

const round1 = (value) => Math.round(value * 10) / 10
const clamp = (value, min, max) => Math.min(Math.max(value, min), max)

// Positive power feeds the grid, negative power draws from it.
function powerFor(state, random) {
  const amount = round1(0.5 + random() * 4.5)
  if (state === 'GENERATING' || state === 'DISCHARGING') return amount
  if (state === 'CHARGING') return -amount
  return 0 // IDLE and FAULT
}

function nextSolar(node, random) {
  if (node.state === 'FAULT') {
    return random() < REPAIR_CHANCE
      ? { state: 'GENERATING', powerKw: powerFor('GENERATING', random) }
      : { state: 'FAULT', powerKw: 0 }
  }
  if (random() < SOLAR_FAULT_CHANCE) return { state: 'FAULT', powerKw: 0 }
  // Sunlight changes a little: up to 0.5 kW up or down.
  return { state: 'GENERATING', powerKw: round1(clamp(node.powerKw + (random() - 0.5), 0.5, 5)) }
}

function nextBattery(node, random) {
  let state = node.state
  if (state === 'FAULT') {
    if (random() >= REPAIR_CHANCE) return { state, powerKw: 0, chargePct: node.chargePct }
    state = 'IDLE'
  } else if (random() < BATTERY_FAULT_CHANCE) {
    return { state: 'FAULT', powerKw: 0, chargePct: node.chargePct }
  } else if (random() < BATTERY_SWITCH_CHANCE) {
    state = BATTERY_STATES[Math.floor(random() * BATTERY_STATES.length)]
  }

  // Charging fills the battery by 1 to 3 points, discharging empties it.
  const step = 1 + Math.floor(random() * 3)
  let chargePct = node.chargePct ?? 0
  if (state === 'CHARGING') chargePct = Math.min(100, chargePct + step)
  if (state === 'DISCHARGING') chargePct = Math.max(0, chargePct - step)
  // A full battery stops charging and an empty one stops discharging.
  if ((state === 'CHARGING' && chargePct === 100) || (state === 'DISCHARGING' && chargePct === 0)) {
    state = 'IDLE'
  }
  return { state, powerKw: powerFor(state, random), chargePct }
}

// Picks `count` different nodes at random.
function pickNodes(nodes, count, random) {
  const pool = [...nodes]
  const picked = []
  while (picked.length < count && pool.length > 0) {
    const index = Math.floor(random() * pool.length)
    picked.push(pool[index])
    pool[index] = pool[pool.length - 1]
    pool.pop()
  }
  return picked
}

// Returns {"type":"NODE_UPDATES","nodes":[...]} with `count` changed nodes.
export function createSampleUpdate(nodes, { count = 20, random = Math.random, now = new Date() } = {}) {
  const timestamp = now.toISOString()
  return {
    type: 'NODE_UPDATES',
    nodes: pickNodes(nodes, count, random).map((node) => ({
      ...node,
      ...(node.type === 'SOLAR' ? nextSolar(node, random) : nextBattery(node, random)),
      timestamp,
    })),
  }
}

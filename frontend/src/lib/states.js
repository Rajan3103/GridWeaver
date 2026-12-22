// Every node state, with its label and colour.
// This is the only JavaScript file where state colours are written.
// The same colours are in src/styles/theme.css for use in CSS.
// `types` lists which kinds of node can be in that state.
export const STATES = {
  GENERATING: { label: 'Generating', color: '#F0AE1B', types: ['SOLAR'] },
  CHARGING: { label: 'Charging', color: '#35A877', types: ['BATTERY'] },
  DISCHARGING: { label: 'Discharging', color: '#E0437F', types: ['BATTERY'] },
  IDLE: { label: 'Idle', color: '#9DB3B5', types: ['BATTERY'] },
  FAULT: { label: 'Fault', color: '#7A1F1F', types: ['SOLAR', 'BATTERY'] },
}

// Counts the nodes in each state. States with no nodes are included as 0.
export function countByState(nodes) {
  const counts = Object.fromEntries(Object.keys(STATES).map((state) => [state, 0]))
  for (const node of nodes) {
    if (Object.hasOwn(counts, node.state)) counts[node.state] += 1
  }
  return counts
}

// Total demand as a percentage of total capacity, rounded to a whole number.
export function loadPct(zones) {
  const demand = zones.reduce((sum, zone) => sum + zone.demandKw, 0)
  const capacity = zones.reduce((sum, zone) => sum + zone.capacityKw, 0)
  return capacity === 0 ? 0 : Math.round((demand / capacity) * 100)
}

// Describes power in words: positive feeds the grid, negative draws from it.
export function describePower(kw) {
  const amount = Math.abs(kw).toFixed(1)
  if (amount === '0.0') return 'No power flow'
  return kw > 0 ? `${amount} kW into the grid` : `${amount} kW from the grid`
}

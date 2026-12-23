import { countByState, STATES } from './states.js'

const STATE_ORDER = Object.keys(STATES)

// One thread per node, grouped by state in the same order as the state list,
// so the width of each colour shows that state's share of the zone.
export function threadStates(nodes) {
  return nodes
    .map((node) => node.state)
    .filter((state) => Object.hasOwn(STATES, state))
    .sort((a, b) => STATE_ORDER.indexOf(a) - STATE_ORDER.indexOf(b))
}

// "38 generating, 10 charging, 5 discharging, 5 idle, 2 fault"
// States with no nodes are left out.
export function describeStateCounts(nodes) {
  const counts = countByState(nodes)
  const parts = STATE_ORDER.filter((state) => counts[state] > 0).map(
    (state) => `${counts[state]} ${STATES[state].label.toLowerCase()}`,
  )
  return parts.length > 0 ? parts.join(', ') : 'no nodes'
}

// Cross threads are about this many screen pixels tall.
const CROSS_THREAD_HEIGHT = 5

// Draws a strip of woven cloth on a canvas.
// width and height are in canvas pixels; pixelRatio is canvas pixels per screen pixel.
export function drawWeave(ctx, states, { width, height, pixelRatio, crossColor }) {
  ctx.clearRect(0, 0, width, height)
  const count = states.length
  if (count === 0) return

  // Upright threads: one per node, edges rounded to whole pixels so they stay sharp.
  const edges = states.map((_, i) => Math.round((i * width) / count))
  edges.push(width)
  states.forEach((state, i) => {
    ctx.fillStyle = STATES[state].color
    ctx.fillRect(edges[i], 0, edges[i + 1] - edges[i], height)
  })

  // Cross threads: each row passes over every second upright thread, and the
  // next row is shifted by one, which gives the over-and-under woven pattern.
  const rows = Math.max(3, Math.round(height / (CROSS_THREAD_HEIGHT * pixelRatio)))
  const rowEdges = Array.from({ length: rows + 1 }, (_, j) => Math.round((j * height) / rows))
  const gap = Math.max(1, Math.round((rowEdges[1] - rowEdges[0]) * 0.25))
  ctx.fillStyle = crossColor
  ctx.globalAlpha = 0.55
  for (let row = 0; row < rows; row++) {
    for (let i = row % 2; i < count; i += 2) {
      const top = rowEdges[row] + gap / 2
      const rowHeight = rowEdges[row + 1] - rowEdges[row] - gap
      ctx.fillRect(edges[i], top, edges[i + 1] - edges[i], rowHeight)
    }
  }
  ctx.globalAlpha = 1
}

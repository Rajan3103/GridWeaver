// Helpers for finding a node and describing it in words.

export const EXAMPLE_NODE_ID = 'BAT-00012'

export const TYPE_LABELS = {
  SOLAR: 'Solar panel',
  BATTERY: 'Battery',
}

// Finds a node by its ID. Spaces around the ID and small letters are fine.
// Returns null when there is no such node.
export function findNode(nodes, query) {
  const nodeId = query.trim().toUpperCase()
  if (!nodeId) return null
  return nodes.find((node) => node.nodeId === nodeId) ?? null
}

// "12.97655, 77.58290"
export function formatPosition(lat, lng) {
  return `${lat.toFixed(5)}, ${lng.toFixed(5)}`
}

// "19 Dec 2026, 5:30 pm", in the viewer's own time zone unless one is given.
export function formatReadingTime(timestamp, timeZone) {
  const date = new Date(timestamp)
  if (Number.isNaN(date.getTime())) return 'Unknown'
  return new Intl.DateTimeFormat('en-IN', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
    second: '2-digit', // live readings arrive every few seconds
    timeZone,
  }).format(date)
}

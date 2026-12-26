// Words for how fresh the data is: "Updated 2 s ago", or "No updates for 10 s"
// once nothing has arrived for a while.

// After this many seconds without an update, the data counts as stale.
export const STALE_AFTER_S = 10

// "45 s", "3 min" or "2 h".
function formatDuration(seconds) {
  if (seconds < 60) return `${seconds} s`
  if (seconds < 3600) return `${Math.floor(seconds / 60)} min`
  return `${Math.floor(seconds / 3600)} h`
}

// lastUpdateAt: when data last changed, or null if nothing has arrived yet.
// now: the current time. startedAt: when the page started waiting.
// All times are in milliseconds, as from Date.now().
// Returns { text, stale }.
export function describeUpdateAge(lastUpdateAt, now, startedAt = now) {
  const since = lastUpdateAt ?? startedAt
  const seconds = Math.max(0, Math.floor((now - since) / 1000))
  if (seconds >= STALE_AFTER_S) return { text: `No updates for ${formatDuration(seconds)}`, stale: true }
  if (lastUpdateAt === null || lastUpdateAt === undefined) return { text: 'Waiting for updates', stale: false }
  return { text: seconds === 0 ? 'Updated just now' : `Updated ${seconds} s ago`, stale: false }
}

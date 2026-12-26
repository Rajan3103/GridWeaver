import { useEffect, useState } from 'react'
import { describeUpdateAge } from '../lib/updateAge.js'

const TICK_MS = 1000

// The small "Updated 2 s ago" line in the header.
// It turns turmeric and says "No updates for 10 s" when the data goes quiet.
// It keeps its own clock, so only this line redraws every second, not the whole page.
function UpdateAge({ lastUpdateAt }) {
  const [startedAt] = useState(() => Date.now())
  const [now, setNow] = useState(startedAt)

  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), TICK_MS)
    return () => clearInterval(timer)
  }, [])

  // A new update shows straight away, without waiting for the next tick.
  const { text, stale } = describeUpdateAge(lastUpdateAt, Math.max(now, lastUpdateAt ?? 0), startedAt)
  return <span className={stale ? 'update-age is-stale' : 'update-age'}>{text}</span>
}

export default UpdateAge

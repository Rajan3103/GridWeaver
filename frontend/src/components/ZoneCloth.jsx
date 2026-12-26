import { memo, useCallback, useEffect, useRef } from 'react'
import { loadPct } from '../lib/states.js'
import { describeStateCounts, drawWeave, threadStates } from '../lib/weave.js'
import '../styles/zoneCloth.css'

const HIGH_LOAD_PCT = 80
const NO_NODES = []

// The four zones as strips of woven cloth, side by side in the header.
// Each upright thread is one node, in its state colour.
// Clicking a zone focuses on it; clicking it again returns to the whole city.
// nodesByZone keeps the same list for a zone until one of its nodes changes,
// so with live data each strip redraws only when its own zone changed.
function ZoneCloth({ zones, nodesByZone, focusedZone, onFocusZone }) {
  // The same function between updates, so unchanged strips are not drawn again.
  const toggleZone = useCallback(
    (zoneId) => onFocusZone(focusedZone === zoneId ? null : zoneId),
    [focusedZone, onFocusZone],
  )

  return (
    <ul className="zone-cloth" aria-label="Zones">
      {zones.map((zone) => (
        <li key={zone.id}>
          <ZoneStrip
            zone={zone}
            nodes={nodesByZone.get(zone.id) ?? NO_NODES}
            isFocused={focusedZone === zone.id}
            onToggle={toggleZone}
          />
        </li>
      ))}
    </ul>
  )
}

// Draws the woven cloth for these node states, sized to the canvas on screen.
function drawCloth(canvas, states) {
  const pixelRatio = window.devicePixelRatio || 1
  const width = Math.round(canvas.clientWidth * pixelRatio)
  const height = Math.round(canvas.clientHeight * pixelRatio)
  if (width === 0 || height === 0) return
  canvas.width = width
  canvas.height = height
  const crossColor = getComputedStyle(document.documentElement).getPropertyValue('--color-cloth').trim()
  drawWeave(canvas.getContext('2d'), states, { width, height, pixelRatio, crossColor })
}

// memo: React skips a strip whose zone, nodes and focus are all unchanged.
const ZoneStrip = memo(function ZoneStrip({ zone, nodes, isFocused, onToggle }) {
  const canvasRef = useRef(null)
  const load = loadPct([zone])
  const isHigh = load > HIGH_LOAD_PCT

  const statesRef = useRef([])

  // Draw again whenever the strip changes size, so it stays sharp.
  // Set up once: a new watcher would fire straight away and draw a second time.
  useEffect(() => {
    const canvas = canvasRef.current
    const observer = new ResizeObserver(() => drawCloth(canvas, statesRef.current))
    observer.observe(canvas)
    return () => observer.disconnect()
  }, [])

  // Draw again when this zone's nodes change, and only then.
  useEffect(() => {
    statesRef.current = threadStates(nodes)
    drawCloth(canvasRef.current, statesRef.current)
  }, [nodes])

  return (
    <button
      type="button"
      className={`zone-strip${isHigh ? ' is-high' : ''}`}
      aria-pressed={isFocused}
      onClick={() => onToggle(zone.id)}
    >
      <canvas ref={canvasRef} className="zone-strip-cloth" aria-hidden="true" />
      {/* Spaces and commas between parts, so screen readers say
          "Zone A, 88% load, high. 60 nodes: 39 generating, ..." */}
      <span className="zone-strip-caption">
        <span className="zone-strip-name">Zone {zone.id}</span>
        <span className="visually-hidden">, </span>{' '}
        <span className="zone-strip-load">
          {load}% load
          {isHigh && (
            <>
              <span className="visually-hidden">, </span>{' '}
              <span className="zone-strip-high">high</span>
            </>
          )}
        </span>
      </span>
      <span className="visually-hidden">
        . {nodes.length} nodes: {describeStateCounts(nodes)}.
      </span>
    </button>
  )
})

export default ZoneCloth

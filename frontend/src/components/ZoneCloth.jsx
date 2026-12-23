import { useEffect, useMemo, useRef } from 'react'
import { loadPct } from '../lib/states.js'
import { describeStateCounts, drawWeave, threadStates } from '../lib/weave.js'
import '../styles/zoneCloth.css'

const HIGH_LOAD_PCT = 80
const NO_NODES = []

// The four zones as strips of woven cloth, side by side in the header.
// Each upright thread is one node, in its state colour.
// Clicking a zone focuses on it; clicking it again returns to the whole city.
function ZoneCloth({ zones, nodes, focusedZone, onFocusZone }) {
  // Group the nodes by zone once, so each strip only redraws when its nodes change.
  const nodesByZone = useMemo(() => Map.groupBy(nodes, (node) => node.zone), [nodes])

  return (
    <ul className="zone-cloth" aria-label="Zones">
      {zones.map((zone) => (
        <li key={zone.id}>
          <ZoneStrip
            zone={zone}
            nodes={nodesByZone.get(zone.id) ?? NO_NODES}
            isFocused={focusedZone === zone.id}
            onClick={() => onFocusZone(focusedZone === zone.id ? null : zone.id)}
          />
        </li>
      ))}
    </ul>
  )
}

function ZoneStrip({ zone, nodes, isFocused, onClick }) {
  const canvasRef = useRef(null)
  const load = loadPct([zone])
  const isHigh = load > HIGH_LOAD_PCT

  // Draw the cloth, and draw it again whenever the strip changes size, so it stays sharp.
  useEffect(() => {
    const canvas = canvasRef.current
    const states = threadStates(nodes)
    const crossColor = getComputedStyle(document.documentElement).getPropertyValue('--color-cloth').trim()

    function draw() {
      const pixelRatio = window.devicePixelRatio || 1
      const width = Math.round(canvas.clientWidth * pixelRatio)
      const height = Math.round(canvas.clientHeight * pixelRatio)
      if (width === 0 || height === 0) return
      canvas.width = width
      canvas.height = height
      drawWeave(canvas.getContext('2d'), states, { width, height, pixelRatio, crossColor })
    }

    draw()
    const observer = new ResizeObserver(draw)
    observer.observe(canvas)
    return () => observer.disconnect()
  }, [nodes])

  return (
    <button
      type="button"
      className={`zone-strip${isHigh ? ' is-high' : ''}`}
      aria-pressed={isFocused}
      onClick={onClick}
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
}

export default ZoneCloth

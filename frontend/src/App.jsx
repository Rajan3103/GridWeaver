import { useMemo, useState } from 'react'
import GridMap from './components/GridMap.jsx'
import SidePanel from './components/SidePanel.jsx'
import ZoneCloth from './components/ZoneCloth.jsx'
import { createMockNodes, ZONES } from './data/mockGrid.js'
import { loadPct } from './lib/states.js'

// Created once, so the map gets the same list on every render.
const NODES = createMockNodes()

function App() {
  const [selectedId, setSelectedId] = useState(null)
  const [stateFilter, setStateFilter] = useState(null) // a state such as 'CHARGING', or null for all
  const [focusedZone, setFocusedZone] = useState(null) // a zone ID such as 'A', or null for the whole city

  const selectedNode = useMemo(
    () => NODES.find((node) => node.nodeId === selectedId) ?? null,
    [selectedId],
  )

  // The state list counts only the focused zone's nodes.
  const zoneNodes = useMemo(
    () => (focusedZone ? NODES.filter((node) => node.zone === focusedZone) : NODES),
    [focusedZone],
  )

  return (
    <div className="app">
      <header className="app-header">
        <h1>GridWeaver</h1>
        <ZoneCloth
          zones={ZONES}
          nodes={NODES}
          focusedZone={focusedZone}
          onFocusZone={setFocusedZone}
        />
        <div className="city-summary">
          <span className="city-load">
            City load <strong>{loadPct(ZONES)}%</strong>
          </span>
          <span className="sample-tag">Sample data</span>
        </div>
      </header>

      <main className="map-area" aria-label="Microgrid map">
        <GridMap
          zones={ZONES}
          nodes={NODES}
          selectedId={selectedId}
          stateFilter={stateFilter}
          focusedZone={focusedZone}
          onSelect={setSelectedId}
        />
      </main>

      <SidePanel
        nodes={NODES}
        stateNodes={zoneNodes}
        focusedZone={focusedZone}
        selectedNode={selectedNode}
        onSelect={setSelectedId}
        stateFilter={stateFilter}
        onFilterChange={setStateFilter}
      />
    </div>
  )
}

export default App

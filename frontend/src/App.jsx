import { useMemo, useState } from 'react'
import ConnectionStatus from './components/ConnectionStatus.jsx'
import GridMap from './components/GridMap.jsx'
import SidePanel from './components/SidePanel.jsx'
import ZoneCloth from './components/ZoneCloth.jsx'
import { createMockNodes, ZONES } from './data/mockGrid.js'
import { useGridSocket } from './hooks/useGridSocket.js'
import { loadPct } from './lib/states.js'

// The backend address, from .env.local. Empty means sample data.
const WS_URL = import.meta.env.VITE_WS_URL ?? ''
const GRID_OPTIONS = { sampleNodes: createMockNodes(), zones: ZONES }

function App() {
  const { nodes, nodesByZone, zones, status, ignoredCount, lastUpdateAt } = useGridSocket(
    WS_URL,
    GRID_OPTIONS,
  )
  const [selectedId, setSelectedId] = useState(null)
  const [stateFilter, setStateFilter] = useState(null) // a state such as 'CHARGING', or null for all
  const [focusedZone, setFocusedZone] = useState(null) // a zone ID such as 'A', or null for the whole city

  // Found again after every update, so the details panel shows the latest reading.
  const selectedNode = useMemo(
    () => nodes.find((node) => node.nodeId === selectedId) ?? null,
    [nodes, selectedId],
  )

  // The state list counts only the focused zone's nodes.
  const zoneNodes = useMemo(
    () => (focusedZone ? nodes.filter((node) => node.zone === focusedZone) : nodes),
    [nodes, focusedZone],
  )

  return (
    <div className="app">
      <header className="app-header">
        <h1>GridWeaver</h1>
        <ZoneCloth
          zones={zones}
          nodesByZone={nodesByZone}
          focusedZone={focusedZone}
          onFocusZone={setFocusedZone}
        />
        <div className="city-summary">
          <span className="city-load">
            City load <strong>{loadPct(zones)}%</strong>
          </span>
          <ConnectionStatus status={status} ignoredCount={ignoredCount} lastUpdateAt={lastUpdateAt} />
        </div>
      </header>

      <main className="map-area" aria-label="Microgrid map">
        {/* The map gets the fixed zone outlines, not the live loads,
            so a load update never moves the map. */}
        <GridMap
          zones={ZONES}
          nodes={nodes}
          selectedId={selectedId}
          stateFilter={stateFilter}
          focusedZone={focusedZone}
          onSelect={setSelectedId}
        />
      </main>

      <SidePanel
        nodes={nodes}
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

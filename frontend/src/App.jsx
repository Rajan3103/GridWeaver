import { useMemo, useState } from 'react'
import GridMap from './components/GridMap.jsx'
import SidePanel from './components/SidePanel.jsx'
import { createMockNodes, ZONES } from './data/mockGrid.js'

// Created once, so the map gets the same list on every render.
const NODES = createMockNodes()

function App() {
  const [selectedId, setSelectedId] = useState(null)
  const [stateFilter, setStateFilter] = useState(null) // a state such as 'CHARGING', or null for all

  const selectedNode = useMemo(
    () => NODES.find((node) => node.nodeId === selectedId) ?? null,
    [selectedId],
  )

  return (
    <div className="app">
      <header className="app-header">
        <h1>GridWeaver</h1>
      </header>

      <main className="map-area" aria-label="Microgrid map">
        <GridMap
          zones={ZONES}
          nodes={NODES}
          selectedId={selectedId}
          stateFilter={stateFilter}
          onSelect={setSelectedId}
        />
      </main>

      <SidePanel
        nodes={NODES}
        selectedNode={selectedNode}
        onSelect={setSelectedId}
        stateFilter={stateFilter}
        onFilterChange={setStateFilter}
      />
    </div>
  )
}

export default App

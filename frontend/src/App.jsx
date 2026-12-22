import GridMap from './components/GridMap.jsx'
import { createMockNodes, ZONES } from './data/mockGrid.js'

// Created once, so the map gets the same list on every render.
const NODES = createMockNodes()

function App() {
  return (
    <div className="app">
      <header className="app-header">
        <h1>GridWeaver</h1>
      </header>

      <main className="map-area" aria-label="Microgrid map">
        <GridMap zones={ZONES} nodes={NODES} />
      </main>

      <aside className="side-panel" aria-labelledby="panel-title">
        <h2 id="panel-title">Grid details</h2>
        <p>No node data yet.</p>
      </aside>
    </div>
  )
}

export default App

function App() {
  return (
    <div className="app">
      <header className="app-header">
        <h1>GridWeaver</h1>
      </header>

      {/* Empty for now: the Leaflet map will go here. */}
      <main className="map-area" aria-label="Microgrid map" />

      <aside className="side-panel" aria-labelledby="panel-title">
        <h2 id="panel-title">Grid details</h2>
        <p>No node data yet.</p>
      </aside>
    </div>
  )
}

export default App

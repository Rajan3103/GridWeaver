import { useId, useRef, useState } from 'react'
import {
  EXAMPLE_NODE_ID,
  findNode,
  formatPosition,
  formatReadingTime,
  TYPE_LABELS,
} from '../lib/nodeDetails.js'
import { countByState, describePower, STATES } from '../lib/states.js'
import '../styles/panel.css'

// The panel beside the map: search, details of the selected node, and the state list.
// Search looks through all nodes; the state list counts stateNodes (one zone, or the whole city).
function SidePanel({ nodes, stateNodes, focusedZone, selectedNode, onSelect, stateFilter, onFilterChange }) {
  const searchInputRef = useRef(null)

  // The Close button disappears with the details, so move focus somewhere sensible.
  function closeDetails() {
    onSelect(null)
    searchInputRef.current?.focus()
  }

  return (
    <aside className="side-panel" aria-label="Grid details">
      <NodeSearch
        nodes={nodes}
        selectedId={selectedNode?.nodeId ?? null}
        onSelect={onSelect}
        inputRef={searchInputRef}
      />

      {selectedNode ? (
        <NodeDetails node={selectedNode} onClose={closeDetails} />
      ) : (
        <p className="panel-hint">
          Select a marker on the map, or find a node by its ID, to see its details.
        </p>
      )}

      <StateList
        nodes={stateNodes}
        focusedZone={focusedZone}
        stateFilter={stateFilter}
        onFilterChange={onFilterChange}
      />
    </aside>
  )
}

function NodeSearch({ nodes, selectedId, onSelect, inputRef }) {
  const [query, setQuery] = useState('')
  const [message, setMessage] = useState(null) // { text, isError, nodeId }
  const inputId = useId()
  const messageId = useId()

  function handleSubmit(event) {
    event.preventDefault()
    if (!query.trim()) {
      setMessage({ text: `Type a node ID, for example ${EXAMPLE_NODE_ID}.`, isError: true })
      return
    }
    const node = findNode(nodes, query)
    if (node) {
      onSelect(node.nodeId)
      setMessage({ text: `Showing ${node.nodeId}.`, isError: false, nodeId: node.nodeId })
    } else {
      setMessage({
        text: `No node with the ID "${query.trim()}". Check the ID and try again, for example ${EXAMPLE_NODE_ID}.`,
        isError: true,
      })
    }
  }

  // "Showing BAT-00012." no longer applies once another node is selected or the details close.
  const shownMessage = message?.isError || message?.nodeId === selectedId ? message : null

  return (
    <form className="panel-section node-search" onSubmit={handleSubmit} role="search">
      <label htmlFor={inputId} className="panel-heading">
        Find a node
      </label>
      <div className="search-row">
        <input
          ref={inputRef}
          id={inputId}
          type="text"
          value={query}
          onChange={(event) => {
            setQuery(event.target.value)
            setMessage(null)
          }}
          placeholder={EXAMPLE_NODE_ID}
          autoComplete="off"
          spellCheck="false"
          aria-describedby={messageId}
          aria-invalid={shownMessage?.isError ? 'true' : undefined}
        />
        <button type="submit">Find</button>
      </div>
      <p
        id={messageId}
        className={shownMessage?.isError ? 'search-message is-error' : 'search-message'}
        aria-live="polite"
      >
        {shownMessage?.text}
      </p>
    </form>
  )
}

function NodeDetails({ node, onClose }) {
  const titleId = useId()
  const state = STATES[node.state]

  return (
    <section className="panel-section node-details" aria-labelledby={titleId}>
      <div className="details-header">
        <h2 id={titleId}>{node.nodeId}</h2>
        <button type="button" onClick={onClose}>
          Close
        </button>
      </div>
      <dl>
        <dt>Type</dt>
        <dd>{TYPE_LABELS[node.type]}</dd>

        <dt>State</dt>
        <dd>
          <span className="state-swatch" style={{ background: state.color }} aria-hidden="true" />
          {state.label}
        </dd>

        <dt>Zone</dt>
        <dd>Zone {node.zone}</dd>

        <dt>Power</dt>
        <dd>{describePower(node.powerKw)}</dd>

        {node.type === 'BATTERY' && (
          <>
            <dt>Charge</dt>
            <dd>{node.chargePct}%</dd>
          </>
        )}

        <dt>Position</dt>
        <dd>{formatPosition(node.lat, node.lng)}</dd>

        <dt>Last reading</dt>
        <dd>
          <time dateTime={node.timestamp}>{formatReadingTime(node.timestamp)}</time>
        </dd>
      </dl>
    </section>
  )
}

function StateList({ nodes, focusedZone, stateFilter, onFilterChange }) {
  const titleId = useId()
  const counts = countByState(nodes)

  return (
    <section className="panel-section" aria-labelledby={titleId}>
      <h2 id={titleId} className="panel-heading">
        {focusedZone ? `Node states in Zone ${focusedZone}` : 'Node states'}
      </h2>
      <p className="panel-hint">
        {stateFilter
          ? `Showing ${STATES[stateFilter].label.toLowerCase()} nodes. Select it again to show all.`
          : 'Select a state to highlight its nodes on the map.'}
      </p>
      <ul className="state-list">
        {Object.entries(STATES).map(([key, state]) => (
          <li key={key}>
            <button
              type="button"
              className="state-button"
              aria-pressed={stateFilter === key}
              onClick={() => onFilterChange(stateFilter === key ? null : key)}
            >
              <StateIcon stateKey={key} />
              <span className="state-name">{state.label}</span>
              <span className="state-count">
                {counts[key]}
                <span className="visually-hidden"> nodes</span>
              </span>
            </button>
          </li>
        ))}
      </ul>
    </section>
  )
}

// Small copies of the map marker shapes: a diamond for solar, a cell for batteries.
function StateIcon({ stateKey }) {
  const { color, types } = STATES[stateKey]
  const isFault = stateKey === 'FAULT'
  return (
    <span className="state-icon" aria-hidden="true">
      {types.map((type) => (
        <svg key={type} viewBox="0 0 20 20" width="18" height="18">
          {type === 'SOLAR' ? (
            <path d="M10 2 18 10 10 18 2 10Z" fill={color} className="icon-outline" />
          ) : (
            <>
              <rect x="7.5" y="1.5" width="5" height="2" className="icon-cap" />
              <rect x="5" y="3.5" width="10" height="15" fill="#ffffff" className="icon-outline" />
              <rect x="5" y="8.5" width="10" height="10" fill={color} className="icon-outline" />
            </>
          )}
          {isFault && (
            <g className="icon-cross">
              <path className="cross-edge" d="M6.5 7.5 13.5 14.5M13.5 7.5 6.5 14.5" />
              <path className="cross-line" d="M6.5 7.5 13.5 14.5M13.5 7.5 6.5 14.5" />
            </g>
          )}
        </svg>
      ))}
    </span>
  )
}

export default SidePanel

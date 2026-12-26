import { useEffect, useState } from 'react'
import { createSampleUpdate } from '../data/sampleStream.js'
import { parseGridMessage } from '../lib/gridMessages.js'
import { createGridStore } from '../lib/gridStore.js'

// How often collected updates are shown on screen. Messages can arrive
// thousands of times a second; redrawing that often would freeze the page.
export const FLUSH_MS = 250
// Waits before each reconnect attempt: 1, 2, 4, 8 seconds, then every 15 seconds.
const RECONNECT_DELAYS_MS = [1000, 2000, 4000, 8000]
const MAX_RECONNECT_DELAY_MS = 15000
// Without a backend, the sample stream changes this many nodes every second.
const SAMPLE_INTERVAL_MS = 1000
const SAMPLE_NODES_PER_TICK = 20

// The wait before reconnect attempt number `attempt` (counting from 0).
export function reconnectDelay(attempt) {
  return RECONNECT_DELAYS_MS[attempt] ?? MAX_RECONNECT_DELAY_MS
}

// Live grid data for the app.
// url: the backend WebSocket address. When it is empty, sample data is used.
// sampleNodes, zones: the starting nodes for sample mode, and the zones with their outlines.
//
// Returns { nodes, nodesByZone, zones, status, ignoredCount, lastUpdateAt }.
// status is 'sample', 'connecting' (first try), 'live' or 'reconnecting'.
// nodesByZone keeps the same list for a zone until one of its nodes changes.
// lastUpdateAt is when data last changed (milliseconds, as from Date.now()), or null.
export function useGridSocket(url, { sampleNodes, zones }) {
  // The store lives for as long as the component. With a backend, the map starts
  // empty and zone demand starts at 0 until the backend sends real values.
  const [store] = useState(() =>
    url
      ? createGridStore({ zones: zones.map((zone) => ({ ...zone, demandKw: 0 })) })
      : createGridStore({ nodes: sampleNodes, zones }),
  )
  const [snapshot, setSnapshot] = useState(() => ({
    nodes: store.getNodes(),
    nodesByZone: store.getNodesByZone(),
    zones: store.getZones(),
    lastUpdateAt: null,
  }))
  const [status, setStatus] = useState(url ? 'connecting' : 'sample')
  const [ignoredCount, setIgnoredCount] = useState(0)

  useEffect(() => {
    // Updates wait here until the next flush. A newer update for the same
    // node replaces the older one, so each node is redrawn at most once per flush.
    const pendingNodes = new Map()
    const pendingZones = new Map()
    let ignored = 0
    let shownIgnored = 0

    // Reads one message into the waiting lists. Bad messages are counted, never thrown.
    function receive(text) {
      const result = parseGridMessage(text)
      if (!result.ok) {
        ignored += 1
        return
      }
      ignored += result.ignored
      const pending = result.type === 'NODE_UPDATES' ? pendingNodes : pendingZones
      const key = result.type === 'NODE_UPDATES' ? 'nodeId' : 'id'
      for (const item of result.items) pending.set(item[key], item)
    }

    // Moves everything waiting into the store, then updates React once.
    function flush() {
      const changedNodes = store.applyNodeUpdates(pendingNodes.values())
      const changedZones = store.applyZoneLoads(pendingZones.values())
      pendingNodes.clear()
      pendingZones.clear()
      if (changedNodes > 0 || changedZones > 0) {
        setSnapshot({
          nodes: store.getNodes(),
          nodesByZone: store.getNodesByZone(),
          zones: store.getZones(),
          lastUpdateAt: Date.now(),
        })
      }
      if (ignored !== shownIgnored) {
        shownIgnored = ignored
        setIgnoredCount(ignored)
      }
    }
    const flushTimer = setInterval(flush, FLUSH_MS)

    // No backend address: play the sample stream through the same path as real messages.
    if (!url) {
      const sampleTimer = setInterval(() => {
        const message = createSampleUpdate(store.getNodes(), { count: SAMPLE_NODES_PER_TICK })
        receive(JSON.stringify(message))
      }, SAMPLE_INTERVAL_MS)
      return () => {
        clearInterval(flushTimer)
        clearInterval(sampleTimer)
      }
    }

    let socket = null
    let retryTimer = null
    let attempt = 0
    let stopped = false

    function scheduleReconnect() {
      if (stopped) return
      setStatus('reconnecting')
      retryTimer = setTimeout(connect, reconnectDelay(attempt))
      attempt += 1
    }

    function connect() {
      try {
        socket = new WebSocket(url)
      } catch {
        // The address itself is broken (for example a typo in .env.local). Keep trying,
        // so the page still works and shows Reconnecting.
        scheduleReconnect()
        return
      }
      socket.onopen = () => {
        attempt = 0
        setStatus('live')
      }
      socket.onmessage = (event) => receive(event.data)
      // A failed connection fires 'error' and then 'close', so reconnecting is done in close only.
      socket.onclose = scheduleReconnect
    }
    connect()

    // Runs when the component is removed: close the socket and stop every timer.
    return () => {
      stopped = true
      clearInterval(flushTimer)
      clearTimeout(retryTimer)
      if (!socket) return
      socket.onmessage = socket.onclose = null
      if (socket.readyState === WebSocket.CONNECTING) {
        // Closing a socket that is still connecting prints a browser warning,
        // so it is closed as soon as it opens instead.
        const closing = socket
        closing.onopen = () => closing.close()
      } else {
        socket.onopen = null
        socket.close()
      }
    }
  }, [url, store])

  return { ...snapshot, status, ignoredCount }
}

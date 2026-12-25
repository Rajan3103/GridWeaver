// Holds the latest data for every node and zone.
// Nodes are kept in a Map by nodeId, so finding or replacing one is instant
// even with thousands of nodes.
//
// Only nodes that really changed are replaced. Unchanged nodes keep the same
// object, so the map and panels can tell at a glance what needs redrawing.

const NODE_FIELDS = ['type', 'zone', 'lat', 'lng', 'powerKw', 'chargePct', 'state', 'timestamp']

function sameNode(a, b) {
  return NODE_FIELDS.every((field) => a[field] === b[field])
}

// nodes: the starting nodes. zones: every zone the app knows, with its outline.
export function createGridStore({ nodes = [], zones = [] } = {}) {
  const nodeMap = new Map(nodes.map((node) => [node.nodeId, node]))
  const zoneMap = new Map(zones.map((zone) => [zone.id, zone]))

  // Lists are rebuilt only after a change, so an unchanged store gives the same list.
  let nodeList = null
  let zoneList = null

  return {
    // Puts in the new data for each node. Returns how many nodes changed.
    applyNodeUpdates(updates) {
      let changed = 0
      for (const update of updates) {
        const current = nodeMap.get(update.nodeId)
        if (current && sameNode(current, update)) continue
        nodeMap.set(update.nodeId, update)
        changed += 1
      }
      if (changed > 0) nodeList = null
      return changed
    },

    // Puts in the new capacity and demand for each zone. Returns how many zones changed.
    // Zones the app does not know are skipped: there is no outline to draw them with.
    applyZoneLoads(loads) {
      let changed = 0
      for (const { id, capacityKw, demandKw } of loads) {
        const current = zoneMap.get(id)
        if (!current) continue
        if (current.capacityKw === capacityKw && current.demandKw === demandKw) continue
        zoneMap.set(id, { ...current, capacityKw, demandKw })
        changed += 1
      }
      if (changed > 0) zoneList = null
      return changed
    },

    getNode(nodeId) {
      return nodeMap.get(nodeId)
    },

    getNodes() {
      nodeList ??= [...nodeMap.values()]
      return nodeList
    },

    getZones() {
      zoneList ??= [...zoneMap.values()]
      return zoneList
    },
  }
}

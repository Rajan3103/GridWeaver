import { describe, expect, it } from 'vitest'
import { createGridStore } from './gridStore.js'

const battery = {
  nodeId: 'BAT-00012',
  type: 'BATTERY',
  zone: 'A',
  lat: 12.97,
  lng: 77.59,
  powerKw: 3.2,
  chargePct: 76,
  state: 'DISCHARGING',
  timestamp: '2026-12-19T12:00:00Z',
}
const solar = { ...battery, nodeId: 'SOL-00001', type: 'SOLAR', chargePct: null, state: 'GENERATING' }
const zoneA = { id: 'A', corners: [[1, 1]], capacityKw: 300, demandKw: 150 }

describe('createGridStore', () => {
  it('keeps nodes by nodeId', () => {
    const store = createGridStore({ nodes: [battery, solar] })
    expect(store.getNode('BAT-00012')).toBe(battery)
    expect(store.getNodes()).toHaveLength(2)
  })
})

describe('applyNodeUpdates', () => {
  it('replaces only the nodes that changed', () => {
    const store = createGridStore({ nodes: [battery, solar] })
    const newer = { ...battery, chargePct: 70 }
    const changed = store.applyNodeUpdates([newer, { ...solar }])
    expect(changed).toBe(1)
    expect(store.getNode('BAT-00012')).toBe(newer)
    expect(store.getNode('SOL-00001')).toBe(solar) // same data, so the old object is kept
  })

  it('adds nodes it has not seen before', () => {
    const store = createGridStore()
    expect(store.applyNodeUpdates([battery])).toBe(1)
    expect(store.getNodes()).toEqual([battery])
  })

  it('gives the same list until something changes', () => {
    const store = createGridStore({ nodes: [battery] })
    const before = store.getNodes()
    store.applyNodeUpdates([{ ...battery }])
    expect(store.getNodes()).toBe(before)
    store.applyNodeUpdates([{ ...battery, state: 'IDLE' }])
    expect(store.getNodes()).not.toBe(before)
  })

  it('uses the last update when one node appears twice', () => {
    const store = createGridStore({ nodes: [battery] })
    store.applyNodeUpdates([{ ...battery, chargePct: 50 }, { ...battery, chargePct: 40 }])
    expect(store.getNode('BAT-00012').chargePct).toBe(40)
  })
})

describe('applyZoneLoads', () => {
  it('updates capacity and demand but keeps the zone outline', () => {
    const store = createGridStore({ zones: [zoneA] })
    expect(store.applyZoneLoads([{ id: 'A', capacityKw: 420, demandKw: 361 }])).toBe(1)
    expect(store.getZones()).toEqual([{ ...zoneA, capacityKw: 420, demandKw: 361 }])
  })

  it('skips unchanged and unknown zones', () => {
    const store = createGridStore({ zones: [zoneA] })
    const before = store.getZones()
    const changed = store.applyZoneLoads([
      { id: 'A', capacityKw: 300, demandKw: 150 },
      { id: 'Z', capacityKw: 100, demandKw: 50 },
    ])
    expect(changed).toBe(0)
    expect(store.getZones()).toBe(before)
  })
})

describe('getNodesByZone', () => {
  const inB = { ...solar, nodeId: 'SOL-00002', zone: 'B' }

  it('groups nodes by zone', () => {
    const store = createGridStore({ nodes: [battery, solar, inB] })
    const byZone = store.getNodesByZone()
    expect(byZone.get('A')).toEqual([battery, solar])
    expect(byZone.get('B')).toEqual([inB])
  })

  it('keeps the same list for a zone that did not change', () => {
    const store = createGridStore({ nodes: [battery, solar, inB] })
    const before = store.getNodesByZone()
    store.applyNodeUpdates([{ ...inB, powerKw: 1 }])
    const after = store.getNodesByZone()
    expect(after.get('A')).toBe(before.get('A'))
    expect(after.get('B')).not.toBe(before.get('B'))
    expect(store.getNodesByZone()).toBe(after) // nothing new since the last call
  })

  it('adds new nodes to their zone and moves nodes that change zone', () => {
    const store = createGridStore({ nodes: [battery, solar] })
    store.getNodesByZone()
    store.applyNodeUpdates([inB, { ...solar, zone: 'B' }])
    const byZone = store.getNodesByZone()
    expect(byZone.get('A').map((node) => node.nodeId)).toEqual(['BAT-00012'])
    expect(byZone.get('B').map((node) => node.nodeId)).toEqual(['SOL-00001', 'SOL-00002'])
  })
})

import { describe, expect, it } from 'vitest'
import { loadPct } from '../lib/states.js'
import { createMockNodes, LABEL_PLOTS, ZONES } from './mockGrid.js'

const nodes = createMockNodes()
const solar = nodes.filter((node) => node.type === 'SOLAR')
const batteries = nodes.filter((node) => node.type === 'BATTERY')

describe('ZONES', () => {
  it('has zones A to D, with zone A above 80% load', () => {
    expect(ZONES.map((zone) => zone.id)).toEqual(['A', 'B', 'C', 'D'])
    expect(loadPct([ZONES[0]])).toBeGreaterThan(80)
  })
})

describe('createMockNodes', () => {
  it('makes 160 solar panels and 80 batteries', () => {
    expect(nodes).toHaveLength(240)
    expect(solar).toHaveLength(160)
    expect(batteries).toHaveLength(80)
  })

  it.each(ZONES)('puts 40 solar panels and 20 batteries inside zone $id', (zone) => {
    const inZone = nodes.filter((node) => node.zone === zone.id)
    expect(inZone.filter((node) => node.type === 'SOLAR')).toHaveLength(40)
    expect(inZone.filter((node) => node.type === 'BATTERY')).toHaveLength(20)

    const lats = zone.corners.map(([lat]) => lat)
    const lngs = zone.corners.map(([, lng]) => lng)
    for (const { lat, lng } of inZone) {
      expect(lat).toBeGreaterThan(Math.min(...lats))
      expect(lat).toBeLessThan(Math.max(...lats))
      expect(lng).toBeGreaterThan(Math.min(...lngs))
      expect(lng).toBeLessThan(Math.max(...lngs))
    }
  })

  // Plots are 0.0025 degrees wide. Nodes can move 20% of a plot each way,
  // so neighbours always stay at least 60% of a plot (0.0015 degrees) apart.
  it.each(ZONES)('keeps nodes in zone $id apart from each other', (zone) => {
    const inZone = nodes.filter((node) => node.zone === zone.id)
    for (let i = 0; i < inZone.length; i++) {
      for (let j = i + 1; j < inZone.length; j++) {
        const a = inZone[i]
        const b = inZone[j]
        const apart = Math.max(Math.abs(a.lat - b.lat), Math.abs(a.lng - b.lng))
        expect(apart).toBeGreaterThan(0.0014)
      }
    }
  })

  it.each(ZONES)('leaves the label corner of zone $id empty', (zone) => {
    const north = Math.max(...zone.corners.map(([lat]) => lat))
    const west = Math.min(...zone.corners.map(([, lng]) => lng))
    const plot = 0.02 / 8
    const inLabelCorner = nodes.filter(
      (node) =>
        node.zone === zone.id && node.lat > north - plot && node.lng < west + LABEL_PLOTS * plot,
    )
    expect(inLabelCorner).toEqual([])
  })

  it('gives every node a unique ID', () => {
    expect(new Set(nodes.map((node) => node.nodeId)).size).toBe(240)
  })

  // Comparing the full set also proves that every state appears in the city.
  it('uses only valid states for each type', () => {
    const statesOf = (list) => [...new Set(list.map((node) => node.state))].sort()
    expect(statesOf(solar)).toEqual(['FAULT', 'GENERATING'])
    expect(statesOf(batteries)).toEqual(['CHARGING', 'DISCHARGING', 'FAULT', 'IDLE'])
  })

  it.each([
    ['CHARGING', -1],
    ['DISCHARGING', 1],
    ['IDLE', 0],
    ['FAULT', 0],
  ])('gives %s batteries the correct power sign', (state, sign) => {
    const matching = batteries.filter((node) => node.state === state)
    expect(matching.length).toBeGreaterThan(0)
    for (const node of matching) expect(Math.sign(node.powerKw)).toBe(sign)
  })

  it('sets chargePct to null for solar and 0 to 100 for batteries', () => {
    expect(solar.every((node) => node.chargePct === null)).toBe(true)
    expect(batteries.every((node) => node.chargePct >= 0 && node.chargePct <= 100)).toBe(true)
  })

  it('builds the same city every time', () => {
    expect(createMockNodes()).toEqual(nodes)
  })
})

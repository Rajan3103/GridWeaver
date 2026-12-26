import { describe, expect, it } from 'vitest'
import { createMockNodes } from '../data/mockGrid.js'
import { EXAMPLE_NODE_ID, findNode, formatPosition, formatReadingTime } from './nodeDetails.js'
import { STATES } from './states.js'

const nodes = createMockNodes()

describe('findNode', () => {
  it('finds a node by its exact ID', () => {
    expect(findNode(nodes, 'BAT-00012').nodeId).toBe('BAT-00012')
  })

  it('accepts small letters and extra spaces', () => {
    expect(findNode(nodes, '  bat-00012 ').nodeId).toBe('BAT-00012')
  })

  it('returns null for an unknown or empty ID', () => {
    expect(findNode(nodes, 'BAT-99999')).toBeNull()
    expect(findNode(nodes, '   ')).toBeNull()
  })

  it('uses an example ID that exists', () => {
    expect(findNode(nodes, EXAMPLE_NODE_ID)).not.toBeNull()
  })
})

describe('formatPosition', () => {
  it('shows latitude and longitude with 5 decimals', () => {
    expect(formatPosition(12.97, 77.5829)).toBe('12.97000, 77.58290')
  })
})

describe('formatReadingTime', () => {
  it('shows the date and time in the given time zone', () => {
    const text = formatReadingTime('2026-12-19T12:00:00Z', 'Asia/Kolkata')
    expect(text).toContain('19 Dec 2026')
    expect(text).toMatch(/5:30:00\s?pm/i)
  })

  it('says Unknown for a broken timestamp', () => {
    expect(formatReadingTime('not a time')).toBe('Unknown')
  })
})

describe('STATES', () => {
  it('matches the states each node type can be in', () => {
    const statesFor = (type) =>
      Object.keys(STATES).filter((state) => STATES[state].types.includes(type))
    expect(statesFor('SOLAR')).toEqual(['GENERATING', 'FAULT'])
    expect(statesFor('BATTERY')).toEqual(['CHARGING', 'DISCHARGING', 'IDLE', 'FAULT'])
  })
})

import { describe, expect, it } from 'vitest'
import { countByState, describePower, loadPct } from './states.js'

describe('countByState', () => {
  it('counts nodes and includes empty states as 0', () => {
    const nodes = [{ state: 'IDLE' }, { state: 'IDLE' }, { state: 'FAULT' }]
    expect(countByState(nodes)).toEqual({
      GENERATING: 0,
      CHARGING: 0,
      DISCHARGING: 0,
      IDLE: 2,
      FAULT: 1,
    })
  })
})

describe('loadPct', () => {
  it('divides total demand by total capacity and rounds', () => {
    const zones = [
      { demandKw: 50, capacityKw: 100 },
      { demandKw: 150, capacityKw: 200 },
    ]
    expect(loadPct(zones)).toBe(67)
  })

  it('returns 0 for an empty list', () => {
    expect(loadPct([])).toBe(0)
  })
})

describe('describePower', () => {
  it('says which way the power flows', () => {
    expect(describePower(3.2)).toBe('3.2 kW into the grid')
    expect(describePower(-1.5)).toBe('1.5 kW from the grid')
    expect(describePower(0)).toBe('No power flow')
  })
})

import { describe, expect, it } from 'vitest'
import { parseGridMessage, readNode } from './gridMessages.js'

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
const send = (data) => parseGridMessage(JSON.stringify(data))

describe('parseGridMessage: good messages', () => {
  it('reads node updates', () => {
    expect(send({ type: 'NODE_UPDATES', nodes: [battery, solar] })).toEqual({
      ok: true,
      type: 'NODE_UPDATES',
      items: [battery, solar],
      ignored: 0,
    })
  })

  it('reads zone loads', () => {
    const result = send({ type: 'ZONE_LOADS', zones: [{ id: 'A', capacityKw: 420, demandKw: 361 }] })
    expect(result.ok).toBe(true)
    expect(result.items).toEqual([{ id: 'A', capacityKw: 420, demandKw: 361 }])
  })

  it('drops extra fields the app does not use', () => {
    const result = send({ type: 'NODE_UPDATES', nodes: [{ ...battery, extra: 1 }] })
    expect(result.items[0]).toEqual(battery)
  })
})

describe('parseGridMessage: bad messages are ignored, never thrown', () => {
  it.each([
    ['not JSON', '{"type":"NODE_UPDATES",'],
    ['empty text', ''],
    ['a number', '42'],
    ['null', 'null'],
    ['a list', '[]'],
    ['an unknown type', '{"type":"HELLO","nodes":[]}'],
    ['no type', '{"nodes":[]}'],
    ['nodes that are not a list', '{"type":"NODE_UPDATES","nodes":{}}'],
    ['zones missing', '{"type":"ZONE_LOADS"}'],
  ])('ignores %s', (_, text) => {
    expect(parseGridMessage(text).ok).toBe(false)
  })

  it('ignores binary data', () => {
    expect(parseGridMessage(new ArrayBuffer(4)).ok).toBe(false)
  })

  it('keeps good nodes and counts the bad ones in the same message', () => {
    const result = send({
      type: 'NODE_UPDATES',
      nodes: [battery, { ...battery, state: 'SLEEPING' }, null, solar],
    })
    expect(result.items).toEqual([battery, solar])
    expect(result.ignored).toBe(2)
  })
})

describe('readNode', () => {
  it.each([
    ['an unknown state', { ...battery, state: 'SLEEPING' }],
    ['a state that does not suit the type', { ...solar, state: 'CHARGING' }],
    ['an unknown type', { ...battery, type: 'WIND' }],
    ['a missing nodeId', { ...battery, nodeId: '' }],
    ['a position as text', { ...battery, lat: '12.97' }],
    ['a position off the Earth', { ...battery, lat: 120 }],
    ['power that is not a number', { ...battery, powerKw: null }],
    ['a battery without a charge', { ...battery, chargePct: null }],
    ['a charge over 100', { ...battery, chargePct: 140 }],
    ['a bad timestamp', { ...battery, timestamp: 'yesterday' }],
  ])('rejects a node with %s', (_, node) => {
    expect(readNode(node)).toBeNull()
  })

  it('sets solar charge to null whatever was sent', () => {
    expect(readNode({ ...solar, chargePct: 50 }).chargePct).toBeNull()
  })
})

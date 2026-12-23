import { describe, expect, it } from 'vitest'
import { createMockNodes, ZONES } from '../data/mockGrid.js'
import { describeStateCounts, threadStates } from './weave.js'

const nodes = createMockNodes()

describe('threadStates', () => {
  it.each(ZONES)('gives zone $id one thread per node', (zone) => {
    const inZone = nodes.filter((node) => node.zone === zone.id)
    expect(threadStates(inZone)).toHaveLength(inZone.length)
  })

  it('groups threads by state in the state list order', () => {
    const order = ['GENERATING', 'CHARGING', 'DISCHARGING', 'IDLE', 'FAULT']
    const threads = threadStates(nodes)
    const groups = threads.filter((state, i) => state !== threads[i - 1])
    expect(groups).toEqual(order.filter((state) => threads.includes(state)))
  })

  it('keeps the number of threads in each state', () => {
    const threads = threadStates([{ state: 'IDLE' }, { state: 'GENERATING' }, { state: 'IDLE' }])
    expect(threads).toEqual(['GENERATING', 'IDLE', 'IDLE'])
  })
})

describe('describeStateCounts', () => {
  it('lists each state with nodes, and leaves out empty ones', () => {
    const list = [{ state: 'IDLE' }, { state: 'FAULT' }, { state: 'IDLE' }]
    expect(describeStateCounts(list)).toBe('2 idle, 1 fault')
  })

  it('says when there are no nodes', () => {
    expect(describeStateCounts([])).toBe('no nodes')
  })
})

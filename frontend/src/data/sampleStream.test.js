import { describe, expect, it } from 'vitest'
import { readNode } from '../lib/gridMessages.js'
import { createMockNodes } from './mockGrid.js'
import { createSampleUpdate } from './sampleStream.js'

describe('createSampleUpdate', () => {
  it('changes 20 different nodes, all in the real message format', () => {
    let nodes = createMockNodes()
    // Run many ticks, feeding each result back in, as the app does.
    for (let tick = 0; tick < 200; tick++) {
      const message = createSampleUpdate(nodes)
      expect(message.type).toBe('NODE_UPDATES')
      expect(new Set(message.nodes.map((node) => node.nodeId)).size).toBe(20)
      for (const node of message.nodes) expect(readNode(node)).toEqual(node)
      const changed = new Map(message.nodes.map((node) => [node.nodeId, node]))
      nodes = nodes.map((node) => changed.get(node.nodeId) ?? node)
    }
  })
})

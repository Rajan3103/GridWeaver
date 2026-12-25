import { describe, expect, it } from 'vitest'
import { reconnectDelay } from './useGridSocket.js'

describe('reconnectDelay', () => {
  it('waits 1, 2, 4 and 8 seconds, then every 15 seconds', () => {
    expect([0, 1, 2, 3, 4, 5, 20].map(reconnectDelay)).toEqual([
      1000, 2000, 4000, 8000, 15000, 15000, 15000,
    ])
  })
})

import { describe, expect, it } from 'vitest'
import { describeUpdateAge } from './updateAge.js'

const now = 1_000_000

describe('describeUpdateAge', () => {
  it('says how long ago the last update was', () => {
    expect(describeUpdateAge(now - 400, now)).toEqual({ text: 'Updated just now', stale: false })
    expect(describeUpdateAge(now - 2000, now)).toEqual({ text: 'Updated 2 s ago', stale: false })
    expect(describeUpdateAge(now - 9999, now).text).toBe('Updated 9 s ago')
  })

  it('warns after 10 seconds without an update', () => {
    expect(describeUpdateAge(now - 10_000, now)).toEqual({ text: 'No updates for 10 s', stale: true })
    expect(describeUpdateAge(now - 125_000, now).text).toBe('No updates for 2 min')
    expect(describeUpdateAge(now - 7_200_000, now).text).toBe('No updates for 2 h')
  })

  it('waits quietly at first, then warns if nothing ever arrives', () => {
    expect(describeUpdateAge(null, now, now - 3000)).toEqual({ text: 'Waiting for updates', stale: false })
    expect(describeUpdateAge(null, now, now - 12_000)).toEqual({ text: 'No updates for 12 s', stale: true })
  })
})

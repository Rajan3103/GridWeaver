import L from 'leaflet'
import { STATES } from './states.js'

// Marker size in screen pixels: half the width or height of the shape.
const SIZE = { SOLAR: 7, BATTERY: 9 }
// A selected marker is drawn this much larger, inside a highlight ring.
const SELECTED_SCALE = 1.5
const RING_GAP = 3
// How see-through a dimmed marker is (1 is solid).
const DIMMED_ALPHA = 0.2

// Battery proportions, as fractions of the size.
const BATTERY_WIDTH = 1.1
const BATTERY_BODY_HEIGHT = 1.6
const BATTERY_CAP_HEIGHT = 0.25

// Reads theme colours from theme.css, so they are not repeated here.
const themeColors = new Map()
function themeColor(name) {
  if (!themeColors.has(name)) {
    themeColors.set(name, getComputedStyle(document.documentElement).getPropertyValue(name).trim())
  }
  return themeColors.get(name)
}

// A map marker for one solar panel or battery.
// It is drawn on Leaflet's shared canvas rather than as its own HTML element,
// so the map can show thousands of nodes without slowing down.
export const NodeMarker = L.CircleMarker.extend({
  initialize(node, options) {
    L.CircleMarker.prototype.initialize.call(this, [node.lat, node.lng], {
      radius: SIZE[node.type],
      weight: 2, // gives Leaflet room around the shape when it redraws
      ...options,
    })
    this._node = node
    this._display = { selected: false, dimmed: false }
  },

  // Updates this marker with new data for the same node, then redraws it.
  setNode(node) {
    const previous = this._node
    if (node === previous) return this
    this._node = node

    if (node.type !== previous.type) this._updateRadius()

    if (node.lat !== previous.lat || node.lng !== previous.lng) {
      this.setLatLng([node.lat, node.lng]) // also redraws
    } else {
      this.redraw()
    }
    return this
  },

  getNode() {
    return this._node
  },

  // selected: drawn larger with a ring. dimmed: drawn faintly.
  setDisplay({ selected, dimmed }) {
    if (selected === this._display.selected && dimmed === this._display.dimmed) return this
    const sizeChanged = selected !== this._display.selected
    this._display = { selected, dimmed }
    if (sizeChanged) {
      this._updateRadius() // also redraws
    } else {
      this.redraw()
    }
    return this
  },

  getDisplay() {
    return this._display
  },

  // Size of the shape itself, without the ring.
  _shapeSize() {
    return SIZE[this._node.type] * (this._display.selected ? SELECTED_SCALE : 1)
  },

  // Leaflet uses the radius to know which area to redraw and where clicks land,
  // so it must include the ring when the marker is selected.
  _updateRadius() {
    const size = this._shapeSize()
    this.setRadius(this._display.selected ? size + RING_GAP + 2 : size)
  },

  // Leaflet calls this whenever the marker needs drawing.
  _updatePath() {
    const renderer = this._renderer
    if (!(renderer instanceof L.Canvas)) {
      throw new Error('NodeMarker must be drawn with a Leaflet canvas renderer')
    }
    if (!renderer._drawing || this._empty()) return

    const ctx = renderer._ctx
    const { x, y } = this._point
    const node = this._node
    const size = this._shapeSize()

    ctx.save()
    // Other shapes on this canvas, such as dashed lines, can leave settings
    // behind. Reset them so every marker is drawn solid.
    ctx.setLineDash([])
    ctx.globalAlpha = this._display.dimmed ? DIMMED_ALPHA : 1
    ctx.lineJoin = 'round'

    if (this._display.selected) drawSelectedRing(ctx, x, y, size + RING_GAP)

    if (node.type === 'SOLAR') {
      drawSolar(ctx, x, y, size, node)
    } else {
      drawBattery(ctx, x, y, size, node)
    }

    if (node.state === 'FAULT') {
      drawFaultCross(ctx, x, y, size * 0.45)
    }
    ctx.restore()
  },
})

function stateColor(node) {
  return STATES[node.state]?.color ?? STATES.IDLE.color
}

// Selected: a white disc with a turmeric ring behind the shape.
function drawSelectedRing(ctx, x, y, r) {
  ctx.beginPath()
  ctx.arc(x, y, r, 0, Math.PI * 2)
  ctx.fillStyle = '#ffffff'
  ctx.fill()
  ctx.lineWidth = 3
  ctx.strokeStyle = themeColor('--color-turmeric')
  ctx.stroke()
  ctx.lineWidth = 1
  ctx.strokeStyle = themeColor('--color-peacock')
  ctx.beginPath()
  ctx.arc(x, y, r + 2, 0, Math.PI * 2)
  ctx.stroke()
}

// Solar panel: a diamond filled with its state colour.
function drawSolar(ctx, x, y, r, node) {
  ctx.beginPath()
  ctx.moveTo(x, y - r)
  ctx.lineTo(x + r, y)
  ctx.lineTo(x, y + r)
  ctx.lineTo(x - r, y)
  ctx.closePath()
  ctx.fillStyle = stateColor(node)
  ctx.fill()
  ctx.lineWidth = 1.25
  ctx.strokeStyle = themeColor('--color-peacock')
  ctx.stroke()
}

// Battery: an upright cell, filled from the bottom up to its charge level.
function drawBattery(ctx, x, y, r, node) {
  const width = r * BATTERY_WIDTH
  const bodyHeight = r * BATTERY_BODY_HEIGHT
  const capHeight = r * BATTERY_CAP_HEIGHT
  const left = x - width / 2
  const bodyTop = y - (bodyHeight - capHeight) / 2
  const bottom = bodyTop + bodyHeight

  // Empty part of the cell
  ctx.fillStyle = '#ffffff'
  ctx.fillRect(left, bodyTop, width, bodyHeight)

  // Charged part, from the bottom up
  const level = Math.min(Math.max(node.chargePct ?? 0, 0), 100) / 100
  ctx.fillStyle = stateColor(node)
  ctx.fillRect(left, bottom - bodyHeight * level, width, bodyHeight * level)

  // Outline and the small terminal on top
  ctx.lineWidth = 1.25
  ctx.strokeStyle = themeColor('--color-peacock')
  ctx.strokeRect(left, bodyTop, width, bodyHeight)
  ctx.fillStyle = themeColor('--color-peacock')
  ctx.fillRect(x - width / 4, bodyTop - capHeight, width / 2, capHeight)
}

// Fault: a white cross with a dark edge, so it shows on any colour.
// This means a fault can be seen without relying on colour alone.
function drawFaultCross(ctx, x, y, size) {
  ctx.beginPath()
  ctx.moveTo(x - size, y - size)
  ctx.lineTo(x + size, y + size)
  ctx.moveTo(x + size, y - size)
  ctx.lineTo(x - size, y + size)
  ctx.lineCap = 'round'
  ctx.lineWidth = 3.5
  ctx.strokeStyle = themeColor('--color-peacock')
  ctx.stroke()
  ctx.lineWidth = 1.75
  ctx.strokeStyle = '#ffffff'
  ctx.stroke()
}

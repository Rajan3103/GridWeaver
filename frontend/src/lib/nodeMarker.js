import L from 'leaflet'
import { STATES } from './states.js'

// Marker size in screen pixels: half the width or height of the shape.
const RADIUS = { SOLAR: 7, BATTERY: 9 }

// Battery proportions, as fractions of the radius.
const BATTERY_WIDTH = 1.1
const BATTERY_BODY_HEIGHT = 1.6
const BATTERY_CAP_HEIGHT = 0.25

// Reads a theme colour from theme.css, so colours are not repeated here.
let outlineColor
function getOutlineColor() {
  outlineColor ??= getComputedStyle(document.documentElement).getPropertyValue('--color-peacock').trim()
  return outlineColor
}

// A map marker for one solar panel or battery.
// It is drawn on Leaflet's shared canvas rather than as its own HTML element,
// so the map can show thousands of nodes without slowing down.
export const NodeMarker = L.CircleMarker.extend({
  initialize(node, options) {
    L.CircleMarker.prototype.initialize.call(this, [node.lat, node.lng], {
      radius: RADIUS[node.type],
      weight: 2, // gives Leaflet room around the shape when it redraws
      interactive: false, // nothing happens on click yet
      ...options,
    })
    this._node = node
  },

  // Updates this marker with new data for the same node, then redraws it.
  setNode(node) {
    const previous = this._node
    if (node === previous) return this
    this._node = node

    if (node.type !== previous.type) this.setRadius(RADIUS[node.type])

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

    ctx.save()
    // Other shapes on this canvas, such as dashed lines, can leave settings
    // behind. Reset them so every marker is drawn solid and fully opaque.
    ctx.setLineDash([])
    ctx.globalAlpha = 1
    ctx.lineJoin = 'round'

    if (node.type === 'SOLAR') {
      drawSolar(ctx, x, y, this._radius, node)
    } else {
      drawBattery(ctx, x, y, this._radius, node)
    }

    if (node.state === 'FAULT') {
      drawFaultCross(ctx, x, y, this._radius * 0.45)
    }
    ctx.restore()
  },
})

function stateColor(node) {
  return STATES[node.state]?.color ?? STATES.IDLE.color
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
  ctx.strokeStyle = getOutlineColor()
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
  ctx.strokeStyle = getOutlineColor()
  ctx.strokeRect(left, bodyTop, width, bodyHeight)
  ctx.fillStyle = getOutlineColor()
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
  ctx.strokeStyle = getOutlineColor()
  ctx.stroke()
  ctx.lineWidth = 1.75
  ctx.strokeStyle = '#ffffff'
  ctx.stroke()
}

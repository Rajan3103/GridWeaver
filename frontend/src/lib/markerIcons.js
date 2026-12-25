import { STATES } from './states.js'

// Draws the small pictures the map uses for nodes.
// The map asks for a picture by name, for example "BATTERY|CHARGING|76",
// and this file paints it on a canvas once. The map then reuses it for every
// node that looks the same, so thousands of nodes stay fast.

// Marker size in screen pixels: half the width or height of the shape.
const SIZE = { SOLAR: 7, BATTERY: 9 }
// A selected marker is drawn this much larger, inside a highlight ring.
const SELECTED_SCALE = 1.5
const RING_GAP = 3

// Battery proportions, as fractions of the size.
const BATTERY_WIDTH = 1.1
const BATTERY_BODY_HEIGHT = 1.6
const BATTERY_CAP_HEIGHT = 0.25

// The selected node's picture has the same name with this in front.
export const SELECTED_PREFIX = 'selected|'

// Reads theme colours from theme.css, so they are not repeated here.
const themeColors = new Map()
function themeColor(name) {
  if (!themeColors.has(name)) {
    themeColors.set(name, getComputedStyle(document.documentElement).getPropertyValue(name).trim())
  }
  return themeColors.get(name)
}

// Battery fill is drawn in steps of 5%. A step is less than one pixel on the icon,
// and it keeps the number of different pictures small when charges change all the time.
const CHARGE_STEP = 5

// The picture name for a node. Nodes that look the same share a name.
export function iconName(node) {
  const charge =
    node.type === 'BATTERY' ? Math.round(clampPct(node.chargePct) / CHARGE_STEP) * CHARGE_STEP : ''
  return `${node.type}|${node.state}|${charge}`
}

// Paints the picture with this name. Returns null for names this file does not know.
// pixelRatio draws extra pixels so the picture stays sharp on high-density screens.
export function drawIcon(name, pixelRatio = 2) {
  const selected = name.startsWith(SELECTED_PREFIX)
  const [type, state, charge] = name.slice(selected ? SELECTED_PREFIX.length : 0).split('|')
  if (!(type in SIZE) || !(state in STATES)) return null

  const node = { type, state, chargePct: charge === '' ? null : Number(charge) }
  const size = SIZE[type] * (selected ? SELECTED_SCALE : 1)
  // Half the picture's width: the shape or ring, plus room for line widths.
  const half = Math.ceil(selected ? size + RING_GAP + 4 : size + 2)

  const canvas = document.createElement('canvas')
  canvas.width = canvas.height = half * 2 * pixelRatio
  const ctx = canvas.getContext('2d')
  ctx.scale(pixelRatio, pixelRatio)
  ctx.lineJoin = 'round'

  if (selected) drawSelectedRing(ctx, half, half, size + RING_GAP)
  if (type === 'SOLAR') {
    drawSolar(ctx, half, half, size, node)
  } else {
    drawBattery(ctx, half, half, size, node)
  }
  if (state === 'FAULT') drawFaultCross(ctx, half, half, size * 0.45)

  return { image: ctx.getImageData(0, 0, canvas.width, canvas.height), pixelRatio }
}

function clampPct(value) {
  return Math.min(Math.max(value ?? 0, 0), 100)
}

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
  const level = clampPct(node.chargePct) / 100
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

// Draws key images (60 px tall PNGs) with @napi-rs/canvas. Item icons are not drawn yet: slots
// show the item's display name and count (see the README's follow-ups).
const { createCanvas } = require('@napi-rs/canvas')

const H = 60
const FONT = '"Segoe UI", "Helvetica Neue", Helvetica, Arial, sans-serif'
const C = {
    bg: '#14171a',
    track: '#2c3136',
    text: '#EEF2EE',
    muted: '#98A09A',
    dim: '#596059',
    sep: '#262b2f',
    select: '#F2D16B',
    ok: '#5DBB63',
    error: '#E5484D',
    health: '#E5484D',
    hunger: '#C98A3E',
    armor: '#A9B4C2',
    xp: '#7FD34E',
    air: '#58A6E0',
    warning: '#E8A33D',
    critical: '#FF5A5F',
}

function fitText(ctx, text, maxW, size, weight = '600') {
    let s = size
    ctx.font = `${weight} ${s}px ${FONT}`
    while (s > 8 && ctx.measureText(text).width > maxW) {
        s -= 1
        ctx.font = `${weight} ${s}px ${FONT}`
    }
    return s
}

/** Shortens text with an ellipsis until it fits at the current font. */
function ellipsize(ctx, text, maxW) {
    if (ctx.measureText(text).width <= maxW) return text
    let t = text
    while (t.length > 1 && ctx.measureText(t + '…').width > maxW) t = t.slice(0, -1)
    return t + '…'
}

function roundRect(ctx, x, y, w, h, r) {
    const rr = Math.min(r, w / 2, h / 2)
    ctx.beginPath()
    ctx.moveTo(x + rr, y)
    ctx.arcTo(x + w, y, x + w, y + h, rr)
    ctx.arcTo(x + w, y + h, x, y + h, rr)
    ctx.arcTo(x, y + h, x, y, rr)
    ctx.arcTo(x, y, x + w, y, rr)
    ctx.closePath()
}

function drawBar(ctx, x, y, w, h, pct, color) {
    ctx.fillStyle = C.track
    roundRect(ctx, x, y, w, h, h / 2)
    ctx.fill()
    if (pct != null && pct > 0) {
        ctx.fillStyle = color
        roundRect(ctx, x, y, Math.max(h, Math.min(1, pct / 100) * w), h, h / 2)
        ctx.fill()
    }
}

function newCanvas(width) {
    const w = Math.max(60, Math.round(width || 120))
    const canvas = createCanvas(w, H)
    const ctx = canvas.getContext('2d')
    ctx.fillStyle = C.bg
    ctx.fillRect(0, 0, w, H)
    ctx.textBaseline = 'alphabetic'
    return { canvas, ctx, w }
}

/** Label top-left, big value, optional small text top-right, optional bar along the bottom. */
function drawCell(ctx, x, w, cell) {
    const pad = w < 100 ? 6 : 9
    const innerW = w - pad * 2
    const narrow = w < 130
    const labelColor = cell.muted ? C.dim : C.muted
    ctx.textAlign = 'left'
    fitText(ctx, cell.label || '', narrow ? innerW : innerW * 0.55, 11, '700')
    ctx.fillStyle = cell.labelColor || labelColor
    ctx.fillText(cell.label || '', x + pad, 14)
    if (cell.small && !narrow) {
        ctx.textAlign = 'right'
        fitText(ctx, cell.small, innerW * 0.45 - 4, 11, '600')
        ctx.fillStyle = labelColor
        ctx.fillText(cell.small, x + w - pad, 14)
    }
    ctx.textAlign = 'left'
    const big = cell.big || ''
    fitText(ctx, big, innerW, cell.bigSize || (cell.bar != null ? 24 : 26), '800')
    ctx.fillStyle = cell.muted ? C.dim : (cell.bigColor || C.text)
    ctx.fillText(ellipsize(ctx, big, innerW), x + pad, cell.bar != null ? 41 : 44)
    if (narrow && cell.small) {
        fitText(ctx, cell.small, innerW, 10, '600')
        ctx.fillStyle = labelColor
        ctx.fillText(ellipsize(ctx, cell.small, innerW), x + pad, 55)
    }
    if (cell.bar != null) drawBar(ctx, x + pad, 49, innerW, 5, cell.bar, cell.barColor || C.text)
}

function renderMeter(width, model) {
    const { canvas, ctx, w } = newCanvas(width)
    drawCell(ctx, 0, w, {
        label: model.label, big: model.big, small: model.small, muted: model.muted,
        bar: model.pct == null ? 0 : model.pct, barColor: C[model.color] || C.text,
    })
    return canvas.toDataURL('image/png')
}

function renderInfo(width, model) {
    const { canvas, ctx, w } = newCanvas(width)
    drawCell(ctx, 0, w, model)
    return canvas.toDataURL('image/png')
}

function renderStatus(width, model) {
    const { canvas, ctx, w } = newCanvas(width)
    const color = model.tone === 'ok' ? C.ok : model.tone === 'error' ? C.error : C.muted
    ctx.fillStyle = color
    ctx.beginPath()
    ctx.arc(w - 12, 12, 5, 0, Math.PI * 2)
    ctx.fill()
    drawCell(ctx, 0, w, { label: 'MINECRAFT', big: model.big, small: '', bigColor: model.tone === 'error' ? C.error : C.text })
    const pad = w < 100 ? 6 : 9
    fitText(ctx, model.small || '', w - pad * 2, 11, '600')
    ctx.fillStyle = C.muted
    ctx.textAlign = 'left'
    ctx.fillText(ellipsize(ctx, model.small || '', w - pad * 2), pad, 56)
    return canvas.toDataURL('image/png')
}

function renderAction(width, label, sub, flash) {
    const { canvas, ctx, w } = newCanvas(width)
    if (flash) {
        ctx.strokeStyle = flash === 'ok' ? C.ok : C.error
        ctx.lineWidth = 3
        roundRect(ctx, 1.5, 1.5, w - 3, H - 3, 8)
        ctx.stroke()
    }
    drawCell(ctx, 0, w, { label: sub || 'ACTION', big: label || 'Action', small: '' })
    return canvas.toDataURL('image/png')
}

/** One slot cell; a gold frame marks the selected hotbar slot, a thin bar shows durability. */
function drawSlot(ctx, x, w, model, bigSize) {
    if (model.selected) {
        ctx.strokeStyle = C.select
        ctx.lineWidth = 2
        roundRect(ctx, x + 2, 2, w - 4, H - 4, 6)
        ctx.stroke()
    }
    drawCell(ctx, x, w, {
        label: model.label, big: model.big, small: model.small, muted: model.empty, bigSize,
        labelColor: model.selected ? C.select : null,
        bar: model.durabilityPct, barColor: model.durabilityPct != null && model.durabilityPct < 25 ? C.critical : C.ok,
    })
}

function renderSlot(width, model) {
    const { canvas, ctx, w } = newCanvas(width)
    drawSlot(ctx, 0, w, model)
    return canvas.toDataURL('image/png')
}

/** All nine hotbar slots side by side. */
function renderHotbar(width, models) {
    const { canvas, ctx, w } = newCanvas(width)
    const cw = w / models.length
    models.forEach((m, i) => {
        const x = Math.round(i * cw)
        const nx = Math.round((i + 1) * cw)
        // One size for all nine, so the row reads evenly.
        drawSlot(ctx, x, nx - x, { ...m, label: String(i + 1) }, 15)
        if (i > 0) {
            ctx.fillStyle = C.sep
            ctx.fillRect(x, 8, 1, H - 16)
        }
    })
    return canvas.toDataURL('image/png')
}

module.exports = { renderMeter, renderInfo, renderStatus, renderAction, renderSlot, renderHotbar }

const { plugin, logger } = require('@eniac/flexdesigner')
const { MinecraftLink } = require('./link')
const { meterModel, infoModel, slotModel, statusModel, METERS } = require('./format')
const { renderMeter, renderInfo, renderStatus, renderAction, renderSlot, renderHotbar } = require('./render')

const UUID = 'com.micatechnologies.flexbarminecraft'
const DEFAULT_PORT = 47110
const INFO_KINDS = ['coords', 'facing', 'biome', 'dimension', 'time', 'weather']
const FLASH_MS = 600

// cid -> what the key is. One library entry per metric, so the key id decides what it shows.
const KINDS = { [`${UUID}.status`]: { type: 'status' }, [`${UUID}.action`]: { type: 'action' },
    [`${UUID}.slot`]: { type: 'slot' }, [`${UUID}.hotbar`]: { type: 'hotbar' } }
for (const m of Object.keys(METERS)) KINDS[`${UUID}.${m}`] = { type: 'meter', metric: m }
for (const k of INFO_KINDS) KINDS[`${UUID}.${k}`] = { type: 'info', kind: k }

function kindOf(key) {
    return key && KINDS[key.cid]
}

const state = {
    config: { port: DEFAULT_PORT },
    keys: new Map(),      // serialNumber -> Map(uid -> key)
    lastImage: new Map(), // `${sn}:${uid}` -> data URL last sent
    flash: new Map(),     // `${sn}:${uid}` -> 'ok' | 'error' while a press result shows
}

const link = new MinecraftLink({ port: DEFAULT_PORT, clientName: 'flexbar-minecraft-plugin' })

// ---------- drawing ----------

const ACTION_SUB = { command: 'COMMAND', key: 'KEY', hotbar: 'HOTBAR', scroll: 'HOTBAR' }

function actionLabel(data) {
    if (data.label) return data.label
    switch (data.actionType) {
        case 'key': return data.key || 'Key'
        case 'hotbar': return `Slot ${(Number(data.slot) || 0) + 1}`
        case 'scroll': return Number(data.delta) < 0 ? 'Prev slot' : 'Next slot'
        default: return data.command || 'Command'
    }
}

function imageFor(sn, key) {
    const k = kindOf(key)
    const s = link.state
    const data = key.data || {}
    switch (k.type) {
        case 'status': return renderStatus(key.width, statusModel(link, s))
        case 'meter': return renderMeter(key.width, meterModel(k.metric, s))
        case 'info': return renderInfo(key.width, infoModel(k.kind, s))
        case 'slot': return renderSlot(key.width, slotModel(clampSlot(data.slot, 35), s))
        case 'hotbar': return renderHotbar(key.width, [0, 1, 2, 3, 4, 5, 6, 7, 8].map((i) => slotModel(i, s)))
        case 'action': return renderAction(key.width, actionLabel(data), ACTION_SUB[data.actionType] || 'COMMAND',
            state.flash.get(`${sn}:${key.uid}`))
        default: return null
    }
}

function clampSlot(v, max) {
    const n = Math.floor(Number(v))
    return Number.isFinite(n) ? Math.max(0, Math.min(max, n)) : 0
}

// SDK timeout errors embed the whole request payload (a PNG), so keep log lines short.
function short(e) {
    const m = String((e && e.message) || e)
    return m.length > 200 ? m.slice(0, 200) + '…' : m
}

let drawing = null
let drawAgain = false
let drawForce = false

/** Redraw every key. Calls made while a pass is running fold into one follow-up pass. */
async function drawAll(force = false) {
    drawForce = drawForce || force
    if (drawing) {
        drawAgain = true
        return drawing
    }
    drawing = (async () => {
        do {
            drawAgain = false
            const f = drawForce
            drawForce = false
            await drawPass(f)
        } while (drawAgain)
    })()
    try { await drawing } finally { drawing = null }
}

async function drawPass(force) {
    for (const [sn, keys] of state.keys) {
        for (const key of keys.values()) {
            const id = `${sn}:${key.uid}`
            try {
                const png = imageFor(sn, key)
                if (!png || (!force && state.lastImage.get(id) === png)) continue
                state.lastImage.set(id, png)
                await plugin.draw(sn, key, 'base64', png)
            } catch (e) {
                state.lastImage.delete(id)
                logger.error(`Draw failed for key ${key.cid}/${key.uid}: ${short(e)}`)
            }
        }
    }
}

link.on('state', () => drawAll())
link.on('status', () => {
    logger.info(`Minecraft link ${link.connected ? 'connected' : 'disconnected'}${link.hello ? ` (${link.hello.minecraft} ${link.hello.loader})` : ''}`)
    drawAll()
})
link.on('protocolError', (m) => logger.warn(`Mod reported ${m.error}: ${m.message}`))

// ---------- presses ----------

function actionFor(key) {
    const k = kindOf(key)
    const data = key.data || {}
    switch (k.type) {
        case 'slot': return { action: 'slot', slot: clampSlot(data.slot, 35) }
        case 'hotbar': return { action: 'hotbar_scroll', delta: 1 }
        case 'action':
            switch (data.actionType) {
                case 'key': return data.key ? { action: 'key', key: String(data.key).trim() } : null
                case 'hotbar': return { action: 'hotbar', slot: clampSlot(data.slot, 8) }
                case 'scroll': return { action: 'hotbar_scroll', delta: Number(data.delta) < 0 ? -1 : 1 }
                default: return data.command ? { action: 'chat', command: String(data.command) } : null
            }
        default: return null
    }
}

async function flash(sn, key, result) {
    const id = `${sn}:${key.uid}`
    state.flash.set(id, result)
    await drawAll()
    setTimeout(() => {
        state.flash.delete(id)
        drawAll()
    }, FLASH_MS)
}

// ---------- events ----------

plugin.on('plugin.alive', async (payload) => {
    const sn = payload.serialNumber
    const map = new Map()
    for (const key of payload.keys || []) {
        if (kindOf(key)) map.set(key.uid, key)
    }
    state.keys.set(sn, map)
    for (const id of [...state.lastImage.keys()]) if (id.startsWith(`${sn}:`)) state.lastImage.delete(id)
    logger.info(`Keys alive on ${sn}: ${map.size}`)
    await drawAll(true)
})

plugin.on('plugin.dead', (payload) => {
    const sn = payload && payload.serialNumber
    if (sn) state.keys.delete(sn)
})

plugin.on('device.status', (devices) => {
    for (const d of devices || []) {
        if (d.status === 'disconnected') state.keys.delete(d.serialNumber)
    }
})

plugin.on('plugin.data', async (payload) => {
    const sn = payload.serialNumber
    const key = payload.data && payload.data.key
    const k = kindOf(key)
    if (!k) return
    // Keep the registry in step with the latest key settings.
    const map = state.keys.get(sn) || new Map()
    map.set(key.uid, key)
    state.keys.set(sn, map)

    if (k.type === 'status') {
        link.reconnectNow()
        return { status: 'success', message: 'Reconnecting' }
    }
    const action = actionFor(key)
    if (!action) {
        drawAll(true)
        return { status: 'success', message: 'Nothing to do' }
    }
    const result = await link.action(action)
    if (k.type === 'action') flash(sn, key, result.ok ? 'ok' : 'error')
    if (!result.ok) {
        logger.warn(`Action ${action.action} failed: ${result.error}`)
        return { status: 'error', message: result.error }
    }
    return { status: 'success', message: 'Sent' }
})

plugin.on('plugin.config.updated', (payload) => {
    applyConfig(payload)
})

// The docs show the config wrapped as { config: {...} }; the SDK types it as the bare object.
function applyConfig(payload) {
    const cfg = payload && typeof payload === 'object' && payload.config && typeof payload.config === 'object'
        ? payload.config : payload
    if (cfg && typeof cfg === 'object') {
        const port = Math.floor(Number(cfg.port))
        state.config = { port: port >= 1024 && port <= 65535 ? port : DEFAULT_PORT }
        link.setPort(state.config.port)
    }
}

plugin.start()

// plugin.start() connects asynchronously, so retry until the socket is open.
;(async () => {
    for (let attempt = 1; attempt <= 20; attempt++) {
        try {
            applyConfig(await plugin.getConfig())
            break
        } catch (e) {
            if (attempt === 20) logger.warn(`Could not load plugin config, using defaults: ${short(e)}`)
            await new Promise((r) => setTimeout(r, 500))
        }
    }
    link.start()
})()

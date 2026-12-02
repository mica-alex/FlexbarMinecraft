// WebSocket client for the Flexbar Minecraft mod. Reconnects with exponential backoff, tracks the
// last state snapshot and turns actions into request/response pairs matched by id.
const { EventEmitter } = require('node:events')
const WebSocket = require('ws')

const PROTOCOL = 1
const MIN_BACKOFF_MS = 1000
const MAX_BACKOFF_MS = 15000
const ACTION_TIMEOUT_MS = 3000

class MinecraftLink extends EventEmitter {
    /**
     * @param {{port: number, host?: string, clientName?: string, WebSocketImpl?: any}} opts
     */
    constructor(opts) {
        super()
        this.host = opts.host || '127.0.0.1'
        this.port = opts.port
        this.clientName = opts.clientName || 'flexbar-plugin'
        this.WebSocketImpl = opts.WebSocketImpl || WebSocket
        this.ws = null
        this.connected = false
        this.hello = null
        this.state = null
        this.lastError = null
        this.backoff = MIN_BACKOFF_MS
        this.retryTimer = null
        this.stopped = true
        this.nextId = 1
        this.pending = new Map() // id -> {resolve, timer}
    }

    start() {
        this.stopped = false
        this._connect()
    }

    stop() {
        this.stopped = true
        clearTimeout(this.retryTimer)
        if (this.ws) this.ws.terminate()
    }

    /** Change the port and reconnect at once. */
    setPort(port) {
        if (port === this.port) return
        this.port = port
        this.reconnectNow()
    }

    reconnectNow() {
        clearTimeout(this.retryTimer)
        this.backoff = MIN_BACKOFF_MS
        if (this.ws) this.ws.terminate()
        else if (!this.stopped) this._connect()
    }

    _connect() {
        if (this.stopped) return
        const ws = new this.WebSocketImpl(`ws://${this.host}:${this.port}`, { handshakeTimeout: 3000 })
        this.ws = ws
        ws.on('open', () => {
            this.connected = true
            this.lastError = null
            this.backoff = MIN_BACKOFF_MS
            ws.send(JSON.stringify({ type: 'hello', protocol: PROTOCOL, client: this.clientName }))
            this.emit('status')
        })
        ws.on('message', (data) => this._onMessage(String(data)))
        ws.on('error', (e) => {
            this.lastError = e && e.code === 'ECONNREFUSED' ? 'no game' : ((e && (e.code || e.message)) || 'error')
        })
        ws.on('close', () => {
            const wasConnected = this.connected
            this.connected = false
            this.hello = null
            this.state = null
            this.ws = null
            for (const [, p] of this.pending) {
                clearTimeout(p.timer)
                p.resolve({ ok: false, error: 'disconnected' })
            }
            this.pending.clear()
            if (wasConnected) this.emit('state', null)
            this.emit('status')
            if (!this.stopped) {
                const delay = this.backoff
                this.backoff = Math.min(MAX_BACKOFF_MS, this.backoff * 2)
                this.retryTimer = setTimeout(() => this._connect(), delay)
            }
        })
    }

    _onMessage(text) {
        let m
        try { m = JSON.parse(text) } catch { return }
        switch (m.type) {
            case 'hello':
                this.hello = m
                if (m.protocol !== PROTOCOL) this.lastError = `protocol ${m.protocol}`
                this.emit('status')
                break
            case 'state':
                this.state = m
                this.emit('state', m)
                break
            case 'result': {
                const p = this.pending.get(m.id)
                if (p) {
                    clearTimeout(p.timer)
                    this.pending.delete(m.id)
                    p.resolve({ ok: !!m.ok, error: m.error })
                }
                break
            }
            case 'error':
                this.emit('protocolError', m)
                break
            default:
                break
        }
    }

    /**
     * Send an action and wait for its result.
     * @param {object} fields e.g. {action: 'hotbar', slot: 3}
     * @returns {Promise<{ok: boolean, error?: string}>}
     */
    action(fields) {
        if (!this.connected || !this.ws) return Promise.resolve({ ok: false, error: 'not_connected' })
        const id = String(this.nextId++)
        return new Promise((resolve) => {
            const timer = setTimeout(() => {
                this.pending.delete(id)
                resolve({ ok: false, error: 'timeout' })
            }, ACTION_TIMEOUT_MS)
            this.pending.set(id, { resolve, timer })
            this.ws.send(JSON.stringify({ type: 'action', id, ...fields }))
        })
    }
}

module.exports = { MinecraftLink, PROTOCOL }

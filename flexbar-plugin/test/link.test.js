const test = require('node:test')
const assert = require('node:assert')
const { WebSocketServer } = require('ws')
const { MinecraftLink } = require('../src/link')

function once(emitter, event) {
    return new Promise((resolve) => emitter.once(event, resolve))
}

test('link says hello, receives state and matches action results', async () => {
    const server = new WebSocketServer({ host: '127.0.0.1', port: 0 })
    await once(server, 'listening')
    const port = server.address().port
    const seen = []
    let sawHello
    const helloArrived = new Promise((r) => { sawHello = r })
    server.on('connection', (ws) => {
        ws.send(JSON.stringify({ type: 'hello', protocol: 1, minecraft: '1.20.1', loader: 'forge' }))
        ws.send(JSON.stringify({ type: 'state', seq: 1, inWorld: false }))
        ws.on('message', (data) => {
            const m = JSON.parse(String(data))
            seen.push(m)
            if (m.type === 'hello') sawHello()
            if (m.type === 'action') ws.send(JSON.stringify({ type: 'result', id: m.id, ok: m.slot !== 99, error: m.slot === 99 ? 'bad_slot' : undefined }))
        })
    })

    const link = new MinecraftLink({ port })
    const gotState = once(link, 'state')
    link.start()
    const state = await gotState
    assert.strictEqual(state.seq, 1)
    assert.strictEqual(link.connected, true)
    assert.strictEqual(link.hello.minecraft, '1.20.1')
    await helloArrived
    assert.deepStrictEqual(seen[0], { type: 'hello', protocol: 1, client: 'flexbar-plugin' })

    assert.deepStrictEqual(await link.action({ action: 'hotbar', slot: 3 }), { ok: true, error: undefined })
    assert.deepStrictEqual(await link.action({ action: 'hotbar', slot: 99 }), { ok: false, error: 'bad_slot' })

    link.stop()
    await new Promise((r) => server.close(r))
})

test('link reports not_connected and retries when no game is listening', async () => {
    const link = new MinecraftLink({ port: 1 })
    link.start()
    assert.deepStrictEqual(await link.action({ action: 'hotbar', slot: 0 }), { ok: false, error: 'not_connected' })
    await once(link, 'status')
    assert.strictEqual(link.connected, false)
    assert.ok(link.retryTimer, 'a reconnect is scheduled')
    link.stop()
})

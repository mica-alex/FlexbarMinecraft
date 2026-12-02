const test = require('node:test')
const assert = require('node:assert')
const { meterModel, infoModel, slotModel, statusModel, prettyId, clockFromTicks } = require('../src/format')

const STATE = {
    type: 'state', seq: 3, inWorld: true, screenOpen: false,
    player: { name: 'Dev', health: 7, maxHealth: 20, absorption: 4, food: 18, saturation: 2.5, armor: 12,
        xpLevel: 30, xpProgress: 0.456, air: 120, maxAir: 300, gameMode: 'survival' },
    world: { x: 10.5, y: 64, z: -3.2, blockX: 10, blockY: 64, blockZ: -4, yaw: 181, pitch: 0, facing: 'north',
        biome: 'minecraft:dark_forest', dimension: 'minecraft:the_nether', timeOfDay: 18000, day: 4, weather: 'rain' },
    inventory: { selected: 2, slots: Object.assign(new Array(36).fill(null), {
        2: { id: 'minecraft:diamond_pickaxe', name: 'Diamond Pickaxe', count: 1, damage: 1400, maxDamage: 1561 },
        20: { id: 'minecraft:torch', name: 'Torch', count: 64 },
    }), offhand: null },
}

test('meters read the player section', () => {
    const h = meterModel('health', STATE)
    assert.strictEqual(h.big, '7+4')
    assert.strictEqual(h.pct, 35)
    assert.strictEqual(h.color, 'warning')
    assert.strictEqual(meterModel('xp', STATE).big, 'Lv 30')
    assert.strictEqual(meterModel('xp', STATE).small, '45%')
    assert.strictEqual(meterModel('air', STATE).big, '4')
    assert.strictEqual(meterModel('armor', STATE).pct, 60)
})

test('meters show -- outside a world', () => {
    const m = meterModel('health', { inWorld: false })
    assert.strictEqual(m.big, '--')
    assert.strictEqual(m.muted, true)
    assert.strictEqual(meterModel('hunger', null).big, '--')
})

test('info keys format the world section', () => {
    assert.strictEqual(infoModel('coords', STATE).big, '10 64 -4')
    assert.strictEqual(infoModel('biome', STATE).big, 'Dark Forest')
    assert.strictEqual(infoModel('dimension', STATE).big, 'The Nether')
    assert.strictEqual(infoModel('facing', STATE).big, 'North')
    assert.strictEqual(infoModel('time', STATE).big, '00:00')
    assert.strictEqual(infoModel('time', STATE).small, 'day 5 · night')
    assert.strictEqual(infoModel('weather', STATE).big, 'Rain')
})

test('1.7.10 biome display names pass through', () => {
    assert.strictEqual(prettyId('Extreme Hills'), 'Extreme Hills')
})

test('clock maps ticks to wall time', () => {
    assert.strictEqual(clockFromTicks(0), '06:00')
    assert.strictEqual(clockFromTicks(6000), '12:00')
    assert.strictEqual(clockFromTicks(23999), '05:59')
})

test('slots show item, count, selection and durability', () => {
    const s = slotModel(2, STATE)
    assert.strictEqual(s.big, 'Diamond Pickaxe')
    assert.strictEqual(s.selected, true)
    assert.ok(s.durabilityPct > 10 && s.durabilityPct < 11)
    const t = slotModel(20, STATE)
    assert.strictEqual(t.small, '×64')
    assert.strictEqual(t.label, 'INV 20')
    assert.strictEqual(slotModel(5, STATE).big, 'empty')
})

test('status reflects the link', () => {
    assert.strictEqual(statusModel({ connected: false }, null).big, 'Offline')
    assert.strictEqual(statusModel({ connected: true, hello: { minecraft: '1.12.2', loader: 'forge' } }, { inWorld: false }).big, 'Menu')
    const s = statusModel({ connected: true, hello: { minecraft: '1.12.2', loader: 'forge' } }, STATE)
    assert.strictEqual(s.big, 'In world')
    assert.strictEqual(s.small, 'Dev · 1.12.2 forge')
})

// Renders every key against a sample state into ./preview/*.png, to check the drawing without
// FlexDesigner or a game. Usage: npm run preview
const fs = require('node:fs')
const path = require('node:path')
const { meterModel, infoModel, slotModel, statusModel } = require('../src/format')
const r = require('../src/render')

const state = {
    inWorld: true,
    player: { name: 'Dev', health: 7, maxHealth: 20, absorption: 0, food: 18, saturation: 2.5, armor: 12,
        xpLevel: 30, xpProgress: 0.45, air: 120, maxAir: 300 },
    world: { blockX: 120, blockY: 64, blockZ: -884, yaw: 181, facing: 'north', biome: 'minecraft:dark_forest',
        dimension: 'minecraft:overworld', timeOfDay: 13000, day: 4, weather: 'rain' },
    inventory: { selected: 2, slots: Object.assign(new Array(36).fill(null), {
        0: { id: 'minecraft:diamond_sword', name: 'Diamond Sword', count: 1, damage: 200, maxDamage: 1561 },
        1: { id: 'minecraft:bread', name: 'Bread', count: 12 },
        2: { id: 'minecraft:diamond_pickaxe', name: 'Diamond Pickaxe', count: 1, damage: 1400, maxDamage: 1561 },
        3: { id: 'minecraft:torch', name: 'Torch', count: 64 },
        20: { id: 'minecraft:ender_pearl', name: 'Ender Pearl', count: 3 },
    }) },
}

const out = path.join(__dirname, '..', 'preview')
fs.mkdirSync(out, { recursive: true })
function save(name, dataUrl) {
    fs.writeFileSync(path.join(out, `${name}.png`), Buffer.from(dataUrl.split(',')[1], 'base64'))
}

for (const m of ['health', 'hunger', 'armor', 'xp', 'air']) save(`meter-${m}`, r.renderMeter(180, meterModel(m, state)))
for (const k of ['coords', 'facing', 'biome', 'dimension', 'time', 'weather']) save(`info-${k}`, r.renderInfo(200, infoModel(k, state)))
save('status-ingame', r.renderStatus(200, statusModel({ connected: true, hello: { minecraft: '1.12.2', loader: 'forge' } }, state)))
save('status-offline', r.renderStatus(200, statusModel({ connected: false, lastError: 'no game' }, null)))
save('action', r.renderAction(140, '/time set day', 'COMMAND'))
save('slot-selected', r.renderSlot(140, slotModel(2, state)))
save('slot-inv', r.renderSlot(140, slotModel(20, state)))
save('hotbar', r.renderHotbar(800, [0, 1, 2, 3, 4, 5, 6, 7, 8].map((i) => slotModel(i, state))))
save('meter-offline', r.renderMeter(180, meterModel('health', null)))
console.log(`Wrote previews to ${out}`)

// Pure functions turning a protocol state message into what each key shows. No I/O, so the tests
// can cover them without FlexDesigner or a game.

const METERS = {
    health: {
        label: 'HEALTH',
        read: (s) => s.player && num(s.player.health) != null
            ? { value: s.player.health, max: num(s.player.maxHealth) || 20, extra: num(s.player.absorption) || 0 }
            : null,
        text: (v) => `${fmt1(v.value)}${v.extra > 0 ? `+${fmt1(v.extra)}` : ''}`,
        small: (v) => `of ${fmt1(v.max)}`,
        color: (pct) => (pct <= 25 ? 'critical' : pct <= 50 ? 'warning' : 'health'),
    },
    hunger: {
        label: 'HUNGER',
        read: (s) => s.player && num(s.player.food) != null
            ? { value: s.player.food, max: 20, extra: num(s.player.saturation) || 0 }
            : null,
        text: (v) => `${v.value}`,
        small: (v) => `sat ${fmt1(v.extra)}`,
        color: (pct) => (pct <= 30 ? 'critical' : pct <= 60 ? 'warning' : 'hunger'),
    },
    armor: {
        label: 'ARMOR',
        read: (s) => s.player && num(s.player.armor) != null ? { value: s.player.armor, max: 20 } : null,
        text: (v) => `${v.value}`,
        small: () => 'of 20',
        color: () => 'armor',
    },
    xp: {
        label: 'XP',
        read: (s) => s.player && num(s.player.xpLevel) != null
            ? { value: s.player.xpLevel, max: 1, progress: num(s.player.xpProgress) || 0 }
            : null,
        text: (v) => `Lv ${v.value}`,
        small: (v) => `${Math.floor(v.progress * 100)}%`,
        pct: (v) => v.progress * 100,
        color: () => 'xp',
    },
    air: {
        label: 'AIR',
        read: (s) => s.player && num(s.player.air) != null
            ? { value: s.player.air, max: num(s.player.maxAir) || 300 }
            : null,
        text: (v) => `${Math.ceil((Math.max(0, v.value) / v.max) * 10)}`,
        small: () => 'bubbles',
        color: (pct) => (pct <= 30 ? 'critical' : 'air'),
    },
}

function num(v) {
    return typeof v === 'number' && Number.isFinite(v) ? v : null
}

function fmt1(v) {
    return Number.isInteger(v) ? String(v) : v.toFixed(1)
}

/**
 * What a meter key shows.
 * @returns {{label, big, small, pct, color, muted}}
 */
function meterModel(metric, state) {
    const m = METERS[metric] || METERS.health
    const v = state && state.inWorld ? m.read(state) : null
    if (!v) return { label: m.label, big: '--', small: '', pct: null, color: 'dim', muted: true }
    const pct = m.pct ? m.pct(v) : (v.value / v.max) * 100
    const clamped = Math.max(0, Math.min(100, pct))
    return { label: m.label, big: m.text(v), small: m.small(v), pct: clamped, color: m.color(clamped), muted: false }
}

/** "minecraft:dark_forest" -> "Dark Forest"; names without a namespace are kept as given. */
function prettyId(id) {
    if (!id) return '--'
    const colon = id.indexOf(':')
    if (colon < 0) return id
    return id.slice(colon + 1).split(/[_/]/).filter(Boolean).map((w) => w[0].toUpperCase() + w.slice(1)).join(' ')
}

/** Minecraft day ticks (0 = 06:00) as a 24-hour clock. */
function clockFromTicks(ticks) {
    const minutes = Math.floor((((ticks + 6000) % 24000) / 1000) * 60)
    const hh = Math.floor(minutes / 60) % 24
    const mm = minutes % 60
    return `${String(hh).padStart(2, '0')}:${String(mm).padStart(2, '0')}`
}

function phase(ticks) {
    if (ticks < 12000) return 'day'
    if (ticks < 13800) return 'sunset'
    if (ticks < 22200) return 'night'
    return 'sunrise'
}

const AXIS = { north: '-Z', south: '+Z', east: '+X', west: '-X' }

/**
 * What an info key shows.
 * @returns {{label, big, small, muted}}
 */
function infoModel(kind, state) {
    const w = state && state.inWorld ? state.world : null
    const none = (label) => ({ label, big: '--', small: '', muted: true })
    switch (kind) {
        case 'coords':
            if (!w || num(w.blockX) == null) return none('XYZ')
            return { label: 'XYZ', big: `${w.blockX} ${w.blockY} ${w.blockZ}`, small: prettyId(w.dimension), muted: false }
        case 'facing':
            if (!w || !w.facing) return none('FACING')
            return { label: 'FACING', big: w.facing[0].toUpperCase() + w.facing.slice(1), small: `${AXIS[w.facing] || ''}  yaw ${Math.round(w.yaw)}`, muted: false }
        case 'biome':
            if (!w || !w.biome) return none('BIOME')
            return { label: 'BIOME', big: prettyId(w.biome), small: '', muted: false }
        case 'dimension':
            if (!w || !w.dimension) return none('DIMENSION')
            return { label: 'DIMENSION', big: prettyId(w.dimension), small: '', muted: false }
        case 'time':
            if (!w || num(w.timeOfDay) == null) return none('TIME')
            return { label: 'TIME', big: clockFromTicks(w.timeOfDay), small: `day ${w.day != null ? w.day + 1 : '?'} · ${phase(w.timeOfDay)}`, muted: false }
        case 'weather':
            if (!w) return none('WEATHER')
            return { label: 'WEATHER', big: w.weather === 'thunder' ? 'Thunder' : w.weather === 'rain' ? 'Rain' : 'Clear', small: '', muted: false }
        default:
            return none(String(kind).toUpperCase())
    }
}

/**
 * What an inventory slot key shows.
 * @returns {{label, big, small, selected, empty, durabilityPct}}
 */
function slotModel(slot, state) {
    const inv = state && state.inWorld ? state.inventory : null
    const label = slot < 9 ? `HOTBAR ${slot + 1}` : `INV ${slot}`
    if (!inv) return { label, big: '--', small: '', selected: false, empty: true, durabilityPct: null }
    const it = inv.slots && inv.slots[slot]
    const selected = slot === inv.selected
    if (!it) return { label, big: 'empty', small: '', selected, empty: true, durabilityPct: null }
    const durabilityPct = it.maxDamage ? Math.max(0, 100 - (it.damage / it.maxDamage) * 100) : null
    return { label, big: it.name || prettyId(it.id), small: it.count > 1 ? `×${it.count}` : '', selected, empty: false, durabilityPct }
}

/** Status key text. */
function statusModel(link, state) {
    if (!link.connected) return { big: 'Offline', small: link.lastError ? `retrying · ${link.lastError}` : 'waiting for game', tone: 'error' }
    const hello = link.hello || {}
    const version = [hello.minecraft, hello.loader].filter(Boolean).join(' ')
    if (!state || !state.inWorld) return { big: 'Menu', small: version || 'connected', tone: 'muted' }
    const name = state.player && state.player.name
    return { big: 'In world', small: [name, version].filter(Boolean).join(' · '), tone: 'ok' }
}

module.exports = { meterModel, infoModel, slotModel, statusModel, prettyId, clockFromTicks, METERS }

// Shared local-server client for the integration suites.
import assert from 'node:assert/strict'
import mineflayer from 'mineflayer'
import nbt from 'prismarine-nbt'

const HOST = process.env.MC_HOST ?? 'localhost'
const PORT = Number(process.env.MC_PORT ?? 25599)
const VERSION = process.env.MC_VERSION ?? '1.21.11'
export const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

const simple = (v) => (v && typeof v === 'object' && 'type' in v && 'value' in v ? nbt.simplify(v) : v)
export function plain(c) {
  c = simple(c)
  if (c == null) return ''
  if (typeof c === 'string') {
    try {
      return c.startsWith('{') || c.startsWith('"') ? plain(JSON.parse(c)) : c
    } catch {
      return c
    }
  }
  if (Array.isArray(c)) return c.map(plain).join('')
  return (c.text ?? c[''] ?? '') + (c.extra ?? []).map(plain).join('')
}

export class Player {
  constructor(name) {
    this.name = name
    this.messages = []
    this.windows = []
  }

  async join() {
    // No physics: the bots stand still, and through ViaBackwards their movement packets get them kicked
    this.bot = mineflayer.createBot({ host: HOST, port: PORT, version: VERSION, username: this.name, auth: 'offline', hideErrors: true, physicsEnabled: false })
    // A chat message another plugin reformatted arrives as "unsigned" content, which is what players see
    this.raw = []
    this.bot.on('message', (msg, position) => {
      if (position === 'game_info') return
      this.messages.push((msg.unsigned ?? msg).toString())
      this.raw.push(JSON.stringify((msg.unsigned ?? msg).json))
    })
    this.bot.on('windowOpen', (win) => this.windows.push(win))
    this.signs = []
    this.bot._client.on('open_sign_entity', (packet) => this.signs.push(packet))
    // Text above the hotbar; mineflayer ignores this packet
    this.actionBars = []
    this.bot._client.on('action_bar', (packet) => this.actionBars.push(plain(packet.text)))
    this.subtitles = []
    this.bot._client.on('set_title_subtitle', (packet) => this.subtitles.push(plain(packet.text)))
    this.sidebarAt = null
    this.scores = {}
    this.bot._client.on('scoreboard_score', (packet) => (this.scores[packet.itemName] = { value: packet.value, name: simple(packet.display_name) }))
    this.bot._client.on('scoreboard_display_objective', (packet) => packet.position === 1 && (this.sidebarAt ??= Date.now()))
    this.bot._client.on('declare_commands', (packet) => (this.commands = packet.nodes.map((n) => n.extraNodeData?.name).filter(Boolean)))
    this.bot.on('kicked', (reason) => console.log(`${this.name} kicked:`, JSON.stringify(reason)))
    await new Promise((resolve, reject) => {
      this.bot.once('spawn', () => {
        this.spawnAt = Date.now()
        resolve()
      })
      this.bot.once('error', reject)
      this.bot.once('end', (reason) => reject(new Error(`${this.name} disconnected: ${reason}`)))
    })
    await sleep(1000)
  }

  mark() {
    this.seen = this.messages.length
    this.windowsSeen = this.windows.length
    this.signsSeen = this.signs.length
    this.actionBarsSeen = this.actionBars.length
  }

  /** Waits for the server to open a sign editor, then types text on its first line (and second). */
  async answerSign(text, second = '', timeout = 5000) {
    const start = Date.now()
    while (this.signs.length <= (this.signsSeen ?? 0)) {
      if (Date.now() - start > timeout) throw new Error(`${this.name}: no sign opened`)
      await sleep(100)
    }
    const sign = this.signs.at(-1)
    this.mark()
    this.bot._client.write('update_sign', { location: sign.location, isFrontText: sign.isFrontText, text1: text, text2: second, text3: '', text4: '' })
    await sleep(500)
  }

  /** Lore of the first stack of an item in the player's own inventory. */
  inventoryLore(name) {
    const item = this.bot.inventory.items().find((i) => i.name === name)
    return (item?.customLore ?? []).map(plain)
  }

  async say(text) {
    this.mark()
    this.bot.chat(text)
    await sleep(400)
  }

  async expectMessage(re, timeout = 5000) {
    const start = Date.now()
    while (Date.now() - start < timeout) {
      const found = this.messages.slice(this.seen ?? 0).find((m) => re.test(m))
      if (found) return found
      await sleep(100)
    }
    throw new Error(`${this.name}: no message matching ${re}. Recent: ${JSON.stringify(this.messages.slice(-8))}`)
  }

  async expectActionBar(re, timeout = 5000) {
    const start = Date.now()
    while (Date.now() - start < timeout) {
      const found = this.actionBars.slice(this.actionBarsSeen ?? 0).find((m) => re.test(m))
      if (found) return found
      await sleep(100)
    }
    throw new Error(`${this.name}: no action bar matching ${re}. Recent: ${JSON.stringify(this.actionBars.slice(-8))}`)
  }

  async expectWindow(re, timeout = 5000) {
    const start = Date.now()
    while (Date.now() - start < timeout) {
      const win = this.windows.slice(this.windowsSeen ?? 0).findLast((w) => re.test(plain(w.title)))
      if (win) {
        await sleep(400) // items arrive just after the window opens
        this.windowsSeen = this.windows.length
        return win
      }
      await sleep(100)
    }
    const titles = this.windows.slice(-3).map((w) => plain(w.title))
    throw new Error(`${this.name}: no window matching ${re}. Recent: ${JSON.stringify(titles)}`)
  }

  item(slot) {
    const it = this.bot.currentWindow?.slots[slot]
    if (!it) return null
    return { name: it.name, count: it.count, label: plain(it.customName), lore: (it.customLore ?? []).map(plain), rawName: JSON.stringify(simple(it.customName)) }
  }

  /** The sidebar's lines, top first, as text and as raw JSON (for colors). */
  sidebar() {
    return Object.values(this.scores).sort((a, b) => b.value - a.value).map((s) => ({ text: plain(s.name), raw: JSON.stringify(s.name) }))
  }

  async waitFor(check, what, timeout = 5000) {
    const start = Date.now()
    while (!check()) {
      if (Date.now() - start > timeout) throw new Error(`${this.name}: timed out waiting for ${what}`)
      await sleep(100)
    }
  }

  settingSlot(icon) {
    const window = this.bot.currentWindow
    const slot = window.slots.findIndex((item, index) => index < window.inventoryStart && item?.name === icon)
    assert.ok(slot >= 0, `missing setting with icon ${icon}`)
    return slot
  }

  async click(slot, button = 0, mode = 0) {
    this.mark()
    await this.bot.clickWindow(slot, button, mode)
    await sleep(300)
  }

  /** Shift-clicks the first stack of an item from the player's inventory into the open menu. */
  async shiftIn(name) {
    const win = this.bot.currentWindow
    const slot = win.slots.findIndex((s, i) => i >= win.inventoryStart && s?.name === name)
    assert.ok(slot >= 0, `${this.name} has no ${name}`)
    await this.click(slot, 0, 1)
  }

  async close() {
    this.mark()
    this.bot.closeWindow(this.bot.currentWindow)
    await sleep(500)
  }

  count(name) {
    return this.bot.inventory.items().filter((i) => i.name === name).reduce((n, i) => n + i.count, 0)
  }
}


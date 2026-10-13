// End-to-end check of SMPCore on a local Paper server, using two mineflayer bots.
// The server needs online-mode=false and "Tester" in ops.json (see README). Run against a fresh
// plugins/SMPCore folder: the checks expect empty balances.
//   MC_PORT=25599 MC_VERSION=1.21.11 npm test
import assert from 'node:assert/strict'
import mineflayer from 'mineflayer'
import nbt from 'prismarine-nbt'

const HOST = process.env.MC_HOST ?? 'localhost'
const PORT = Number(process.env.MC_PORT ?? 25599)
const VERSION = process.env.MC_VERSION ?? '1.21.11'
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

const simple = (v) => (v && typeof v === 'object' && 'type' in v && 'value' in v ? nbt.simplify(v) : v)
function plain(c) {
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

class Player {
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

let passed = 0
async function step(name, body) {
  await body()
  passed++
  console.log(`  ok ${name}`)
}

const tester = new Player('Tester')
const buyer = new Player('Buyer')

try {
  await tester.join()
  await buyer.join()
  await tester.say('/clear Tester')
  await tester.say('/clear Buyer')
  // Start together in the overworld, wherever the last run left the bots, outside spawn protection
  await tester.say('/execute in minecraft:overworld run spreadplayers 100 100 0 1 false @a')
  await sleep(1000)
  // Spawners left by earlier runs are vanilla now (the plugin's data starts empty): they spawn mobs, and the
  // bots, which don't fall, could land on one. Clear them and spread again.
  await tester.say('/execute at Buyer run fill ~-8 ~-3 ~-8 ~8 ~3 ~8 air replace spawner')
  await tester.say('/execute in minecraft:overworld run spreadplayers 100 100 0 1 false @a')
  await sleep(1000)

  await step('balance and /worth', async () => {
    await tester.say('/bal')
    await tester.expectMessage(/^You have \$0\.00\.$/)
    await tester.say('/worth diamond')
    await tester.expectMessage(/^1 Diamond is worth \$120\.$/)
    await tester.say('/worth Netherite Ingot')
    await tester.expectMessage(/^1 Netherite Ingot is worth \$25K\.$/)
  })

  await step('/worth menu pages, sorts and filters', async () => {
    await tester.say('/worth')
    await tester.expectWindow(/^ɪᴛᴇᴍ ᴘʀɪᴄᴇꜱ \(Page 1\/30\)$/)
    assert.equal(tester.item(0).name, 'dragon_egg')
    assert.match(tester.item(0).lore[0], /^Price: \$2\.1B$/)
    await tester.click(53)
    await tester.expectWindow(/^ɪᴛᴇᴍ ᴘʀɪᴄᴇꜱ \(Page 2\/30\)$/)
    await tester.click(48)
    await tester.expectWindow(/^ɪᴛᴇᴍ ᴘʀɪᴄᴇꜱ \(Page 1\/30\)$/)
    assert.deepEqual(tester.item(48).lore, ['○ Highest Price', '● Lowest Price', '○ By name'])
    await tester.click(50)
    const blocks = await tester.expectWindow(/^ɪᴛᴇᴍ ᴘʀɪᴄᴇꜱ \(Page 1\/1[0-9]\)$/)
    assert.ok(blocks)
    await tester.close()
  })

  await step('/sell pays, returns unsellable items, and grows the multiplier', async () => {
    await tester.say('/give Tester diamond 64')
    await tester.say('/give Tester bedrock 1')
    await sleep(500)
    assert.deepEqual(tester.inventoryLore('diamond'), ['Worth: $7.6K'], 'worth tooltip (needs PacketEvents on the server)')
    assert.deepEqual(tester.inventoryLore('bedrock'), [], 'no worth line on unsellable items')
    await tester.say('/sell')
    await tester.expectWindow(/^ᴘʟᴀᴄᴇ ɪᴛᴇᴍꜱ ɪɴ ʜᴇʀᴇ ᴛᴏ ꜱᴇʟʟ$/)
    await tester.shiftIn('diamond')
    await tester.shiftIn('bedrock')
    assert.equal(tester.item(0).name, 'diamond')
    assert.equal(tester.item(37).name, 'diamond', 'category icons stay put')
    await tester.close()
    await tester.expectMessage(/^\+\$7\.6K$/)
    assert.equal(tester.count('bedrock'), 1)
    assert.equal(tester.count('diamond'), 0)
    await tester.say('/bal')
    await tester.expectMessage(/^You have \$7,680\.00\.$/)

    await tester.say('/sellmulti')
    await tester.expectWindow(/^ꜱᴇʟʟ ᴍᴜʟᴛɪᴘʟɪᴇʀ$/)
    assert.match(tester.item(10).lore.join('\n'), /Progress to 1\.1x\n\s+30\.7%/)
    await tester.click(10)
    await tester.expectWindow(/^ᴏʀᴇꜱ ᴘʀᴏɢʀᴇꜱꜱ$/)
    assert.equal(tester.item(10).name, 'yellow_stained_glass_pane')
    assert.equal(tester.item(19).name, 'white_stained_glass_pane')
    assert.match(tester.item(10).lore[1], /^\$7\.6K \/ \$25K$/)
    await tester.click(1)
    await tester.expectWindow(/^ᴏʀᴇꜱ ɪᴛᴇᴍꜱ \(Page 1\/2\)$/)
    await tester.close()

    // 192 more diamonds passes $25K, so later ore sales pay 1.1x
    await tester.say('/give Tester diamond 192')
    await tester.say('/sell')
    await tester.expectWindow(/ꜱᴇʟʟ$/)
    for (let i = 0; i < 3; i++) await tester.shiftIn('diamond')
    await tester.close()
    await tester.expectMessage(/^\+\$23K$/)
    await tester.say('/sellmulti ores')
    await tester.expectWindow(/^ᴏʀᴇꜱ ᴘʀᴏɢʀᴇꜱꜱ$/)
    assert.equal(tester.item(10).name, 'lime_stained_glass_pane')
    assert.equal(tester.item(19).name, 'yellow_stained_glass_pane')
    await tester.close()
    await tester.say('/give Tester diamond 10')
    await tester.say('/sell')
    await tester.expectWindow(/ꜱᴇʟʟ$/)
    await tester.shiftIn('diamond')
    await tester.close()
    await tester.expectMessage(/^\+\$1\.3K$/)
  })

  await step('/sell sells a shulker box\'s contents and keeps what it can\'t sell inside', async () => {
    await tester.say('/give Tester shulker_box[container=[{slot:0,item:{id:"minecraft:diamond",count:5}},{slot:1,item:{id:"minecraft:bedrock",count:1}}]] 1')
    await tester.say('/sell')
    await tester.expectWindow(/ꜱᴇʟʟ$/)
    await tester.shiftIn('shulker_box')
    await tester.close()
    await tester.expectMessage(/^\+\$660$/)
    assert.equal(tester.count('shulker_box'), 1)
    await tester.say('/bal')
    await tester.expectMessage(/^You have \$32,700\.00\.$/)
  })

  await step('/ah sell, buy with confirmation, seller alert', async () => {
    await tester.say('/give Tester diamond_sword 1')
    await tester.bot.equip(tester.bot.inventory.items().find((i) => i.name === 'diamond_sword'), 'hand')
    await tester.waitFor(() => tester.bot.heldItem?.name === 'diamond_sword', 'the sword in hand')
    await sleep(500) // and for the server to have it there too
    await tester.say('/ah sell 1k')
    await tester.expectWindow(/^ᴄᴏɴꜰɪʀᴍ ʟɪꜱᴛɪɴɢ$/)
    assert.deepEqual(tester.item(13).lore, ["You're going to sell", 'this item for $1K'])
    await tester.click(15)
    await tester.expectMessage(/^You listed Diamond Sword for \$1K\.$/)
    assert.equal(tester.count('diamond_sword'), 0)

    await tester.say('/eco give Buyer 5000')
    await tester.expectMessage(/^Buyer now has \$5,000\.00\.$/)
    await buyer.say('/ah')
    await buyer.expectWindow(/^ᴀᴜᴄᴛɪᴏɴ \(Page 1\/1\)$/)
    assert.equal(buyer.item(0).name, 'diamond_sword')
    assert.deepEqual(buyer.item(0).lore.slice(0, 2), ['Price: $1K', 'Seller: Tester'])
    tester.mark()
    await buyer.click(0)
    await buyer.expectWindow(/^ᴄᴏɴꜰɪʀᴍ ᴘᴜʀᴄʜᴀꜱᴇ$/)
    await buyer.click(15)
    await buyer.expectMessage(/^Purchased Diamond Sword from Tester!$/)
    await tester.expectMessage(/^Buyer bought your Diamond Sword for \$1K\.$/)
    await sleep(500)
    assert.equal(buyer.count('diamond_sword'), 1)
    await buyer.say('/bal')
    await buyer.expectMessage(/^You have \$4,000\.00\.$/)
    await buyer.close()
  })

  await step('/ah Sell Item flow with a typed price, then taking it back', async () => {
    await tester.say('/ah')
    await tester.expectWindow(/^ᴀᴜᴄᴛɪᴏɴ/)
    await tester.click(51)
    await tester.expectWindow(/ʏᴏᴜʀ ɪᴛᴇᴍꜱ$/)
    assert.match(tester.item(26).lore[0], /^Listing Limit: 0\/18$/)
    await tester.click(0)
    await tester.expectWindow(/^ɪɴꜱᴇʀᴛ ɪᴛᴇᴍ$/)
    await tester.shiftIn('bedrock')
    await tester.click(4)
    await tester.answerSign('250')
    await tester.expectWindow(/^ᴄᴏɴꜰɪʀᴍ ʟɪꜱᴛɪɴɢ$/)
    await tester.click(15)
    await tester.expectMessage(/^You listed Bedrock for \$250\.$/)
    await tester.say('/ah')
    await tester.expectWindow(/^ᴀᴜᴄᴛɪᴏɴ/)
    await tester.click(51)
    await tester.expectWindow(/ʏᴏᴜʀ ɪᴛᴇᴍꜱ$/)
    assert.equal(tester.item(1).name, 'bedrock')
    await tester.click(1)
    await tester.expectWindow(/^ᴄᴏɴꜰɪʀᴍ ᴄᴀɴᴄᴇʟ$/)
    await tester.click(15)
    await tester.expectMessage(/^You unlisted Bedrock\.$/)
    await tester.expectWindow(/ʏᴏᴜʀ ɪᴛᴇᴍꜱ$/)
    assert.equal(tester.count('bedrock'), 1)
    await tester.close()
  })

  await step('/orders: create, deliver, collect', async () => {
    await tester.say('/orders')
    await tester.expectWindow(/^ᴏʀᴅᴇʀꜱ \(Page 1\/1\)$/)
    await tester.click(51)
    await tester.expectWindow(/ʏᴏᴜʀ ᴏʀᴅᴇʀꜱ$/)
    assert.equal(tester.item(0).label, 'New Order')
    assert.equal(tester.item(18).name, 'red_stained_glass_pane')
    await tester.click(0)
    await tester.expectWindow(/ɴᴇᴡ ᴏʀᴅᴇʀ$/)
    await tester.click(12)
    await tester.expectWindow(/ꜱᴇʟᴇᴄᴛ ɪᴛᴇᴍ$/)
    await tester.click(50)
    await tester.answerSign('diamond')
    await tester.expectWindow(/ꜱᴇʟᴇᴄᴛ ɪᴛᴇᴍ$/)
    assert.equal(tester.item(0).label, 'Diamond')
    await tester.click(0)
    await tester.expectWindow(/ɴᴇᴡ ᴏʀᴅᴇʀ$/)
    // Amounts take k/m/b and have no cap of their own
    await tester.click(13)
    await tester.answerSign('33m')
    await tester.expectWindow(/ɴᴇᴡ ᴏʀᴅᴇʀ$/)
    assert.deepEqual(tester.item(13).lore, ['Click to type number of items', '(33000000)'])
    await tester.click(13)
    await tester.answerSign('10')
    await tester.expectWindow(/ɴᴇᴡ ᴏʀᴅᴇʀ$/)
    await tester.click(14)
    await tester.answerSign('150')
    await tester.expectWindow(/ɴᴇᴡ ᴏʀᴅᴇʀ$/)
    assert.deepEqual(tester.item(16).lore, ['Click to confirm order', '(Total: $1.5K)'])
    await tester.click(16)
    await tester.expectMessage(/^You ordered 10 Diamond\.$/)
    await tester.expectWindow(/^ᴏʀᴅᴇʀꜱ \(Page 1\/1\)$/)
    assert.equal(tester.item(0).name, 'diamond')
    await tester.close()

    await tester.say('/give Buyer diamond 12')
    await buyer.say('/orders')
    await buyer.expectWindow(/^ᴏʀᴅᴇʀꜱ \(Page 1\/1\)$/)
    assert.deepEqual(buyer.item(0).lore.slice(0, 3), ['', '$150 each', '0/10 Delivered'])
    await buyer.click(0)
    await buyer.expectWindow(/ᴅᴇʟɪᴠᴇʀ ɪᴛᴇᴍꜱ$/)
    await buyer.shiftIn('diamond')
    tester.mark()
    await buyer.close()
    await buyer.expectMessage(/^\+\$1\.5K$/)
    await tester.expectMessage(/^Buyer delivered 10 Diamond to your order\.$/)
    await tester.expectMessage(/^Your order for 10 Diamond is complete/)
    assert.equal(buyer.count('diamond'), 2)

    await tester.say('/orders')
    await tester.expectWindow(/^ᴏʀᴅᴇʀꜱ/)
    await tester.click(51)
    await tester.expectWindow(/ʏᴏᴜʀ ᴏʀᴅᴇʀꜱ$/)
    await tester.click(0)
    await tester.expectWindow(/ᴇᴅɪᴛ ᴏʀᴅᴇʀ$/)
    assert.deepEqual(tester.item(10).lore.slice(0, 4), ['10 requested', '', '$150 each', '10/10 Delivered'])
    assert.deepEqual(tester.item(15).lore, ['Click to collect items', '10 items waiting'])
    await tester.click(15)
    await tester.expectWindow(/ʏᴏᴜʀ ᴏʀᴅᴇʀꜱ$/)
    assert.equal(tester.item(0).label, 'New Order', 'the collected, completed order is gone')
    assert.equal(tester.count('diamond'), 10)

    // A second order, cancelled for a refund
    await tester.click(0)
    await tester.expectWindow(/ɴᴇᴡ ᴏʀᴅᴇʀ$/)
    await tester.click(14)
    await tester.answerSign('2')
    await tester.expectWindow(/ɴᴇᴡ ᴏʀᴅᴇʀ$/)
    await tester.click(16)
    await tester.expectMessage(/^You ordered 1 Stone\.$/)
    await tester.expectWindow(/^ᴏʀᴅᴇʀꜱ/)
    await tester.click(51)
    await tester.expectWindow(/ʏᴏᴜʀ ᴏʀᴅᴇʀꜱ$/)
    assert.match(tester.item(0).lore.at(-1), /^6d 23h 59m Until Order expires$/)
    await tester.click(0)
    await tester.expectWindow(/ᴇᴅɪᴛ ᴏʀᴅᴇʀ$/)
    await tester.click(13)
    await tester.expectWindow(/ᴄᴀɴᴄᴇʟ ᴏʀᴅᴇʀ$/)
    await tester.click(16)
    await tester.expectMessage(/^You cancelled the order successfully\.$/)
    await tester.close()
    await tester.say('/bal')
    await tester.expectMessage(/^You have \$32,200\.00\.$/)
  })

  await step('/settings toggles in place and takes effect', async () => {
    await tester.say('/settings')
    await tester.expectWindow(/^ꜱᴇᴛᴛɪɴɢꜱ$/)
    assert.equal(tester.item(24).label, 'ɴɪɢʜᴛ ᴠɪꜱɪᴏɴ')
    assert.deepEqual(tester.item(24).lore, ['Currently: OFF'])
    await tester.click(24)
    await sleep(300)
    assert.deepEqual(tester.item(24).lore, ['Currently: ON'])
    const nightVision = tester.bot.registry.effectsByName.night_vision ?? tester.bot.registry.effectsByName.NightVision
    assert.ok(tester.bot.entity.effects[nightVision.id], 'night vision applied')
    await tester.close()

    await buyer.say('/settings')
    await buyer.expectWindow(/^ꜱᴇᴛᴛɪɴɢꜱ$/)
    await buyer.click(31) // Payments
    await buyer.close()
    await tester.say('/pay Buyer 10')
    await tester.expectMessage(/^Buyer has payments turned off\.$/)
    await buyer.say('/settings')
    await buyer.expectWindow(/^ꜱᴇᴛᴛɪɴɢꜱ$/)
    await buyer.click(31)
    await buyer.close()
    buyer.mark()
    await tester.say('/pay Buyer 10')
    await tester.expectMessage(/^You paid Buyer \$10\.$/)
    await buyer.expectMessage(/^Tester paid you \$10\.$/)
    await tester.say('/pay Buyer -5')
    await tester.expectMessage(/^The minimum payment is \$1\.$/)
  })

  await step('/team, /msg and /leaderboard', async () => {
    await tester.say('/team create Testers')
    await tester.expectMessage(/^You created the team Testers/)
    buyer.mark()
    await tester.say('/team invite Buyer')
    await buyer.expectMessage(/^Tester invited you to join Testers/)
    await buyer.say('/team join Testers')
    await buyer.expectMessage(/^Buyer joined the team\.$/)
    await tester.say('/team info')
    await tester.expectWindow(/^ᴛᴇꜱᴛᴇʀꜱ$/)
    assert.match(tester.item(4).lore.join('|'), /Members: 2\/50/)
    assert.equal(tester.item(18).label, '[Leader] Tester')
    await tester.close()
    buyer.mark()
    await tester.say('/team chat hello team')
    await buyer.expectMessage(/^\[Team\] Tester: hello team$/)
    buyer.mark()
    await tester.say('/msg Buyer hi there')
    await tester.expectMessage(/^YOU -> Buyer: hi there$/)
    await buyer.expectMessage(/^Tester -> YOU: hi there$/)

    await tester.say('/leaderboard')
    await tester.expectWindow(/^ʟᴇᴀᴅᴇʀʙᴏᴀʀᴅꜱ$/)
    await tester.click(10)
    await tester.expectWindow(/^ᴍᴏꜱᴛ ᴍᴏɴᴇʏ \(Page 1\/1\)$/)
    assert.equal(tester.item(0).label, 'Tester')
    assert.deepEqual(tester.item(0).lore, ['Money: 32.1K (#1)'])
    await tester.click(0)
    await tester.expectWindow(/^ᴛᴇꜱᴛᴇʀ ꜱᴛᴀᴛꜱ$/)
    await tester.close()
    await tester.say('/team leaderboard')
    await tester.expectWindow(/^ᴛᴇᴀᴍ ᴍᴏɴᴇʏ \(Page 1\/1\)$/)
    assert.match(tester.item(0).lore[0], /^Money: 37\.7K \(#1\)$/)
    await tester.close()
  })

  await step('/sellhistory', async () => {
    await tester.say('/sellhistory')
    await tester.expectWindow(/^ꜱᴇʟʟ ʜɪꜱᴛᴏʀʏ \(Page 1\/1\)$/)
    assert.equal(tester.item(0).name, 'diamond')
    assert.equal(tester.item(0).lore[0], 'Amount Sold: 271')
    await tester.close()
  })

  await step('leaving mid-menu loses nothing', async () => {
    const rejoin = async () => {
      tester.bot.quit()
      await sleep(1500)
      await tester.join()
    }
    await tester.say('/clear Tester')
    await tester.say('/give Tester diamond 10')
    await tester.say('/sell')
    await tester.expectWindow(/ꜱᴇʟʟ$/)
    await tester.shiftIn('diamond')
    await rejoin()
    assert.ok(tester.sidebarAt && tester.sidebarAt - tester.spawnAt < 300, 'the sidebar shows as soon as you join')
    await tester.say('/bal')
    await tester.expectMessage(/^You have \$33,510\.00\.$/) // the 10 diamonds left in /sell sold at 1.1x

    await tester.say('/give Tester bedrock 1')
    await tester.say('/ah')
    await tester.expectWindow(/^ᴀᴜᴄᴛɪᴏɴ/)
    await tester.click(51)
    await tester.expectWindow(/ʏᴏᴜʀ ɪᴛᴇᴍꜱ$/)
    await tester.click(0)
    await tester.expectWindow(/^ɪɴꜱᴇʀᴛ ɪᴛᴇᴍ$/)
    await tester.shiftIn('bedrock')
    await tester.click(4)
    const start = Date.now()
    while (tester.signs.length <= tester.signsSeen && Date.now() - start < 5000) await sleep(100)
    assert.ok(tester.signs.length > tester.signsSeen, 'price sign opened')
    assert.equal(tester.count('bedrock'), 0)
    await rejoin()
    assert.equal(tester.count('bedrock'), 1, 'the item waiting for a price came back')
  })

  await step('/shop buys with money, in BagelSMP\'s amounts', async () => {
    await tester.say('/shop')
    await tester.expectWindow(/^ꜱʜᴏᴘ$/)
    assert.equal(tester.item(11).label, 'ᴇɴᴅ')
    assert.deepEqual(tester.item(11).lore, ['Click to view the end shop'])
    assert.deepEqual(tester.item(15).lore, ['Click to view the shard shop'])
    await tester.click(14)
    await tester.expectWindow(/^ꜱʜᴏᴘ - ꜰᴏᴏᴅ$/)
    assert.equal(tester.item(9).label, 'Potato')
    assert.deepEqual(tester.item(9).lore, ['Buy Price: $50'])
    await tester.click(9)
    await tester.expectWindow(/^ʙᴜʏɪɴɢ ᴘᴏᴛᴀᴛᴏ$/)
    assert.equal(tester.item(9), null, 'no minus panes at 1')
    assert.deepEqual([tester.item(15).label, tester.item(16).label, tester.item(17).label], ['+1', '+16', '64'])
    await tester.click(16)
    await tester.expectWindow(/^ʙᴜʏɪɴɢ ᴘᴏᴛᴀᴛᴏ$/)
    assert.equal(tester.item(13).count, 17)
    assert.deepEqual(tester.item(13).lore, ['Buy Price: $850'])
    assert.deepEqual([tester.item(9).label, tester.item(10).label, tester.item(11).label], ['1', '-16', '-1'])
    await tester.click(9)
    await tester.expectWindow(/^ʙᴜʏɪɴɢ ᴘᴏᴛᴀᴛᴏ$/)
    await tester.click(23)
    await tester.expectMessage(/^You bought 1 Potato for \$50\.$/)
    await tester.click(17)
    await tester.expectWindow(/^ʙᴜʏɪɴɢ ᴘᴏᴛᴀᴛᴏ$/)
    assert.equal(tester.item(15), null, 'no plus panes at a full stack')
    await tester.click(23)
    await tester.expectMessage(/^You bought 64 Potato for \$3\.2K\.$/)
    await sleep(300)
    assert.equal(tester.count('potato'), 65)
    await tester.click(21)
    await tester.expectWindow(/^ꜱʜᴏᴘ - ꜰᴏᴏᴅ$/)
    await tester.close()
    await tester.say('/bal')
    await tester.expectMessage(/^You have \$30,260\.00\.$/)

    await buyer.say('/shop gear')
    await buyer.expectWindow(/^ꜱʜᴏᴘ - ɢᴇᴀʀ$/)
    await buyer.click(14)
    await buyer.expectWindow(/^ʙᴜʏɪɴɢ ᴇɴᴅᴇʀ ᴘᴇᴀʀʟ$/)
    assert.equal(buyer.item(16), null, 'no +16 for items that stack to 16')
    assert.equal(buyer.item(17).label, '16')
    await buyer.click(21)
    await buyer.expectWindow(/^ꜱʜᴏᴘ - ɢᴇᴀʀ$/)
    await buyer.click(17)
    await buyer.expectWindow(/^ʙᴜʏɪɴɢ ᴀʀʀᴏᴡ$/)
    await buyer.click(17)
    await buyer.expectWindow(/^ʙᴜʏɪɴɢ ᴀʀʀᴏᴡ$/)
    await buyer.click(23)
    await buyer.expectMessage(/^You don't have enough funds to do this\.$/)
    await buyer.close()
  })

  await step('/smp setup names the server and picks its colors', async () => {
    assert.ok(!tester.commands.some((c) => c.startsWith('smpcore:')), 'smpcore: commands hidden from suggestions')
    assert.ok(tester.commands.includes('smp') && tester.commands.includes('shop'))
    assert.ok(!buyer.commands.includes('smp'), '/smp is admin only')
    await tester.say('/smp setup')
    await tester.answerSign('ArcherSMP')
    await tester.expectMessage(/^Your server is now ArcherSMP\.$/)
    await tester.expectWindow(/^ᴛʜᴇᴍᴇ ᴄᴏʟᴏʀ$/)
    assert.equal(tester.item(4).label, 'ArcherSMP')
    assert.equal(tester.item(11).name, 'yellow_stained_glass_pane')
    assert.deepEqual(tester.item(11).lore, ['ArcherSMP', '', '● Selected'])
    await tester.click(17) // purple
    await tester.expectWindow(/^ꜱᴇᴄᴏɴᴅ ᴄᴏʟᴏʀ$/)
    await tester.click(22) // white
    await tester.expectWindow(/^ꜱᴍᴘ ꜱᴇᴛᴜᴘ$/)
    assert.equal(tester.item(11).name, 'purple_stained_glass_pane')
    assert.match(tester.item(10).rawName, /#A303F9/i, 'buttons take the theme color')
    assert.match(tester.item(4).rawName, /"Archer".*#A303F9.*"SMP"|#A303F9.*Archer/is)
    await tester.click(14)
    await tester.answerSign('5k')
    await tester.expectWindow(/^ꜱᴍᴘ ꜱᴇᴛᴜᴘ$/)
    assert.equal(tester.item(14).lore[0], 'Currently: 5,000 blocks')
    await tester.click(20) // Sidebar Text, on a sign whose first two lines join
    await tester.answerSign('&bplay.archer', 'smp.net')
    await tester.expectMessage(/^The sidebar now ends with play\.archersmp\.net\.$/)
    await tester.expectWindow(/^ꜱᴍᴘ ꜱᴇᴛᴜᴘ$/)
    assert.equal(tester.item(20).lore[0], 'Currently: play.archersmp.net')
    assert.equal(tester.item(22).lore[0], 'Currently: 12x', 'hopper speed')
    await tester.close()
    await sleep(2500)
    assert.equal(plain(tester.bot.scoreboard?.sidebar?.title), 'ArcherSMP', 'sidebar title')
    const lines = tester.sidebar()
    // mineflayer's NBT reader garbles characters outside the BMP, so the 🗡 arrives as replacement characters
    const text = (l) => l.text.replace(/\uFFFD+/g, '🗡')
    assert.deepEqual(lines.slice(0, 5).map(text), ['', '$ Money 30.2K', '★ Shards 0', '🗡 Kills 0', '☠ Deaths 0'])
    assert.match(lines[5].text, /^⌚ Playtime \d+m$/)
    assert.equal(lines[6].text, ' '.repeat(24))
    assert.match(lines[7].text, /^play\.archersmp\.net \(\d+ms\)$/)
    assert.match(lines[7].raw, /aqua/, '& color codes work')
    assert.match(lines[2].raw, /#a503fc/i, 'each line has its own color')
    assert.match(lines[3].raw, /#ff0000/i)
  })

  await step('/smp setworth and /smp plus', async () => {
    await tester.say('/smp setworth stone 10')
    await tester.expectMessage(/^1 Stone is now worth \$10\.$/)
    await tester.say('/worth stone')
    await tester.expectMessage(/^1 Stone is worth \$10\.$/)
    await tester.say('/smp setworth bedrock 1k')
    await tester.expectMessage(/^1 Bedrock is now worth \$1K\.$/)
    await tester.say('/worth bedrock')
    await tester.expectMessage(/^1 Bedrock is worth \$1K\.$/)

    await buyer.say('/settings')
    await buyer.expectWindow(/^ꜱᴇᴛᴛɪɴɢꜱ$/)
    assert.deepEqual(buyer.item(13).lore.slice(-1), ['Archer+ access only.'])
    await buyer.close()
    buyer.mark()
    await tester.say('/smp plus give Buyer')
    await tester.expectMessage(/^Gave Buyer Archer\+\.$/)
    await buyer.expectMessage(/^You now have Archer\+!$/)
    tester.mark()
    await buyer.say('ranked hello')
    await tester.expectMessage(/^<\+Buyer> ranked hello$/)
    await buyer.say('/settings')
    await buyer.expectWindow(/^ꜱᴇᴛᴛɪɴɢꜱ$/)
    await buyer.click(13) // Quick Auction Buy, + only
    await sleep(300)
    assert.deepEqual(buyer.item(13).lore[0], 'Currently: ON')
    await buyer.click(13)
    await buyer.close()
    await tester.say('/smp plus list')
    await tester.expectMessage(/^Archer\+ players \(1\): Buyer$/)
    await tester.say('/smp plus remove Buyer')
    await tester.expectMessage(/^Took Archer\+ from Buyer\.$/)
    tester.mark()
    await buyer.say('plain hello')
    await tester.expectMessage(/^<Buyer> plain hello$/)
  })

  await step('shards: /afk earns them; shop spawners stack, store drops and sell', async () => {
    await tester.say('/smp shards give Buyer 0.8k')
    await tester.expectMessage(/^Buyer now has ★800\.$/)
    await buyer.say('/shards')
    await buyer.expectMessage(/^You have ★800\.$/)
    await buyer.say('/shop shards')
    await buyer.expectWindow(/^ꜱʜᴏᴘ - ꜱʜᴀʀᴅꜱ$/)
    assert.equal(buyer.item(9).label, 'ᴘɪɢ ꜱᴘᴀᴡɴᴇʀ')
    assert.deepEqual(buyer.item(9).lore, ['Buy Price: 750x Shards'])
    await buyer.click(9)
    await buyer.expectWindow(/^ʙᴜʏɪɴɢ ᴘɪɢ ꜱᴘᴀᴡɴᴇʀ$/)
    await buyer.click(23)
    await buyer.expectMessage(/^You bought 1 Pig Spawner for ★750\.$/)
    await buyer.click(23)
    await buyer.expectMessage(/^You don't have enough shards\.$/)
    await buyer.close()
    assert.equal(buyer.count('spawner'), 1)

    // Shop spawners: placed with their mob, stacked by right-clicking with the same kind, mined one at a time
    const { Vec3 } = await import('vec3')
    await tester.say('/smp spawner Buyer skeleton 3')
    await tester.expectMessage(/^Gave Buyer 3 ꜱᴋᴇʟᴇᴛᴏɴ ꜱᴘᴀᴡɴᴇʀ\.$/)
    // Next to Buyer, so mined spawners land in reach, with Tester out of the way but within 16 blocks
    await tester.say('/tp Tester ~ ~ ~10')
    await tester.say('/kill @e[type=!player,distance=..30]')
    await sleep(500)
    const pos = buyer.bot.entity.position.floored()
    await tester.say(`/tp Buyer ${pos.x + 0.5} ${pos.y} ${pos.z + 0.5}`) // centered, so Buyer doesn't block the spots beside it
    await sleep(500)
    const [pig, skeleton] = [[1, 0], [-1, 0], [0, 1], [0, -1]].map(([dx, dz]) => pos.offset(dx, 0, dz)).filter((p) => buyer.bot.blockAt(p)?.name === 'air')
    const spawnerItem = (label) => buyer.bot.inventory.items().find((i) => i.name === 'spawner' && plain(i.customName) === label)
    const place = async (label, at) => {
      await buyer.bot.equip(spawnerItem(label), 'hand')
      await buyer.bot.lookAt(at.offset(0.5, 0, 0.5), true)
      await buyer.bot.placeBlock(buyer.bot.blockAt(at.offset(0, -1, 0)), new Vec3(0, 1, 0)).catch((e) => console.log(`    placeBlock: ${e.message}`))
      await buyer.waitFor(() => buyer.bot.blockAt(at)?.name === 'spawner', 'the spawner to be placed')
    }
    await place('ᴘɪɢ ꜱᴘᴀᴡɴᴇʀ', pig)
    await tester.say(`/data get block ${pig.x} ${pig.y} ${pig.z} SpawnData.entity.id`)
    await tester.expectMessage(/"minecraft:pig"/)
    await place('ꜱᴋᴇʟᴇᴛᴏɴ ꜱᴘᴀᴡɴᴇʀ', skeleton)
    await buyer.bot.equip(spawnerItem('ꜱᴋᴇʟᴇᴛᴏɴ ꜱᴘᴀᴡɴᴇʀ'), 'hand')
    for (const n of [2, 3]) {
      buyer.mark()
      await buyer.bot.activateBlock(buyer.bot.blockAt(skeleton))
      await buyer.expectMessage(new RegExp(`^This spawner now holds ${n} Skeleton spawners\\.$`))
    }
    assert.equal(buyer.count('spawner'), 0)
    await buyer.bot.activateBlock(buyer.bot.blockAt(skeleton)) // empty-handed: opens it
    await buyer.expectWindow(/^3 ꜱᴋᴇʟᴇᴛᴏɴ ꜱᴘᴀᴡɴᴇʀꜱ$/)
    assert.equal(buyer.item(49).name, 'skeleton_skull')
    assert.equal(buyer.item(49).label, '3 ꜱᴋᴇʟᴇᴛᴏɴ ꜱᴘᴀᴡɴᴇʀꜱ')
    assert.deepEqual(buyer.item(49).lore, ['(0% filled)'])
    assert.deepEqual([buyer.item(48).name, buyer.item(50).name], ['gold_ingot', 'dropper'])
    await buyer.close()

    // Mining one drops it and leaves the rest; mining the last removes the block. No Silk Touch needed.
    await tester.say('/give Buyer netherite_pickaxe[enchantments={efficiency:5}] 1')
    await sleep(500)
    await buyer.bot.equip(buyer.bot.inventory.items().find((i) => i.name === 'netherite_pickaxe'), 'hand')
    // mineflayer's dig() can't read 1.21.11 enchantments, so send the digging packets directly
    const mine = async (at) => {
      const dig = (status) => buyer.bot._client.write('block_dig', { status, location: at, face: 1, sequence: 0 })
      dig(0)
      await sleep(1500)
      dig(2)
    }
    const dropped = () => Object.values(buyer.bot.entities).filter((e) => e.name === 'item' && e.getDroppedItem()?.name === 'spawner')
    await mine(skeleton)
    await buyer.waitFor(() => dropped().length === 1, 'a mined skeleton spawner to drop')
    await sleep(500)
    assert.equal(buyer.bot.blockAt(skeleton)?.name, 'spawner', 'the stack keeps its block')
    await mine(pig)
    // Buyer may already have picked up the first drop, standing next to it
    await buyer.waitFor(() => buyer.bot.blockAt(pig)?.name === 'air' && dropped().length + buyer.count('spawner') === 2, 'the pig spawner to be mined')
    for (const drop of dropped()) {
      const { x, y, z } = drop.position
      await tester.say(`/tp Buyer ${x} ${y} ${z}`) // the bots don't walk; stand on the drop to pick it up
      await sleep(1000)
    }
    await buyer.waitFor(() => buyer.count('spawner') === 2, 'both mined spawners', 8000)
    assert.ok(spawnerItem('ᴘɪɢ ꜱᴘᴀᴡɴᴇʀ') && spawnerItem('ꜱᴋᴇʟᴇᴛᴏɴ ꜱᴘᴀᴡɴᴇʀ'), 'mined spawners match the shop\'s')

    // /afk pays once a minute, once there is an AFK area
    await buyer.say('/afk')
    await buyer.expectMessage(/^There is no AFK area yet\.$/)
    await tester.say('/smp setup')
    await tester.expectWindow(/^ꜱᴍᴘ ꜱᴇᴛᴜᴘ$/)
    await tester.click(25) // where Tester stands
    await tester.expectWindow(/^ꜱᴍᴘ ꜱᴇᴛᴜᴘ$/)
    assert.match(tester.item(25).lore[0], /^Currently: world -?\d+, -?\d+, -?\d+$/)
    await tester.close()
    await buyer.say('/afk')
    await buyer.expectMessage(/^You teleported to ᴀꜰᴋ\.$/)
    const before = Date.now()
    let shards = 50
    while (shards === 50 && Date.now() - before < 65000) {
      await sleep(5000)
      await buyer.say('/shards')
      shards = Number((await buyer.expectMessage(/^You have ★\d+\.$/)).match(/\d+/)[0])
    }
    assert.equal(shards, 51, 'one shard after a minute in the AFK area')

    // Meanwhile, with Tester nearby, the two skeleton spawners made drops instead of skeletons
    assert.ok(!Object.values(tester.bot.entities).some((e) => ['skeleton', 'pig'].includes(e.name) && e.position.distanceTo(skeleton) < 6), 'no mobs spawned')
    const afkSpot = tester.bot.entity.position.clone()
    await tester.say(`/tp Tester ${skeleton.x + 0.5} ${skeleton.y} ${skeleton.z + 2.5}`)
    await sleep(1000)
    await tester.bot.activateBlock(tester.bot.blockAt(skeleton))
    await tester.expectWindow(/^2 ꜱᴋᴇʟᴇᴛᴏɴ ꜱᴘᴀᴡɴᴇʀꜱ$/)
    const stored = tester.item(49).lore
    console.log(`    after a minute: ${stored.join(', ')}`)
    assert.match(stored.at(-1), /^\(\d+% filled\)$/)
    assert.ok(stored.some((l) => /^\d+ Arrow$/.test(l)) && stored.some((l) => /^\d+ Bone$/.test(l)), 'bones and arrows stored')
    const bones = tester.bot.currentWindow.slots.findIndex((i, slot) => slot < 45 && i?.name === 'bone')
    const boneCount = tester.item(bones).count
    await tester.click(bones) // takes the stack
    await tester.waitFor(() => tester.count('bone') === boneCount, 'the bones taken')
    await tester.click(48) // sells the arrows (bones have no price on BagelSMP)
    await tester.expectMessage(/^\+\$\d/)
    await sleep(500)
    assert.ok(!tester.bot.currentWindow.slots.slice(0, 45).some((i) => i?.name === 'arrow'), 'arrows sold')
    await tester.close()
    await tester.say(`/tp Tester ${afkSpot.x} ${afkSpot.y} ${afkSpot.z}`)
  })

  await step('/tpa and /tpahere, with BagelSMP\'s menus and messages', async () => {
    await buyer.say('/tpa Buyer')
    await buyer.expectMessage(/^You can not teleport to yourself\.$/)
    await buyer.say('/tpa Nobody')
    await buyer.expectMessage(/^This user is offline or does not exist\.$/)
    await tester.say('/tp Tester ~ ~ ~30')
    await sleep(500)
    await buyer.say('/tpa Tester')
    await buyer.expectWindow(/^ᴄᴏɴꜰɪʀᴍ ʀᴇǫᴜᴇꜱᴛ$/)
    assert.deepEqual([12, 13, 14].map((slot) => buyer.item(slot).label), ['ʟᴏᴄᴀᴛɪᴏɴ', 'ᴘʟᴀʏᴇʀ', 'ʀᴇɢɪᴏɴ'])
    assert.deepEqual(buyer.item(12).lore, ['Overworld'])
    assert.deepEqual(buyer.item(13).lore, ['Tester'])
    assert.match(buyer.item(14).lore[0], /^Ping \(\d+ms\)$/)
    tester.mark()
    await buyer.click(16)
    await buyer.expectMessage(/^You sent Tester a teleport request\. This teleport request might be a tp trap\.$/)
    await buyer.expectActionBar(/^You sent a teleport request\.$/)
    await tester.expectMessage(/^Buyer sent you a tpa request\.$/)
    await tester.expectMessage(/^\[CLICK\] or type \/tpaccept Buyer\.$/)
    await tester.expectMessage(/^This teleport request might be a tp trap\.$/)
    await buyer.say('/tpa Tester')
    await buyer.expectMessage(/^You already have a pending teleport request to this player\.$/)
    await tester.say('/tpaccept')
    await tester.expectWindow(/^ᴄᴏɴꜰɪʀᴍ ʀᴇǫᴜᴇꜱᴛ$/)
    assert.deepEqual(tester.item(13).lore, ['Buyer'])
    buyer.mark()
    await tester.click(16)
    await tester.expectMessage(/^You accepted this tpa\.$/)
    await buyer.expectMessage(/^Tester accepted your teleport request\.$/)
    await buyer.expectActionBar(/^Teleporting in 5s$/)
    await buyer.expectActionBar(/^Teleporting in 1s$/, 6000)
    const there = tester.bot.entity.position.clone()
    await buyer.waitFor(() => buyer.bot.entity.position.distanceTo(there) < 1, 'Buyer to be teleported to Tester', 9000)
    await buyer.expectActionBar(/^You teleported\.$/)

    await tester.say('/tpahere Buyer')
    await tester.expectWindow(/^ᴄᴏɴꜰɪʀᴍ ʀᴇǫᴜᴇꜱᴛ$/)
    buyer.mark()
    await tester.click(16)
    await tester.expectMessage(/^You sent Buyer a tpahere\.$/)
    await buyer.expectMessage(/^Tester sent you a tpahere request\.$/)
    tester.mark()
    await buyer.say('/tpadeny')
    await buyer.expectMessage(/^You denied Tester's teleport request\.$/)
    await tester.expectMessage(/^Buyer denied your teleport request\.$/)
    await tester.say('/tpahere Buyer')
    await tester.expectWindow(/^ᴄᴏɴꜰɪʀᴍ ʀᴇǫᴜᴇꜱᴛ$/)
    await tester.click(16)
    await tester.say('/tpacancel')
    await tester.expectMessage(/^You cancelled your teleport request to Buyer\.$/)
    await tester.say('/tpacancel')
    await tester.expectMessage(/^You have no outgoing teleport requests\.$/)
    await buyer.say('/tpaccept')
    await buyer.expectMessage(/^You have no pending teleport requests\.$/)

    // TP Auto accepts without the menu
    await buyer.say('/tpauto')
    await buyer.expectMessage(/^You've turned on tpauto\.$/)
    await tester.say('/tpa Buyer')
    await tester.expectWindow(/^ᴄᴏɴꜰɪʀᴍ ʀᴇǫᴜᴇꜱᴛ$/)
    buyer.mark()
    await tester.click(16)
    await buyer.expectMessage(/^You accepted this tpa\.$/)
    await tester.expectMessage(/^Buyer accepted your teleport request\.$/)
    const buyerAt = buyer.bot.entity.position.clone()
    await tester.waitFor(() => tester.bot.entity.position.distanceTo(buyerAt) < 1, 'Tester to be teleported to Buyer', 9000)
    await buyer.say('/tpauto')
    await buyer.expectMessage(/^You've turned off tpauto\.$/)

    // Clicking a chat message sends /tpa to its writer; hovering shows their stats
    tester.mark()
    await buyer.say('click me')
    await tester.expectMessage(/click me$/)
    const raw = tester.raw.at(-1)
    assert.match(raw, /"\/tpa Buyer"/)
    assert.match(raw, /ᴄʟɪᴄᴋ ᴛᴏ ᴛᴇʟᴇᴘᴏʀᴛ/)
    assert.match(raw, /Money /)
  })

  await step('/sethome, home beds, /homes and breaking a home', async () => {
    await tester.say('/sethome 3')
    await tester.expectMessage(/^You need Archer\+ for this home\.$/)
    await tester.say('/item replace entity Tester hotbar.0 with stone_sword')
    tester.bot.setQuickBarSlot(0)
    await sleep(500)
    const held = () => tester.bot.inventory.slots[tester.bot.inventory.hotbarStart]
    await tester.say('/sethome')
    await tester.expectMessage(/^Place the bed where you want your home\.$/)
    await tester.waitFor(() => held()?.name === 'orange_bed', 'the Home Bed in hand')
    assert.equal(plain(held().customName), 'ʜᴏᴍᴇ ʙᴇᴅ')
    tester.mark()
    tester.bot.setQuickBarSlot(1) // scrolling away cancels
    await tester.expectMessage(/^Home creation cancelled\.$/)
    await tester.waitFor(() => held()?.name === 'stone_sword', 'the sword back')
    tester.bot.setQuickBarSlot(0)
    await sleep(300)

    await tester.say('/sethome')
    await tester.waitFor(() => held()?.name === 'orange_bed', 'the Home Bed in hand')
    const { Vec3 } = await import('vec3')
    // Two clear blocks in a row, on solid ground, facing away from Tester (the head goes on the far side).
    // Animals standing there would block the bed, so clear them first.
    await tester.say('/kill @e[type=!player,distance=..10]')
    await sleep(300)
    const pos = tester.bot.entity.position.floored()
    const clear = (p) => tester.bot.blockAt(p)?.name === 'air' && tester.bot.blockAt(p.offset(0, -1, 0))?.boundingBox === 'block'
    const [dx, dz] = [[1, 0], [-1, 0], [0, 1], [0, -1]].find(([x, z]) => clear(pos.offset(2 * x, 0, 2 * z)) && clear(pos.offset(3 * x, 0, 3 * z)))
    const foot = pos.offset(2 * dx, 0, 2 * dz)
    await tester.bot.lookAt(foot.offset(0.5, 0, 0.5), true)
    tester.mark()
    await tester.bot.placeBlock(tester.bot.blockAt(foot.offset(0, -1, 0)), new Vec3(0, 1, 0)).catch((e) => console.log(`    placeBlock: ${e.message}`))
    await tester.expectMessage(/^Home 1 set\.$/)
    await tester.waitFor(() => held()?.name === 'stone_sword', 'the sword back after placing')

    await tester.bot.activateBlock(tester.bot.blockAt(foot))
    await tester.expectWindow(/^ʜᴏᴍᴇ 1$/)
    assert.deepEqual([11, 13, 15].map((slot) => tester.item(slot).label), ['ʀᴇɴᴀᴍᴇ', 'ʙᴇᴅ ᴄᴏʟᴏʀ', 'ꜱᴇᴛ ʀᴇꜱᴘᴀᴡɴ ᴘᴏɪɴᴛ'])
    assert.equal(tester.item(13).name, 'orange_bed')
    await tester.click(13)
    await tester.expectWindow(/^ʜᴏᴍᴇ 1$/)
    assert.equal(tester.item(13).name, 'magenta_bed')
    await tester.waitFor(() => tester.bot.blockAt(foot)?.name === 'magenta_bed', 'the bed to turn magenta')
    await tester.click(15)
    await tester.expectMessage(/^Respawn point set\.$/)
    await tester.expectWindow(/^ʜᴏᴍᴇ 1$/)
    assert.deepEqual(tester.item(15).lore, ['Currently your respawn point.'])
    await tester.click(11)
    await tester.answerSign('Base')
    await tester.expectMessage(/^Home 1 renamed\.$/)
    await tester.expectWindow(/^ʙᴀꜱᴇ$/)
    await tester.close()

    await tester.say('/homes')
    await tester.expectWindow(/^ʜᴏᴍᴇꜱ$/)
    // Centered: beds 11-15 and dyes 20-24, two empty columns each side
    assert.equal(tester.item(10), null)
    assert.equal(tester.item(11).name, 'magenta_bed')
    assert.equal(tester.item(11).label, 'ʜᴏᴍᴇ 1 Base')
    assert.deepEqual(tester.item(11).lore, ['Click to teleport to your home'])
    assert.equal(tester.item(12).label, 'ɴᴏ ʜᴏᴍᴇ ꜱᴇᴛ')
    assert.deepEqual(tester.item(13).lore, ['You need Archer+ for this home.'])
    assert.equal(tester.item(15).label, 'ɴᴏ ᴘᴇʀᴍɪꜱꜱɪᴏɴ')
    assert.equal(tester.item(16), null)
    assert.equal(tester.item(20).name, 'magenta_dye')
    await tester.close()
    await tester.say('/tp Tester ~ ~ ~20')
    await sleep(500)
    // Moving during the countdown cancels it
    await tester.say('/homes')
    await tester.expectWindow(/^ʜᴏᴍᴇꜱ$/)
    await tester.click(11)
    await tester.expectActionBar(/^Teleporting in 5s$/)
    await tester.say('/tp Tester ~ ~ ~2')
    await tester.expectMessage(/^Teleport cancelled because you moved\.$/)
    await sleep(1000)
    await tester.say('/homes')
    await tester.expectWindow(/^ʜᴏᴍᴇꜱ$/)
    await tester.click(11)
    await tester.expectActionBar(/^Teleporting in 3s$/, 3000)
    await tester.waitFor(() => tester.bot.entity.position.distanceTo(foot.offset(0.5, 0, 0.5)) < 3, 'Tester to arrive home', 9000)

    await buyer.bot.activateBlock(buyer.bot.blockAt(foot))
    await buyer.expectWindow(/^ᴛᴇꜱᴛᴇʀ'ꜱ ʜᴏᴍᴇ$/)
    assert.equal(buyer.item(13).label, 'Tester')
    assert.deepEqual(buyer.item(13).lore, ["This bed is Tester's home."])
    await buyer.close()

    // Anyone can break a home bed, after confirming; it drops nothing
    const dig = (status) => buyer.bot._client.write('block_dig', { status, location: foot, face: 1, sequence: 0 })
    dig(0)
    await sleep(600)
    dig(2)
    await buyer.expectWindow(/^ʙʀᴇᴀᴋ ʜᴏᴍᴇ$/)
    assert.equal(buyer.item(13).label, "ʙʀᴇᴀᴋ ᴛᴇꜱᴛᴇʀ'ꜱ ʜᴏᴍᴇ")
    assert.deepEqual(buyer.item(13).lore, ["This bed is Tester's home.", 'Breaking it deletes their home.'])
    tester.mark()
    await buyer.click(15)
    await buyer.expectMessage(/^You broke Tester's home\.$/)
    await tester.expectMessage(/^Buyer broke your home 1\.$/)
    await tester.waitFor(() => tester.bot.blockAt(foot)?.name === 'air', 'the bed to be gone')
    await sleep(1000)
    assert.ok(!Object.values(buyer.bot.entities).some((e) => e.name === 'item' && /_bed$/.test(e.getDroppedItem()?.name ?? '')), 'no bed dropped')
    await tester.say('/homes')
    await tester.expectWindow(/^ʜᴏᴍᴇꜱ$/)
    assert.equal(tester.item(11).label, 'ɴᴏ ʜᴏᴍᴇ ꜱᴇᴛ')
    await tester.close()
  })

  await step('hoppers move 12 items a cycle', async () => {
    // A chest over a hopper over a chest, in the air beside Tester: 128 stone across three slots
    const at = tester.bot.entity.position.floored()
    const [x, y, z] = [at.x + 3, 250, at.z]
    await tester.say(`/setblock ${x} ${y - 1} ${z} chest`)
    await tester.say(`/setblock ${x} ${y} ${z} hopper[facing=down]`)
    await tester.say(`/setblock ${x} ${y + 1} ${z} chest{Items:[{Slot:0b,id:"minecraft:stone",count:5},{Slot:1b,id:"minecraft:stone",count:64},{Slot:2b,id:"minecraft:stone",count:59}]}`)
    await sleep(2000)
    await tester.say(`/data get block ${x} ${y - 1} ${z} Items[0].count`)
    const early = Number((await tester.expectMessage(/has the following block data: \d+$/)).match(/(\d+)$/)[1])
    console.log(`    ${early} items after 2s (vanilla moves about 6)`)
    assert.ok(early >= 36, `fast: ${early} items after 2s`)
    await sleep(5000)
    for (const slot of [0, 1]) {
      await tester.say(`/data get block ${x} ${y - 1} ${z} Items[${slot}].count`)
      await tester.expectMessage(/has the following block data: 64$/)
    }
    await tester.say(`/data get block ${x} ${y - 1} ${z} Items[2]`)
    await tester.expectMessage(/^Found no elements matching Items\[2\]$/)
    for (const at of [y, y + 1]) await tester.say(`/setblock ${x} ${at} ${z} air`)
    await tester.say(`/setblock ${x} ${y - 1} ${z} air`)
  })

  await step('/rtp lands on safe ground in each dimension', async () => {
    await buyer.say('/rtp')
    await buyer.expectWindow(/^ʀᴀɴᴅᴏᴍ ᴛᴇʟᴇᴘᴏʀᴛ$/)
    assert.deepEqual([buyer.item(11).label, buyer.item(13).label, buyer.item(15).label], ['ᴏᴠᴇʀᴡᴏʀʟᴅ', 'ɴᴇᴛʜᴇʀ', 'ᴇɴᴅ'])
    assert.equal(buyer.item(11).lore[0], 'Click to randomly teleport')
    assert.match(buyer.item(11).lore[2], /^Players \(2\)$/)
    const from = buyer.bot.entity.position.clone()
    await buyer.click(11)
    await buyer.expectActionBar(/^Teleporting in 5s$/)
    await buyer.expectMessage(/^You teleported to a random location\.$/, 30000)
    await sleep(500)
    const to = buyer.bot.entity.position
    assert.ok(to.distanceTo(from) > 20, 'moved')
    assert.ok(Math.abs(to.x) <= 5001 && Math.abs(to.z) <= 5001, 'within the 5k radius')
    await buyer.say('/rtp overworld')
    await buyer.expectMessage(/^You need to wait another \d+ seconds?\.$/)

    for (const dimension of ['nether', 'end']) {
      await tester.say(`/rtp ${dimension}`)
      await tester.expectMessage(/^You teleported to a random location\.$/, 60000)
      await sleep(1500)
      assert.match(tester.bot.game.dimension, new RegExp(dimension))
      const feet = tester.bot.entity.position.floored()
      const below = tester.bot.blockAt(feet.offset(0, -1, 0))
      assert.ok(below && below.boundingBox === 'block' && !/lava|water|magma|bedrock/.test(below.name), `standing on ${below?.name}`)
      assert.equal(tester.bot.blockAt(feet)?.boundingBox, 'empty')
      assert.equal(tester.bot.blockAt(feet.offset(0, 1, 0))?.boundingBox, 'empty')
      console.log(`    ${dimension}: ${feet} on ${below.name}`)
    }
  })

  console.log(`${passed} checks passed`)
} catch (err) {
  console.error(`FAILED after ${passed} checks:`, err.message)
  process.exitCode = 1
} finally {
  tester.bot?.quit()
  buyer.bot?.quit()
  setTimeout(() => process.exit(), 500)
}

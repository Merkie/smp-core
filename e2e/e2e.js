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
    this.bot.on('message', (msg, position) => position !== 'game_info' && this.messages.push(msg.toString()))
    this.bot.on('windowOpen', (win) => this.windows.push(win))
    this.signs = []
    this.bot._client.on('open_sign_entity', (packet) => this.signs.push(packet))
    this.bot.on('kicked', (reason) => console.log(`${this.name} kicked:`, JSON.stringify(reason)))
    await new Promise((resolve, reject) => {
      this.bot.once('spawn', resolve)
      this.bot.once('error', reject)
      this.bot.once('end', (reason) => reject(new Error(`${this.name} disconnected: ${reason}`)))
    })
    await sleep(1000)
  }

  mark() {
    this.seen = this.messages.length
    this.windowsSeen = this.windows.length
    this.signsSeen = this.signs.length
  }

  /** Waits for the server to open a sign editor, then types text on its first line. */
  async answerSign(text, timeout = 5000) {
    const start = Date.now()
    while (this.signs.length <= (this.signsSeen ?? 0)) {
      if (Date.now() - start > timeout) throw new Error(`${this.name}: no sign opened`)
      await sleep(100)
    }
    const sign = this.signs.at(-1)
    this.mark()
    this.bot._client.write('update_sign', { location: sign.location, isFrontText: sign.isFrontText, text1: text, text2: '', text3: '', text4: '' })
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
    return { name: it.name, count: it.count, label: plain(it.customName), lore: (it.customLore ?? []).map(plain) }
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

  console.log(`${passed} checks passed`)
} catch (err) {
  console.error(`FAILED after ${passed} checks:`, err.message)
  process.exitCode = 1
} finally {
  tester.bot?.quit()
  buyer.bot?.quit()
  setTimeout(() => process.exit(), 500)
}

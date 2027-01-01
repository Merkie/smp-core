// Things that must not be lost, copied or turned into something better: Amethyst items as ingredients
// and in orders, prizes on the ground, and trades just before a crash. On the disposable flat server of e2e.js.
//   MC_PORT=25599 node trades.js                        ends when everything should be on disk
//   kill -9 the server (your own test server, by its process id), start it again, and then
//   MC_PORT=25599 TRADES_STAGE=crash node trades.js     checks that nothing was lost or doubled
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { Player, plain, sleep } from './client.js'

const { Vec3 } = createRequire(import.meta.url)('vec3')
// TRADES_SKIP=2 starts at the third check
let passed = 0
let checked = 0
async function step(name, body) {
  if (checked++ < Number(process.env.TRADES_SKIP ?? 0)) return
  await body()
  passed++
  console.log(`  ok ${name}`)
}

const tester = new Player('Tester')
const buyer = new Player('Buyer')
const command = async (text, expect) => {
  await tester.say(text)
  return expect && tester.expectMessage(expect)
}
const [X, Y, Z] = [60, -60, 60] // the ground of a flat world
const items = (player, name) => player.bot.inventory.items().filter((item) => item.name === name)
const total = (player, name) => items(player, name).reduce((sum, item) => sum + item.count, 0)
const amethyst = (item) => /ᴀᴍᴇᴛʜʏꜱᴛ/.test(plain(item?.customName))
const click = async (player, slot, mode = 0) => {
  await player.bot.clickWindow(slot, 0, mode)
  await sleep(300)
}
/** Puts the first item that fits into a slot of the open window (or the player's own crafting grid). */
async function put(player, slot, fits) {
  const window = player.bot.currentWindow ?? player.bot.inventory
  const from = window.slots.findIndex((item, i) => item && i >= window.inventoryStart && fits(item))
  assert.ok(from >= 0, `nothing to put in slot ${slot}`)
  await click(player, from)
  await click(player, slot)
}
async function openBlock(block) {
  await command(`/setblock ${X} ${Y} ${Z + 2} ${block}`)
  await sleep(500)
  buyer.mark()
  await buyer.bot.activateBlock(buyer.bot.blockAt(new Vec3(X, Y, Z + 2)))
  await buyer.waitFor(() => buyer.bot.currentWindow, `the ${block}`)
  await sleep(400)
}

try {
  await tester.join()
  await buyer.join()

  if (process.env.TRADES_STAGE === 'crash') {
    await step('a crash neither loses nor copies what was won, listed, sold and bought', async () => {
      await sleep(1000)
      assert.equal(items(buyer, 'diamond_sword').filter((i) => plain(i.customName) === 'ᴄᴏᴍᴍᴏɴ ꜱᴡᴏʀᴅ').length, 1, 'the prize')
      assert.equal(total(buyer, 'emerald_block'), 0, 'the listed item is only on /ah')
      assert.equal(total(buyer, 'diamond'), 0, 'the sold diamonds')
      assert.equal(total(buyer, 'ender_pearl'), 16, 'the bought pearls')
      assert.equal(total(tester, 'gold_block'), 0, 'the listed gold')
      assert.equal(total(buyer, 'gold_block'), 7, 'the gold bought on /ah')
      await buyer.say('/ah')
      await buyer.expectWindow(/^ᴀᴜᴄᴛɪᴏɴ/)
      const listed = buyer.bot.currentWindow.slots.slice(0, 45).filter(Boolean).map((i) => i.name)
      assert.ok(listed.includes('emerald_block') && !listed.includes('gold_block'), `listed: ${listed}`)
      await buyer.close()
    })
  } else {
    await command('/clear Buyer')
    await command('/clear Tester')
    await command('/gamemode survival Buyer')
    await command('/kill @e[type=item]')
    await command(`/execute in minecraft:overworld run tp Buyer ${X}.5 ${Y} ${Z}.5 0 0`)
    await command(`/execute in minecraft:overworld run tp Tester ${X + 12}.5 ${Y} ${Z}.5 0 0`)
    await sleep(1500)
    await command(`/fill ${X - 3} ${Y} ${Z - 3} ${X + 3} ${Y + 3} ${Z + 5} air`)

    await step('two Amethyst Elytras don\'t make a plain one, in the grid or in a crafter', async () => {
      await command('/give Buyer elytra[damage=100] 1')
      await command('/give Buyer elytra[damage=100] 1')
      await sleep(400)
      await put(buyer, 1, (i) => i.name === 'elytra')
      await put(buyer, 2, (i) => i.name === 'elytra')
      assert.equal(buyer.bot.inventory.slots[0]?.name, 'elytra', 'plain ones can still be repaired')
      await click(buyer, 0, 1)
      await command('/clear Buyer')
      await command('/smp amethyst Buyer elytra 2')
      await sleep(500)
      await put(buyer, 1, amethyst)
      await put(buyer, 2, amethyst)
      assert.equal(buyer.bot.inventory.slots[0], null, 'no result')
      await click(buyer, 1, 1)
      await click(buyer, 2, 1)
      assert.equal(items(buyer, 'elytra').filter(amethyst).length, 2, 'both come back')

      await command('/clear Buyer')
      await command('/smp amethyst Buyer elytra 2')
      await command(`/setblock ${X + 2} ${Y} ${Z} crafter`)
      for (const slot of [0, 1]) await command(`/item replace block ${X + 2} ${Y} ${Z} container.${slot} from entity Buyer hotbar.${slot}`, /Replaced|slot/i)
      await command(`/setblock ${X + 2} ${Y + 1} ${Z} redstone_block`)
      await sleep(1500)
      await command(`/execute if items block ${X + 2} ${Y} ${Z} container.* elytra`, /Count: 2/i)
      await command(`/fill ${X + 2} ${Y} ${Z} ${X + 2} ${Y + 1} ${Z} air`)
      await command('/kill @e[type=item]')
    })

    await step('an Amethyst Drill gives nothing in an anvil and a grindstone', async () => {
      await command('/clear Buyer')
      await command('/xp set Buyer 100 levels')
      await command('/smp amethyst Buyer drill 1')
      await command('/give Buyer netherite_pickaxe 1')
      await sleep(400)
      await openBlock('anvil')
      await put(buyer, 0, (i) => i.name === 'netherite_pickaxe' && !amethyst(i))
      await put(buyer, 1, amethyst)
      await sleep(400)
      assert.equal(buyer.bot.currentWindow.slots[2], null, 'anvil')
      await buyer.close()
      await openBlock('grindstone')
      await put(buyer, 0, amethyst)
      await sleep(400)
      assert.equal(buyer.bot.currentWindow.slots[2], null, 'grindstone')
      await buyer.close()
      assert.equal(items(buyer, 'netherite_pickaxe').length, 2, 'both come back')
    })

    await step('an order for a Netherite Pickaxe doesn\'t take an Amethyst Drill', async () => {
      await command('/clear Buyer')
      await command('/smp amethyst Buyer drill 1')
      await command('/give Buyer netherite_pickaxe 1')
      await command('/eco give Tester 1m')
      await tester.say('/orders')
      await tester.expectWindow(/^ᴏʀᴅᴇʀꜱ/)
      await tester.click(51)
      await tester.expectWindow(/ʏᴏᴜʀ ᴏʀᴅᴇʀꜱ$/)
      await tester.click(tester.bot.currentWindow.slots.findIndex((i) => plain(i?.customName) === 'New Order'))
      await tester.expectWindow(/ɴᴇᴡ ᴏʀᴅᴇʀ$/)
      await tester.click(12)
      await tester.expectWindow(/ꜱᴇʟᴇᴄᴛ ɪᴛᴇᴍ$/)
      await tester.click(50)
      await tester.answerSign('netherite pickax')
      await tester.expectWindow(/ꜱᴇʟᴇᴄᴛ ɪᴛᴇᴍ$/)
      await tester.click(0)
      for (const [slot, typed] of [[13, '2'], [14, '20k']]) {
        await tester.expectWindow(/ɴᴇᴡ ᴏʀᴅᴇʀ$/)
        await tester.click(slot)
        await tester.answerSign(typed)
      }
      await tester.expectWindow(/ɴᴇᴡ ᴏʀᴅᴇʀ$/)
      await tester.click(16)
      await tester.expectMessage(/^You ordered 2 Netherite Pickaxe\.$/)
      await tester.close()
      await buyer.say('/orders')
      await buyer.expectWindow(/^ᴏʀᴅᴇʀꜱ/)
      await buyer.click(buyer.bot.currentWindow.slots.findIndex((i) => i?.name === 'netherite_pickaxe'))
      await buyer.expectWindow(/ᴅᴇʟɪᴠᴇʀ ɪᴛᴇᴍꜱ$/)
      await buyer.shiftIn('netherite_pickaxe')
      await buyer.shiftIn('netherite_pickaxe')
      buyer.mark()
      await buyer.close()
      await buyer.expectMessage(/^\+\$20K$/)
      await sleep(400)
      assert.deepEqual(items(buyer, 'netherite_pickaxe').map(amethyst), [true], 'the plain one is delivered, the drill comes back')
    })

    await step('only its owner can pick up an item that didn\'t fit', async () => {
      await command('/clear Buyer')
      await command('/give Buyer dirt 2304')
      await sleep(400)
      await command('/smp amethyst Buyer drill 1')
      await command(`/execute in minecraft:overworld run tp Tester ${X}.5 ${Y} ${Z}.5`)
      await sleep(3500)
      assert.equal(items(tester, 'netherite_pickaxe').length, 0, 'Tester stands on it')
      await command(`/execute positioned ${X} ${Y} ${Z} if entity @e[type=item,distance=..5]`, /passed/i)
      await command('/clear Buyer dirt')
      await buyer.waitFor(() => items(buyer, 'netherite_pickaxe').some(amethyst), 'the drill')
    })

    await step('what is on the cursor or in a crafting grid when somebody leaves is still theirs', async () => {
      await command(`/execute in minecraft:overworld run tp Tester ${X + 12}.5 ${Y} ${Z}.5 0 0`)
      const half = (window) => buyer.bot.clickWindow(window.slots.findIndex((i, slot) => i?.name === 'dirt' && slot >= window.inventoryStart), 1, 0)
      const cases = {
        'the cursor': () => half(buyer.bot.inventory),
        'the cursor at a chest': async () => {
          await openBlock('chest')
          await half(buyer.bot.currentWindow)
        },
        'a crafting table': async () => {
          await openBlock('crafting_table')
          await half(buyer.bot.currentWindow)
          for (const slot of [1, 2, 5]) await buyer.bot.clickWindow(slot, 1, 0) // one into each, 29 stay on the cursor
        },
      }
      for (const [where, hold] of Object.entries(cases)) {
        await command('/clear Buyer')
        await command('/give Buyer dirt 64')
        await sleep(400)
        await hold()
        await sleep(300)
        buyer.bot.quit()
        await sleep(1200)
        await command('/execute unless entity @e[type=item]', /passed/i)
        await buyer.join()
        await sleep(1000)
        assert.equal(total(buyer, 'dirt'), 64, where)
      }
    })

    await step('won, listed, sold and bought: on disk without waiting for the game', async () => {
      await command('/clear Buyer')
      await command('/clear Tester')
      await command('/smp keys set Buyer common 1')
      await command('/eco give Buyer 1m')
      await command('/give Buyer emerald_block 3')
      await command('/give Buyer diamond 64')
      await command('/give Tester gold_block 7')
      await sleep(400)
      await command('/save-all flush')
      await sleep(1500)
      await buyer.say('/crates common')
      await buyer.expectWindow(/^ᴄʜᴏᴏꜱᴇ 1 ɪᴛᴇᴍ$/)
      buyer.mark()
      await buyer.click(14)
      await buyer.expectMessage(/^You opened a Common Crate/, 15000)
      for (const [player, name, price] of [[buyer, 'emerald_block', '5k'], [tester, 'gold_block', '2k']]) {
        await player.bot.equip(items(player, name)[0], 'hand')
        await player.say(`/ah sell ${price}`)
        await player.expectWindow(/^ᴄᴏɴꜰɪʀᴍ ʟɪꜱᴛɪɴɢ$/)
        await player.click(15)
        await player.expectMessage(/^You listed /)
      }
      await buyer.say('/ah')
      await buyer.expectWindow(/^ᴀᴜᴄᴛɪᴏɴ/)
      await buyer.click(buyer.bot.currentWindow.slots.findIndex((i) => i?.name === 'gold_block'))
      await buyer.expectWindow(/ᴄᴏɴꜰɪʀᴍ/)
      await buyer.click(15)
      await buyer.expectMessage(/^Purchased 7x /)
      await buyer.close()
      await buyer.say('/sell')
      await buyer.expectWindow(/ꜱᴇʟʟ$/)
      await buyer.shiftIn('diamond')
      buyer.mark()
      await buyer.close()
      await buyer.expectMessage(/^\+\$/)
      await buyer.say('/shop gear')
      await buyer.expectWindow(/ɢᴇᴀʀ$/)
      await buyer.click(buyer.bot.currentWindow.slots.findIndex((i) => i?.name === 'ender_pearl'))
      await buyer.expectWindow(/^ʙᴜʏɪɴɢ/)
      if (buyer.item(13).count < 16) {
        await buyer.click(17)
        await buyer.expectWindow(/^ʙᴜʏɪɴɢ/)
      }
      await buyer.click(23)
      await buyer.expectMessage(/^You bought 16 Ender Pearl/)
      await buyer.close()
      await sleep(2500) // /sell and /shop are written about a second later
    })
  }
  console.log(`${passed} checks passed`)
  if (!process.env.TRADES_STAGE) console.log('READY for the crash')
  if (process.env.TRADES_WAIT) await sleep(Number(process.env.TRADES_WAIT))
} catch (err) {
  console.error(`FAILED after ${passed} checks:`, err.message)
  process.exitCode = 1
} finally {
  tester.bot?.quit()
  buyer.bot?.quit()
  setTimeout(() => process.exit(), 500)
}

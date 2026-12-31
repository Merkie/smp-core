// Crates, names and the + rank with an end, on the disposable server of e2e.js (it can run before or after it).
// SMPCORE_FOLDER is the server's plugins/SMPCore folder: the checks write their own crates.yml and
// names there, and put the files back at the end.
//   MC_PORT=25599 SMPCORE_FOLDER=/path/to/server/plugins/SMPCore node crates.js
import assert from 'node:assert/strict'
import { copyFileSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { Vec3 } from 'vec3'
import { Player, plain, sleep } from './client.js'

const folder = process.env.SMPCORE_FOLDER
if (!folder) throw new Error('Set SMPCORE_FOLDER to the test server\'s plugins/SMPCore folder.')
const files = ['config.yml', 'crates.yml']
const CRATES = `crates:
  sky:
    name: Sky
    color: "#FFC53D"
    mode: random
    rewards:
      - {item: netherite_helmet, enchants: {protection: 4, unbreaking: 3}}
  tools:
    name: "{amethyst}"
    color: amethyst
    block: ender_chest
    mode: random
    rewards:
      - {amethyst: water_bucket, hours: 5}
  cages:
    name: Cage
    color: "#A98BFF"
    block: spawner
    mode: random
    rewards:
      - {spawners: [creeper, pig]}
  mixed:
    name: Mixed
    color: "#7ED957"
    mode: random
    rewards:
      - {money: 5k, weight: 3}
      - {shards: 25}
`

let passed = 0
async function step(name, body) {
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
const slots = (player) => player.bot.currentWindow.slots.slice(0, player.bot.currentWindow.inventoryStart)
const shines = (player, slot) => player.bot.currentWindow.slots[slot].components.some((c) => c.type === 'enchantment_glint_override' && c.data)
const held = (player, name) => player.bot.inventory.items().filter((item) => item.name === name)

/** Opens a random crate from its menu and waits for the message with the reward. */
async function openCrate(crate, title, message) {
  await buyer.say(`/crates ${crate}`)
  await buyer.expectWindow(title)
  const button = slots(buyer).findIndex((item) => item?.name === 'tripwire_hook')
  buyer.mark()
  await buyer.click(button)
  return message && buyer.expectMessage(message, 15000)
}

for (const file of files) copyFileSync(join(folder, file), join(folder, `${file}.e2e`))
try {
  await tester.join()
  await buyer.join()
  await tester.say('/clear Buyer')

  await step('the four crates of BagelSMP let the player choose', async () => {
    await command('/smp keys set Buyer common 1')
    await command('/smp keys set Buyer prime 4')
    await command('/smp keys set Buyer gold 0')
    await buyer.say('/keys')
    await buyer.expectMessage(/Common 1 \| Prime 4 \| Gold 0 \| Amethyst \d+/)
    await buyer.say('/crates menu')
    await buyer.expectWindow(/^ᴄʀᴀᴛᴇꜱ$/)
    assert.deepEqual([10, 12, 14, 16].map((slot) => buyer.item(slot).label), ['ᴄᴏᴍᴍᴏɴ ᴄʀᴀᴛᴇ', 'ᴘʀɪᴍᴇ ᴄʀᴀᴛᴇ', 'ɢᴏʟᴅ ᴄʀᴀᴛᴇ', 'ᴀᴍᴇᴛʜʏꜱᴛ ᴄʀᴀᴛᴇ'])
    await buyer.click(10)
    await buyer.expectWindow(/^ᴄʜᴏᴏꜱᴇ 1 ɪᴛᴇᴍ$/)
    assert.equal(buyer.item(10).name, 'diamond_helmet')
    buyer.mark()
    await buyer.click(14)
    await buyer.expectMessage(/^You opened a Common Crate and chose Common Sword!$/, 15000)
    assert.equal(plain(held(buyer, 'diamond_sword')[0].customName), 'ᴄᴏᴍᴍᴏɴ ꜱᴡᴏʀᴅ')
    await buyer.say('/keys')
    await buyer.expectMessage(/Common 0 \| Prime 4/)
    await command('/give Buyer bucket 1')
    await command('/smp amethyst Buyer drill 1')
    await buyer.waitFor(() => held(buyer, 'netherite_pickaxe').length === 1, 'the drill')
    assert.equal(plain(held(buyer, 'netherite_pickaxe')[0].customName), 'ᴀᴍᴇᴛʜʏꜱᴛ ᴅʀɪʟʟ')
  })

  await step('/smp reload says what is wrong with crates.yml and changes nothing', async () => {
    writeFileSync(join(folder, 'crates.yml'), CRATES.replace('netherite_helmet', 'netherite_hat'))
    await tester.say('/smp reload')
    await tester.expectMessage(/sky, reward 1: there is no item called netherite_hat\./)
    await command('/smp keys give Buyer sky 1', /There is no crate called sky\. Use common, prime, gold, amethyst\./)
  })

  await step('new names reach commands, items that players have, and the sidebar', async () => {
    writeFileSync(join(folder, 'crates.yml'), CRATES)
    writeFileSync(join(folder, 'config.yml'), readFileSync(join(folder, 'config.yml'), 'utf8')
      .replace(/^names:\n(  .*\n)*/m, '')
      .replace(/^( {2}keyall-crate:).*$/m, '$1 sky') + `
names:
  amethyst: Cloud
  amethyst-color: "#8FD8FF"
  shard: Star
  shards: Stars
  shard-color: "#FFD65C"
  shard-icon: nether_star
`)
    await command('/smp reload', /reloaded/i)
    await command('/smp stars set Buyer 7')
    for (const word of ['stars', 'shards']) {
      await buyer.say(`/${word}`)
      await buyer.expectMessage(/^You have ★7\.$/)
    }
    assert.ok(buyer.commands.includes('stars') && !buyer.commands.includes('shards'), 'only /stars is suggested')
    await buyer.waitFor(() => plain(held(buyer, 'netherite_pickaxe')[0]?.customName) === 'ᴄʟᴏᴜᴅ ᴅʀɪʟʟ', 'the drill\'s new name')
    await sleep(1500)
    assert.ok(buyer.sidebar().some((line) => line.text === '★ Stars 7' && /ffd65c/i.test(line.raw)), 'sidebar')
    await buyer.say('/shop')
    await buyer.expectWindow(/^ꜱʜᴏᴘ$/)
    assert.deepEqual([buyer.item(15).name, buyer.item(15).label, buyer.item(15).lore], ['nether_star', 'ꜱᴛᴀʀ ꜱʜᴏᴘ', ['Click to view the Star Shop']])
    await buyer.close()
    await buyer.say('/shop stars')
    await buyer.expectWindow(/^ꜱʜᴏᴘ - ꜱᴛᴀʀꜱ$/)
    const pig = slots(buyer).findIndex((item) => plain(item?.customName) === 'ᴘɪɢ ꜱᴘᴀᴡɴᴇʀ')
    assert.deepEqual(buyer.item(pig).lore, ['Buy Price: 750x Stars'])
    await buyer.click(pig)
    await buyer.expectWindow(/^ʙᴜʏɪɴɢ ᴘɪɢ ꜱᴘᴀᴡɴᴇʀ$/)
    await buyer.click(23)
    await buyer.expectMessage(/^You don't have enough Stars\.$/)
    await buyer.close()
    await command('/smp config set server.name Sky', /now Sky/) // without a name, setup asks for one first
    await tester.say('/smp setup')
    await tester.expectWindow(/^ꜱᴍᴘ ꜱᴇᴛᴜᴘ$/)
    await tester.click(25) // the AFK area is where Tester stands
    await tester.expectWindow(/^ꜱᴍᴘ ꜱᴇᴛᴜᴘ$/)
    assert.ok(tester.item(25).lore.includes('1 Star a minute (/afk)'), tester.item(25).lore.join('|'))
    await tester.close()
    await buyer.say('/afk')
    await buyer.waitFor(() => buyer.subtitles.includes('Earn 1 Star per minute'), 'the title', 10000)
  })

  await step('/smp crates rename adds old keys to the new crate', async () => {
    await command('/smp keys set Buyer sky 2')
    await command('/smp crates rename prime sky', /^The prime keys of \d+ players? (is|are) now sky keys\.$/)
    await buyer.say('/keys')
    await buyer.expectMessage(/Sky 6 \| Cloud 0 \| Cage 0 \| Mixed 0/)
  })

  await step('a random crate shows what is inside and gives one reward', async () => {
    await buyer.say('/crates sky')
    await buyer.expectWindow(/^Sky Crate$/)
    assert.deepEqual([buyer.item(4).name, buyer.item(4).label], ['netherite_helmet', ''])
    assert.deepEqual(buyer.item(4).lore.at(-1), 'Chance: 100%')
    assert.deepEqual([buyer.item(22).name, buyer.item(22).label, buyer.item(22).count, buyer.item(22).lore], ['tripwire_hook', 'Open', 6, ['Your keys: 6']])
    assert.ok(shines(buyer, 22), 'the key shines')
    assert.deepEqual([21, 23].map((slot) => [buyer.item(slot).name, buyer.item(slot).label]), Array(2).fill(['lime_stained_glass_pane', 'Open']))
    await buyer.close()
    await openCrate('sky', /^Sky Crate$/, /^You opened a Sky Crate and got Netherite Helmet!$/)
    assert.equal(held(buyer, 'netherite_helmet').length, 1)
    await command('/smp keys set Buyer mixed 1')
    await openCrate('mixed', /^Mixed Crate$/, /^You opened a Mixed Crate and got (\$5K|25 Stars)!$/)
    await openCrate('mixed', /^Mixed Crate$/)
    await buyer.expectMessage(/^You need a Mixed Key to open this crate\.$/)
    assert.deepEqual([buyer.item(22).label, buyer.item(22).lore, shines(buyer, 22), buyer.item(21)], ['You need a Mixed Key', ['Your keys: 0'], false, null])
    await buyer.close()
  })

  await step('two spawners at once, and hours on a bucket', async () => {
    await command('/smp keys set Buyer cages 1')
    await openCrate('cages', /^Cage Crate$/, /^You opened a Cage Crate and got Creeper and Pig Spawners!$/)
    assert.equal(held(buyer, 'spawner').length, 2)
    await command('/smp keys set Buyer tools 1')
    await openCrate('tools', /^Cloud Crate$/, /^You opened a Cloud Crate and got Cloud Water Bucket!$/)
    await sleep(500)
    const lore = held(buyer, 'water_bucket')[0].customLore.map(plain).join('\n')
    assert.match(lore, /[45]h/, `time left on the bucket: ${lore}`)
  })

  await step('leaving during the opening loses nothing', async () => {
    const before = held(buyer, 'netherite_helmet').length
    await openCrate('sky', /^Sky Crate$/)
    await sleep(300)
    buyer.bot.quit()
    await sleep(1000)
    await buyer.join()
    await buyer.waitFor(() => held(buyer, 'netherite_helmet').length === before + 1, 'the helmet after joining again')
    assert.ok(buyer.messages.some((m) => /^You got Netherite Helmet from your Sky Crate\.$/.test(m)), 'message')
    await buyer.say('/keys')
    await buyer.expectMessage(/Sky 4 /)
  })

  await step('bought days of the + rank add up, and the time left shows', async () => {
    await command('/smp plus give Buyer 7', /^Gave Buyer .*\+ for 7 days\.$/)
    await command('/smp plus give Buyer 3', /^Gave Buyer .*\+ for 3 more days\.$/)
    await sleep(1500)
    assert.ok(buyer.sidebar().some((line) => /\+ 9d 23h/.test(line.text)), 'sidebar')
    await command('/smp plus list', /Buyer.*9d 23h/)
    await command('/smp plus give Buyer', /^Gave Buyer .*\+\.$/)
    await command('/smp plus give Buyer 7', /already has .*\+ for good\.$/)
    await command('/smp plus remove Buyer', /^Took /)
  })

  await step('six homes fit in the menu', async () => {
    await command('/smp config set homes.limit 3', /now 3/)
    await command('/smp config set homes.plus-limit 6', /now 6/)
    await buyer.say('/homes')
    await buyer.expectWindow(/^ʜᴏᴍᴇꜱ$/)
    const beds = slots(buyer).slice(9, 18).map((item) => item ? item.customLore?.map(plain).join(' ') ?? '' : null)
    assert.deepEqual(beds.map((lore) => lore !== null && /for this home/.test(lore)), [false, false, false, false, false, true, true, true, false], JSON.stringify(beds))
    await buyer.close()
  })

  await step('no home in a world of homes.blocked-worlds', async () => {
    const bed = () => buyer.bot.inventory.items().some((item) => item.name.endsWith('_bed'))
    await command('/smp config set homes.blocked-worlds world', /now world/)
    await buyer.say('/sethome')
    await buyer.expectMessage(/^You can't set a home here\.$/)
    await sleep(500)
    assert.ok(!bed(), 'no bed')
    await command('/smp config set homes.blocked-worlds none', /homes\.blocked-worlds is now/)
    await buyer.say('/sethome')
    await buyer.waitFor(bed, 'the Home Bed')
    // Blocked while it's in hand
    await command('/smp config set homes.blocked-worlds world_nether,world', /now world_nether,world/)
    const at = buyer.bot.entity.position.floored().offset(2, 0, 0)
    await tester.say(`/fill ${at.x} ${at.y} ${at.z} ${at.x + 1} ${at.y} ${at.z} air`)
    await buyer.bot.lookAt(at.offset(0.5, 0, 0.5), true)
    buyer.mark()
    await buyer.bot.placeBlock(buyer.bot.blockAt(at.offset(0, -1, 0)), new Vec3(0, 1, 0)).catch(() => {})
    await buyer.expectMessage(/^You can't set a home here\.$/)
    await buyer.waitFor(() => !bed(), 'the bed to go')
    assert.equal(buyer.bot.blockAt(at).name, 'air')
  })

  console.log(`${passed} checks passed`)
} catch (err) {
  console.error(`FAILED after ${passed} checks:`, err.message)
  process.exitCode = 1
} finally {
  for (const file of files) {
    copyFileSync(join(folder, `${file}.e2e`), join(folder, file))
    rmSync(join(folder, `${file}.e2e`))
  }
  await tester.say('/smp reload').catch(() => {})
  tester.bot?.quit()
  buyer.bot?.quit()
  setTimeout(() => process.exit(), 500)
}

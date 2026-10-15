// World checks that need real terrain: /rtp's safe spots and the Mob Spawning setting. Run against a
// local Paper server with a normal (not flat) world, difficulty normal, online-mode=false and
// "Tester" in ops.json. It takes about two minutes.
//   MC_PORT=25598 MC_VERSION=1.21.11 node world.js
import assert from 'node:assert/strict'
import mineflayer from 'mineflayer'

const HOST = process.env.MC_HOST ?? 'localhost'
const PORT = Number(process.env.MC_PORT ?? 25598)
const VERSION = process.env.MC_VERSION ?? '1.21.11'
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

const bot = mineflayer.createBot({ host: HOST, port: PORT, version: VERSION, username: 'Tester', auth: 'offline', hideErrors: true, physicsEnabled: false })
const messages = []
bot.on('message', (msg, position) => position !== 'game_info' && messages.push(msg.toString()))
await new Promise((resolve, reject) => {
  bot.once('spawn', resolve)
  bot.once('end', (reason) => reject(new Error(`disconnected: ${reason}`)))
})
await sleep(1000)

async function command(text, expect, timeout = 5000) {
  const seen = messages.length
  bot.chat(text)
  if (!expect) return sleep(500)
  const start = Date.now()
  while (Date.now() - start < timeout) {
    const found = messages.slice(seen).find((m) => expect.test(m))
    if (found) return found
    await sleep(100)
  }
  throw new Error(`no message matching ${expect} after ${text}. Recent: ${JSON.stringify(messages.slice(-5))}`)
}

const hostile = () => Object.values(bot.entities).filter((e) => e.type === 'hostile').length

try {
  await command('/difficulty normal')

  const unsafe = /water|lava|magma|fire|cactus|powder_snow|bedrock/
  const tries = { overworld: 10, nether: 5, end: 5 }
  for (const [dimension, count] of Object.entries(tries)) {
    for (let i = 0; i < count; i++) {
      const start = Date.now()
      await command(`/rtp ${dimension}`, /^You teleported to a random location\.$|Couldn't find a safe spot/, 60000)
      await sleep(1500)
      const feet = bot.entity.position.floored()
      const below = bot.blockAt(feet.offset(0, -1, 0))
      const ocean = dimension === 'overworld' && /passed/.test(await command('/execute if biome ~ ~ ~ #minecraft:is_ocean', /^Test (passed|failed)/))
      console.log(`  ${dimension} ${i + 1}: ${feet} on ${below?.name} (${Date.now() - start} ms)`)
      assert.ok(below?.boundingBox === 'block' && !unsafe.test(below.name), `solid, safe ground (got ${below?.name})`)
      assert.equal(bot.blockAt(feet)?.boundingBox, 'empty')
      assert.equal(bot.blockAt(feet.offset(0, 1, 0))?.boundingBox, 'empty')
      assert.ok(!ocean, 'not in an ocean')
    }
  }
  console.log('  ok /rtp found safe ground every time')

  // Back on land in the overworld, at night: mobs spawn around a player with Mob Spawning on, and not with it off
  await command('/rtp overworld', /^You teleported to a random location\.$/, 60000)
  for (const on of [true, false]) {
    if (!on) {
      bot.chat('/settings')
      await sleep(1500)
      await bot.clickWindow(bot.currentWindow.slots.findIndex((item) => item?.name === 'zombie_head'), 0, 0) // Mob Spawning
      await sleep(500)
      bot.closeWindow(bot.currentWindow)
    }
    await command('/time set midnight')
    await command('/kill @e[type=!player]')
    await sleep(2000)
    let most = 0
    for (let i = 0; i < 6; i++) {
      await sleep(5000)
      await command('/time set midnight')
      most = Math.max(most, hostile())
    }
    console.log(`  Mob Spawning ${on ? 'on' : 'off'}: ${most} hostile mobs nearby within 32 seconds`)
    if (on) assert.ok(most > 0, 'hostile mobs spawn with the setting on')
    else assert.equal(most, 0, 'no hostile mobs with the setting off')
  }
  bot.chat('/settings')
  await sleep(1500)
  await bot.clickWindow(bot.currentWindow.slots.findIndex((item) => item?.name === 'zombie_head'), 0, 0)
  console.log('  ok Mob Spawning')
} catch (err) {
  console.error('FAILED:', err.message)
  process.exitCode = 1
} finally {
  bot.quit()
  setTimeout(() => process.exit(), 500)
}

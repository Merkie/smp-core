// The Cupid Set on a local Paper server: Tester (an operator) wears it, Buyer watches.
//   MC_PORT=25599 MC_VERSION=1.21.11 node cupid.js
import assert from 'node:assert/strict'
import { Player, sleep } from './client.js'

const wearer = new Player('Tester')
const viewer = new Player('Buyer')
let failed = 0
async function step(name, body) {
  try {
    await body()
    console.log(`  ok ${name}`)
  } catch (e) {
    failed++
    console.log(`  FAILED ${name}: ${e.message.slice(0, 300)}`)
  }
}

/** Runs a command as Tester and returns what it answered. */
async function ask(command) {
  const from = wearer.messages.length
  await wearer.say(command)
  await sleep(500)
  return wearer.messages.slice(from).join('\n')
}
const displays = async () => Number(/count: (\d+)/i.exec(await ask('/execute if entity @e[type=block_display]'))?.[1] ?? 0)
// One answer line per passenger
const riding = async () => (await ask('/execute as Tester on passengers if entity @s')).split('\n').filter((l) => /test passed/i.test(l)).length
const attribute = async (name) => Number(/is (-?[\d.]+)/.exec(await ask(`/attribute Tester minecraft:${name} get`))?.[1])

/** Counts what a client is told about the model. */
function watch(player) {
  const seen = { displays: new Set(), riders: 0, hearts: 0, poses: 0 }
  const client = player.bot._client
  const type = player.bot.registry.entitiesByName.block_display.id
  client.on('spawn_entity', (p) => p.type === type && seen.displays.add(p.entityId))
  client.on('entity_destroy', (p) => p.entityIds.forEach((id) => seen.displays.delete(id)))
  client.on('set_passengers', (p) => (seen.riders = p.passengers.length))
  client.on('entity_metadata', (p) => seen.displays.has(p.entityId) && seen.poses++)
  client.on('world_particles', (p) => JSON.stringify(p.particle ?? p).includes('heart') && seen.hearts++)
  return seen
}

try {
  await wearer.join()
  await viewer.join()
  const mine = watch(wearer)
  const theirs = watch(viewer)
  await wearer.say('/clear Tester')
  await wearer.say('/effect clear Tester')
  await wearer.say('/gamemode survival Tester')
  await wearer.say('/tp Buyer Tester')
  let parts = 0

  await step('the four pieces can be given and worn', async () => {
    await wearer.say('/smp cupid Tester set')
    await sleep(700)
    for (const [slot, item] of [['head', 'leather_helmet'], ['torso', 'leather_chestplate'], ['legs', 'leather_leggings'], ['feet', 'leather_boots']]) {
      const stack = wearer.bot.inventory.items().find((i) => i.name === item)
      assert.ok(stack, `no ${item}`)
      await wearer.bot.equip(stack, slot)
      await sleep(250)
    }
    await sleep(1500)
  })
  await step('it protects like netherite, with extra hearts', async () => {
    assert.equal(await attribute('armor'), 20)
    assert.equal(await attribute('armor_toughness'), 12)
    assert.ok(Math.abs((await attribute('knockback_resistance')) - 0.4) < 0.01)
    assert.equal(await attribute('max_health'), 28)
    const chest = await ask('/data get entity Tester equipment.chest')
    assert.match(chest, /max_damage"?: 592/)
    assert.match(chest, /netherite_ingot/)
  })
  await step('the full set gives its effects', async () => {
    const effects = await ask('/data get entity Tester active_effects')
    for (const e of ['speed', 'strength', 'regeneration']) assert.match(effects, new RegExp(e))
  })
  await step('the viewer sees the model riding the wearer; the wearer does not', async () => {
    parts = await riding()
    assert.ok(parts > 50, `${parts} riders`)
    assert.equal(theirs.displays.size, parts)
    assert.equal(theirs.riders, parts)
    assert.equal(mine.displays.size, 0)
  })
  await step('it animates and drops hearts', async () => {
    const before = theirs.poses
    await sleep(9000)
    assert.ok(theirs.poses > before + 100, `${theirs.poses - before} updates`)
    assert.ok(theirs.hearts > 0, 'no heart particles in 9 seconds')
  })
  for (const [name, command] of [['/tp', '/tp Tester ~40 ~ ~'], ['/tp to another world', '/execute in minecraft:the_nether run tp Tester 0 100 0'], ['/tp back', '/execute in minecraft:overworld run tp Tester 0 -60 0']]) {
    await step(`${name} works while wearing it, leaving nothing behind`, async () => {
      const from = await ask('/data get entity Tester Pos')
      await wearer.say(command)
      await sleep(1500)
      assert.notEqual(await ask('/data get entity Tester Pos'), from, 'did not move')
      assert.equal(await riding(), parts)
      assert.equal(await displays(), parts)
    })
  }
  await step('SMPCore teleports work while wearing it (/tpa)', async () => {
    await wearer.say('/tp Tester 30 -60 30')
    await sleep(700)
    const confirm = async (player) => {
      await sleep(800)
      const slot = player.bot.currentWindow?.slots.findIndex((s) => s?.name === 'lime_stained_glass_pane') ?? -1
      if (slot >= 0) await player.click(slot)
    }
    await wearer.say('/tpa Buyer')
    await confirm(wearer)
    await viewer.say('/tpaccept')
    await confirm(viewer)
    await sleep(7000)
    const at = /\[(-?[\d.]+)d/.exec(await ask('/data get entity Tester Pos'))?.[1]
    const buyer = /\[(-?[\d.]+)d/.exec(await ask('/data get entity Buyer Pos'))?.[1]
    assert.ok(Math.abs(at - buyer) < 1, `wearer at ${at}, viewer at ${buyer}`)
    assert.equal(await riding(), parts)
  })
  await step('a newcomer is shown the body the way Buyer sees it (needs PacketEvents)', async () => {
    const guest = new Player('Guest')
    await guest.join()
    try {
      await wearer.say('/gamemode spectator Guest')
      await wearer.say('/tp Guest ~600 200 ~600')
      // Looking round pulls the body to 90 degrees; looking back to 45 leaves it there
      for (const yaw of [0, 90, 140, 45]) {
        wearer.bot._client.write('look', { yaw, pitch: 0, flags: { onGround: true, hasHorizontalCollision: false } })
        await sleep(500)
      }
      const id = wearer.bot.entity.id
      const told = []
      guest.bot._client.on('spawn_entity', (p) => p.entityId === id && told.push(p.headPitch))
      guest.bot._client.on('entity_head_rotation', (p) => p.entityId === id && told.push(p.headYaw))
      await wearer.say('/tp Guest Tester')
      await sleep(1500)
      const angles = told.map((angle) => (angle * 360) / 256)
      // Angles are sent in steps of 1.4 degrees
      assert.ok(angles.length === 2 && Math.abs(angles[0] - 90) < 3 && Math.abs(angles[1] - 45) < 3, `told ${angles}, not the body at 90 and then the head at 45`)
      assert.equal(await displays(), parts)
    } finally {
      guest.bot.quit()
    }
  })
  await step('invisibility hides it', async () => {
    await wearer.say('/effect give Tester invisibility 5')
    await sleep(800)
    assert.equal(await displays(), 0)
    await wearer.say('/effect clear Tester invisibility')
    await sleep(800)
    assert.equal(await displays(), parts)
  })
  await step('taking the chestplate off removes it', async () => {
    await wearer.bot.unequip('torso')
    await sleep(800)
    assert.equal(await displays(), 0)
    await wearer.bot.equip(wearer.bot.inventory.items().find((i) => i.name === 'leather_chestplate'), 'torso')
    await sleep(800)
    assert.equal(await displays(), parts)
  })
  await step('dying replaces it', async () => {
    const before = [...theirs.displays]
    await wearer.say('/gamerule keep_inventory true')
    await wearer.say('/kill Tester')
    await sleep(2000) // the bot respawns at once
    assert.ok(before.every((id) => !theirs.displays.has(id)), 'the old model is still there')
    assert.equal(await displays(), parts)
  })
  await step('leaving removes it', async () => {
    wearer.bot.quit()
    await sleep(1500)
    assert.equal(theirs.displays.size, 0)
  })
} finally {
  wearer.bot?.quit()
  viewer.bot?.quit()
}
console.log(failed ? `${failed} FAILED` : 'all passed')
process.exit(failed ? 1 : 0)

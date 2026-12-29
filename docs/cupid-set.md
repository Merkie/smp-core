# Cupid Set

![The Cupid model from six sides](cupid-set.png)

Dyed leather armor given with `/smp cupid`. Each piece has netherite's armor, toughness, knockback resistance and durability, doesn't burn, and is repaired with netherite ingots. On top of that: Protection V, Unbreaking IV, Mending, one extra heart per piece, and the usual enchantments for its slot. Wearing all four gives Regeneration I, Strength I and Speed II. Pieces can't be sold with /sell, delivered to /orders, re-dyed, washed or crafted together.

Whoever wears the chestplate gets the model: 113 block displays riding them (`CupidShape` is the geometry, `CupidModel` the live part). The wings flap, the heart beats and blinks, and heart particles drift off every few seconds. The wearer never sees it, not even in third person, so it can't cover their camera. It goes away while they are invisible, swimming, gliding, sleeping or in spectator mode.

The server refuses plugin teleports of a player who carries passengers, so SMPCore teleports players with `CupidModel.teleport`, never `Player.teleportAsync`. Another plugin's teleports would fail for a wearer.

`e2e/cupid.js` checks it on a local server. The picture is a render of the same parts the server spawns, not a screenshot.

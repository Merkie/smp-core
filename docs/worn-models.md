# Worn models

`worn/` puts block models on players: blocks stretched and turned with display entities that ride the player. The [Cupid Set](cupid-set.md) uses it, and another plugin can:

```java
SMPCore.get().worn().register(new WornModel(Part.read(getResource("models/hat.json"))) {
    @Override
    protected boolean wornBy(Player player) {
        return isMyHat(player.getInventory().getHelmet());
    }
});
```

Others see the model while `wornBy` is true. It goes away while the player is dead, invisible, swimming, gliding, sleeping or in spectator mode. Override `animate` to move or change groups of parts.

## The model file

```json
{"parts": [
  {"block": "gold_block", "on": "head", "color": "#C79E20", "at": [0, 1.7, 0.35], "size": [0.3, 0.1, 0.08], "rotate": [0, 0, 15]}
]}
```

Lengths are blocks from the point between the feet of a standing player: x to their left, y up, z ahead. The eyes are at 1.62 and the head turns about 1.407.

- `at` is the middle of the part and `size` its full size. `rotate` is in degrees about its own middle: about x first, then y, then z.
- `block`, or `item` for an item.
- `on`: `head` follows the head. Everything else follows the body.
- `color`: what the wearer sees of the part (below). Without it they don't see it.
- `group`: a name for `animate`. `light`: 0 to 15, otherwise the light of the place.

Two faces in one plane flicker, so make overlapping parts a little thicker or thinner than each other.

## What the wearer sees

Displays that ride a player would cover that player's own camera, so the model is hidden from them. Instead they get a flat panel (the background of a text display) for the front of each part with a `color`. The game draws a panel from its front only, so it shows in third person from ahead and never in first person. The inventory shows only the armor.

## The name

The game hides the name of a player whom anything rides, so whoever wears a model would be nameless in a fight. `NameTag` gives them an empty text display that rides along with the name on it. The game draws that like a player's: through walls, and dimmed and not through walls while the wearer sneaks. The wearer doesn't get it, and it goes when the model does.

A player in a scoreboard team keeps the game's own name, with the team's prefix and color, whatever rides them. So the display is hidden from every viewer whose scoreboard has the wearer in a team. A plugin that sends teams only as packets can't be seen this way: its viewers would get both names.

The name is drawn from 2.05 to 2.33 blocks above the feet. A part that reaches higher covers it.

Differences from the game's own: while sneaking it is 0.125 higher, and hiding the interface with F1 doesn't hide it.

## Which way the body faces

The server tells nobody which way a player's body faces. Each game works it out from the steps and head turns it receives, and `Player.getBodyYaw()` is something else: off by 45° when walking after a turn, and by up to 100° when strafing. `ClientBody` repeats the game's calculation. `Worn` sends the result two ticks ahead, in the same ticks in which the server sends the player's own movement (`Tracker`), because that is when both start gliding. The head is sent as it is.

A game that starts showing a player takes the body's direction from the head's in the packet that adds them. For a wearer who stands still that can be 50° off the model. With PacketEvents installed, `FirstLook` puts the body's direction into that packet and sends the head's right after it.

Limits: at each start and end of sneaking the model follows a tick late. And without PacketEvents, or when the model is put on only after somebody came near, that newcomer sees the model turned away from the body until the wearer moves.

After changes, measure against a real client: compare the display's matrix with the body's from `LivingEntityRenderer` while a bot strafes, turns and sneaks.

## Teleporting

The server refuses plugin teleports of a player who carries passengers. Use `SMPCore.get().worn().teleport(player, to)`, never `Player.teleportAsync`. Another plugin's own teleports fail for a wearer.

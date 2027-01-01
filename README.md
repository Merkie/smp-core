# SMPCore

A Paper plugin with DonutSMP/BagelSMP's economy and social menus: `/sell`, `/sellmulti`, `/worth`, `/ah`, `/orders`, `/shop`, `/rtp`, `/tpa`, `/home`, `/settings`, `/team` and `/leaderboard`, plus the money commands they need and an in-game setup menu for your server's name and colors. Menu layouts, colors, small-caps titles, messages and the full price table were captured from BagelSMP (a DonutSMP copy) on 2026-10-12.

## Existing plugins

Nothing open source covered all of this well when this was written (October 2026):

- [UltimateDonutSMP](https://github.com/BeestoXd/UltimateDonutSMP) is the closest copy, but its license forbids redistribution, and it's a large all-in-one core (duels, crates, staff tools) that also replaces your economy.
- [SMP-Core (FolksyPizza)](https://github.com/FolksyPizza/SMP-Core) is Apache-2.0 but keeps all of its code in one 26,000-line class. Its prices and sell-multiplier thresholds don't match DonutSMP's.
- [DonutAuction](https://github.com/MeherBenSalem/DonutAuction) and [DonutOrders](https://github.com/MeherBenSalem/DonutOrders) (Apache-2.0) are clean, but cover only `/ah` and `/orders`.

## Install

Requires **Paper 1.21.11 or newer** and the Java version required by that Paper release (Java 21 for 1.21.11, Java 25 for 26.3). Version 0.7.0 is integration-tested on Paper 1.21.11 and startup-tested on 26.3 with all prices loaded. Earlier versions also passed the menu suite on 26.1.2.

1. Put `smp-core-<version>.jar` in `plugins/`.
2. Optional: install [PacketEvents](https://modrinth.com/plugin/packetevents) 2.14+ for BagelSMP's `Worth: $X` line under items when you hover over them. It also lets somebody who comes near a player in the Cupid Set see the wings and bow straight at once.
3. Optional: install [Vault](https://github.com/MilkBowl/Vault). SMPCore then provides the server's economy, so shops and other plugins use the same balances. Remove any other economy plugin, such as EssentialsX Economy.
4. Start the server. It creates `plugins/SMPCore/config.yml`, `prices.yml`, `crates.yml`, `shop.yml`, `spawners.yml` and `data.db`.
5. Join as an operator and run `/smp setup` to name the server and pick its colors.

SMPCore registers `/msg`, `/r`, `/bal` and `/pay` itself. If another plugin provides those, the one that loads first keeps the plain command name. Use the `smpcore:` prefix to reach SMPCore's version.

## Commands

Amounts and prices in commands and signs accept `1500`, `1.5k`, `10k`, `33m`, `1b` or `1t`. Money uses a 64-bit count of cents; shards use a 64-bit whole count. Order quantities and spawner stack sizes use a 32-bit whole count. Inputs and payouts reject overflow.

| Command | What it does |
| --- | --- |
| `/sell` | 36-slot chest. Put items in, close it to sell. The bottom row shows your multiplier progress per category. Unsellable items come back. A shulker box's sellable contents are sold and the rest stay inside it. |
| `/sellmulti [category]`, `/sell multi` | The nine categories. Click one for its 20-tier path: lime = done, yellow = working, white = not reached. Click its icon for the items that count. |
| `/sellhistory`, `/sell history` | Amount, money and last sale per item. Sortable and filterable. |
| `/sellall`, `/sellhand` | The same sale without the chest: everything in your inventory that can be sold, or the stack in your hand. Worn armor and the off hand stay. |
| `/worth` | Every price, 45 a page. Sort: highest, lowest or name. Filter: blocks, tools, food, combat, potions, books, ingredients, utilities. |
| `/worth <item>`, `/worth hand` | `1 Diamond is worth $120.` |
| `/ah [search]` | Auction house. Filter, sort (recently listed, oldest, most expensive, cheapest), search, and Your Items. |
| `/ah sell <price>` | List the held stack. Prices accept `1500`, `1.5k`, `2m`, `1b`. |
| `/orders [search]` | Buy orders. The search takes an item or a player's whole name, as in `/ah`. Click one to open a delivery chest. Matching items are paid for at the order's price; worn ones come back. Your Orders creates, collects and cancels orders. |
| `/settings` | Working player settings. A click flips one in place. Unavailable preferences are hidden by default. |
| `/team`, `/team manage` | Team info and management menus. Create teams and invite players using signs; manage membership, leadership and a shared home. Rosters are paginated. |
| `/team create\|info\|invite\|join\|leave\|kick\|transfer\|disband\|chat\|leaderboard` | Teams of up to 50 by default. `/team chat` with no message toggles team chat. Friendly-fire protection covers direct attacks and projectiles unless `friendly-fire` is on. |
| `/team sethome\|home\|delhome` | The leader sets or deletes the shared home. Every member can teleport there. `/homes` shows it beside the personal homes. |
| `/leaderboard [board\|teams]` (`/lb`) | Money, deaths, playtime, blocks placed or broken, mobs killed, kills, and team totals. Click a player for their stats page. |
| `/bal [player]`, `/pay <player> <amount>`, `/baltop` | Money. `/pay` refuses amounts under `pay.minimum` and players with Payments off. |
| `/msg`, `/r` | Private messages, shown as `YOU -> name: hi`. They honor the Private Messages setting. `/minecraft:msg` does the same. |
| `/ignore [player]`, `/unignore <player>` | Hides a player's chat and messages, and refuses their teleport and team requests. Without a name it lists who you ignore. |
| `/bounty`, `/bounty add <player> <amount>` | The highest bounties, and putting one on a player. |
| `/stats [player]`, `/playtime [player]`, `/ping [player]` | The stats page, the time played, and the ping, yours or a player's. |
| `/shop [category]` | BagelSMP's shop: End, Nether, Gear, Food and the Shard Shop. Pick an amount with the red and green panes, then Confirm. |
| `/rtp [overworld\|nether\|end]` (`/wild`) | Random teleport to safe ground, up to 10,000 blocks out by default. Without a dimension it opens BagelSMP's menu. |
| `/shards [player]`, `/afk` | Shards, spent in the Shard Shop. `/afk` goes to the AFK area, where players earn one shard a minute (4× with an active Amethyst Shard Booster). A server that calls them Stars has `/stars` too. |
| `/crates [menu\|crate]` | Warps to the crates area (if set) or opens the crates menu. `/crates common` opens that crate's menu: pick a reward, or in a random crate see what is inside and open it. |
| `/keys [player]` | Shows your crate key balances. |
| `/tpa <player>`, `/tpahere <player>` | Teleport requests. Confirm in BagelSMP's menu, and the other player gets a clickable request. Clicking anyone's chat message sends them a `/tpa`. |
| `/tpaccept [player]`, `/tpadeny [player]`, `/tpacancel [player]`, `/tpauto` | Answer the newest request (or that player's), cancel yours, or accept every request automatically. |
| `/sethome [number]` | Swaps what you're holding for a Home Bed; place it to set the home there. Scrolling away cancels and gives your item back. |
| `/home [number\|name]`, `/homes` | Your homes: click a bed to go there, or a dye for that home's settings. `/home 1` or `/home Base` goes straight there. |
| `/delhome <number\|name>`, `/renamehome <number\|name> <new name>` | The same as Break Home and Rename in the home's menu. |
| `/nightvision` (`/nv`) | Toggles the Night Vision setting. |
| `/eco give\|take\|set <player> <amount>` | Admin balance changes (`smpcore.admin.money`). Taking more than they have takes all of it. `/shards` and `/keys` (with the crate before the amount) have the same for admins. |
| `/eco giveall <amount>`, `/shards giveall <amount>`, `/keys giveall <crate> <amount>` | The same amount for everybody online. |
| `/smp ...` | Admin tools (`smpcore.admin`, or a part of it); see below. |

Clicking cycles a sort or filter button forward; right-click cycles it back. Search, amount and price buttons open a sign, as on BagelSMP: type on the top line, above the arrows, and press Done. A blank sign cancels.

SMPCore hides its `smpcore:` command copies from chat suggestions, so typing `/smp` lists only its real commands.

### Admin: `/smp`

| Command | What it does |
| --- | --- |
| `/smp` / `/smp panel` | Native Minecraft Dialog admin dashboard (`ui.dialogs: true`): Server Setup, grouped Configuration forms, Spawner Workbench, Player controls, Held Item Worth editor, and quick links to Market/Team menus. |
| `/smp setup` | Server Setup Dialog (or classic chest menu when `ui.dialogs: false`): server name and colors, region, sidebar, starting balance, hopper speed, `/rtp` settings, AFK area, and Dialog UI toggle. |
| `/smp setworth <item\|hand> <price> [category]` | Sets a sell price in `prices.yml` and reloads it: `/smp setworth stone 10`. `0` makes an item worth nothing. An item that wasn't sellable before goes in the blocks category unless you name one (crops, ores, mob, natural, fish, armor, enchanted, potions, blocks). |
| `/smp plus give <player> [days]`, `/smp plus remove <player>`, `/smp plus list` | Gives or takes the + rank, also of offline players. Without days it lasts until removed. With days it ends that long from now, or that much later if they still have it: 10 days and then 30 are 40. The player sees the time left in the sidebar and in `/settings`, and is told when it ends. |
| `/smp shards give\|take\|set <player> <amount>` | Changes a player's shards. |
| `/smp spawner <player> <mob or block> [amount] [rate]` | Gives shop spawners, optionally with a custom rate multiplier (e.g. `10x`, `100x`) for testing or boosted stacks. |
| `/smp config list`, `/smp config get <key>`, `/smp config set <key> <value>` | Inspect and change every supported config option, with validation. Boolean values accept on/off or true/false; `none` clears text. Changes apply immediately, including spawner cycle timing. |
| `/smp player <player>` | Player controls: money, shards, the locally granted + rank, settings, sell progress, homes and spawner grants. Works for known offline players too; receiving items requires being online. |
| `/smp settings <player> <setting> on\|off` | Change a supported preference and apply its effect to an online player. The + rank is still required for + preferences. |
| `/smp progress <player> <category> <amount>` | Set the money earned toward one category's multiplier. Refreshes worth tooltips. |
| `/smp home list\|goto\|delete <player> [slot]` | Inspect, visit (at once, without the countdown) or remove personal homes and their beds. |
| `/smp team list\|info\|kick\|transfer\|rename\|disband\|delhome [team] [player or new name]` | Team moderation, including offline members. Transfer leadership before kicking the leader. |
| `/smp auction list\|close\|remove [id]` | Inspect active listings or expire one immediately, so that the owner can reclaim its item in Your Items. `remove` deletes the listing and its item; nobody gets it. |
| `/smp order list\|close [id]` | Inspect orders or close one. Refunds the unfilled portion and preserves delivered items for collection. |
| `/smp spawners [info\|count\|rate\|reset\|bench\|setrate]` | Opens the Spawner Workbench Dialog (with no args in game), inspects/edits a placed stack's count or rate multiplier, resets its live observed items/hr timer, runs a fast-forward rate benchmark vs BagelSMP's measured baseline, or edits per-mob drop rates in `spawners.yml`. |
| `/smp amethyst [player] [item] [amount] [hours]` | Opens the Amethyst Items Dialog (no args) or gives any of the 9 Amethyst items (`tree_chopper`, `sell_wand`, `drill`, `shovel`, `elytra`, `shard_booster`, `gift_box`, `water_bucket`, `lava_bucket`) with optional custom Self Destruct hours (`0` = permanent). The Water and Lava Buckets, the Shard Booster and the Gift Box have no timer unless you give hours. A bucket places its liquid 100 times (the tooltip shows `Uses: 73/100`) and becomes a plain empty bucket after the last use. They can't be emptied into cauldrons, used to catch fish, burned as fuel or fired from dispensers. |
| `/smp cupid [player] [set\|helmet\|chestplate\|leggings\|boots]` | Gives the Cupid Set (the whole set, to yourself, by default). See [Cupid Set](docs/cupid-set.md). |
| `/smp keys give\|take\|set <player> <crate> <amount>` | Manages player crate key balances. |
| `/smp crates [set\|remove\|setwarp\|keyall]` | Opens the Crates & Keys Dialog (no args), binds/unbinds physical crate chests (with floating holograms), sets the `/crates` warp, or fires Key-All immediately. |
| `/smp crates rename <old id> <crate>` | Turns everybody's keys of one crate into keys of another, on top of those they have, and moves its placed blocks. For after you change an id in `crates.yml`. |
| `/smp reload` | Re-reads `config.yml`, `prices.yml`, `shop.yml` and `spawners.yml`. |

The setup menu also opens Configuration, Manage Player, Manage Teams, Manage Market and Spawner Controls. Text and numbers use signs; multiplier thresholds are edited individually so all 20 tiers fit. Destructive team and home actions and market closures have confirmation menus. An open admin menu or pending sign cannot bypass a permission revocation.

### Permissions

- `smpcore.admin` (ops by default) unlocks `/smp` and `/eco`, and skips the `/rtp` cooldown. Its parts can be given alone: `smpcore.admin.money` (`/eco`), `.shards`, `.keys`, `.plus`, `.items` (`/smp amethyst`, `cupid` and `spawner`), `.homes`, `.teams` and `.market` (`/smp auction` and `order`). `/smp` and its tab completion show somebody only what they may do; the menus and dialogs need the whole.
- `smpcore.unignorable` (ops by default): `/ignore` doesn't work on them. Give it to staff who may mute.
- Every change an admin makes, by command or menu, calls `tools.archers.smpcore.admin.AdminActionEvent` first, with who, what, to whom and the details in words. Other plugins can write a log with it, or refuse the change. They can also make the same changes themselves through `SMPCore.get().admin()`.
- `smpcore.plus` is BagelSMP's + rank, named after your server (Archer+). Give it with `/smp plus give` or a permissions plugin. It raises the listing and order limits from 18 to 45 and unlocks Quick Auction Buy (no purchase confirmation), Auction Quick Sell (no listing confirmation) and Display Rank (a `+` before your name in chat). Hide Name is unavailable.

## How it works

**Selling and multipliers.** Each item has a sell price and one of nine categories: crops, ores, mob drops, natural, fish, armor and tools, enchanted books, potions, blocks. Money earned in a category raises its multiplier by 0.1× at each threshold: $25K, $150K, $500K, $1M, $5M, $25M, $250M, $550M, $850M, $1B, $2B, $4B, $8B, $10B, $20B, $40B, $80B, $160B, $320B, $640B (3.0×). A sale uses the multipliers you had when it started. Enchanted books with several enchantments sell for the sum of their single-enchantment prices.

**Auction house.** A listing holds the real item until it's bought or taken back. Listings last `auction.duration-hours`; BagelSMP's last 90 days. Expired listings leave the auction and wait in the seller's Your Items. Optional `tax-percent` is taken from the seller's share.

**Orders.** Creating an order takes `amount × price` from your balance up front. Deliverers are paid from that as they deliver, and the items wait in the order until you collect them. Clicking your own order opens Edit Order, where you can cancel it or open Collect Items: click stacks to take them, or sell or drop a whole page. Closing Your Orders or Edit Order goes back a menu. Cancelling or expiring refunds the undelivered part. Any survival item can be ordered, plus each enchanted book level and potion type. Worn items can't be delivered.

**Large items.** An item with more than `max-item-kilobytes` (32) of data, such as a shulker box full of written books, can't be listed or delivered: a menu with a few of those is more than the game can send, and everybody who opens it is disconnected. A shulker box full of enchanted gear has about 5. Listings from before that are over the limit show as a plain item of their kind.

**Shop.** `shop.yml` holds BagelSMP's shop: what each category sells, the price of one item, and where the buy screen starts (End Stone starts at 16). The buy screen shows only the amount buttons that fit: none for unstackable items, and 16 instead of 64 for ender pearls. Edit the file and run `/smp reload`; its comments explain the fields. The Shard Shop sells spawners for shards (see Spawners). It also sells crate keys (`{key: common, price: 300}`). Products can run commands instead, to sell things of other plugins.

**Spawners.** Shop spawners never spawn mobs or XP; natural spawners stay vanilla. While a player is within `spawners.player-range` (16) blocks, each cycle (25 seconds) rolls `spawners.mobs-per-cycle` (2) drops per spawner in the stack. The default `bagel` loot profile makes what BagelSMP's spawners made when each of our stacks was counted for 5 minutes on 2026-10-15. Per spawner per hour: blaze 108 blaze rods, pig 108 porkchops, cow 25 leather and 83 beef, skeleton 56 bones and 52 arrows, iron golem 73 iron ingots and 35 poppies, creeper 108 gunpowder. A longer or shorter cycle, or more mobs per cycle, scales those rates. Spiders and zombified piglins weren't measured and use the `donut` drops. The `donut` profile uses classic documented drop types: pork, beef, string and spider eyes, gold nuggets, bones and arrows, blaze powder, gunpowder, and iron ingots, with vanilla-style random counts. The `vanilla` profile restores the previous unmodified loot-table behavior, which omits player-kill-only drops. Other mobs always use vanilla loot tables.

A shop spawner can also make a block, which turns inside its cage. The Shard Shop sells Oak Log (2,250 shards) and Cobblestone (750), which BagelSMP doesn't have; each makes 108 an hour in every loot profile. To sell another, add `{spawner: <block>, price: <shards>}` to `shop.yml` and, for a rate other than 108, its entry to `spawners.yml`.

Storage holds 2,304 items per spawner by default. Right-click with a matching spawner to add one; sneak to add the held stack. Otherwise right-click opens storage: take stacks, Sell All, or Drop Page from the player's perspective. Mining drops one spawner, with or without Silk Touch; the block remains until the last is mined, which also drops the loot. Anyone can access or mine a shop spawner; explosions cannot break it. Large storage menus build only the current page, Sell All uses aggregated quantities, and loot rolls are spread across ticks using `spawners.loot-rolls-per-tick`. A stack with an unfinished cycle does not queue another cycle. Configuration or count changes discard unfinished rolls; stored loot remains intact, and setting production to zero also stops pending work. Loot removal and sale payment share one transaction.

Sell All follows `prices.yml`. Unpriced drops remain stored. The captured Bagel table prices blaze rods, but not the `donut` profile's blaze powder; use `/smp setworth blaze_powder <price> mob` to set its price for your economy.

**Crates.** `crates.yml` holds the crates: their names, colors and rewards. It comes with BagelSMP's four, where the player chooses one reward. A crate with `mode: random` shows what is inside (of spawners that come together, each kind once), and gives one reward by weight. A reward is an item (with a name, an amount and enchantments), an Amethyst item (with hours, after which it is gone), money, shards, experience, several shop spawners together, or an item from another plugin. The file's comments explain every field. `/smp reload` lists what is wrong with the file and then changes nothing. When the server starts with mistakes in it, the log lists them and the rest is used. A key and its reward are saved together, so a player who leaves during the opening, or a server that stops, loses nothing: the reward comes when they are back.

**Crashes.** Money, listings and orders are kept at once, but the game writes players to disk only every few minutes. So SMPCore writes a player itself after a trade: at once for a crate's prize, `/ah`, orders and stacking spawners, and about a second later for `/sell`, `/shop` and spawner loot, four players a second at most. Writing one takes about a millisecond. The Sell Wand empties a chest, which the game saves with its chunk, also only every few minutes: each sale is written down with the money, and if the chunk comes back from before it after a crash, what was sold is taken out again. What a player takes out of an ordinary chest and then sells isn't covered. Somebody whose own game or connection ends gets what was on their cursor or in a crafting grid back into their inventory; the server would drop it, and where nobody else is near it would be gone. The item that a Home Bed replaced is kept with the player. A row in `data.db` that can't be read is skipped with a line in the log, and stays there.

**Combat.** Players who hurt each other, also with arrows, potions, crystals, anchors, TNT or pets, are in combat for `combat.tag-seconds` (15) after the last hit, with the seconds left above the hotbar. Until it ends nothing that teleports works, from a command or a menu: `/home`, `/tpa` and accepting one, `/rtp`, `/afk`, `/crates`, and whatever `combat.blocked-commands` names of other plugins. They can't fly either. Any hit by a player ends a teleport countdown. Leaving the server in combat kills: the items drop there and the other player gets the kill. A kick or ban by staff and a server that stops don't. Teammates who can't hurt each other aren't tagged.

**Bounties.** `/bounty add` takes the money at once (at least `bounty.minimum`, $1,000), tells everybody who has Bounty Alerts on, and adds to what is there. Whoever kills that player gets all of it, also when they leave in combat. There is none for yourself or your team, and killing a teammate or somebody who plays from the same connection pays nothing; the bounty stays. The amount shows on the player's card in chat.

**Names.** `names` in `config.yml` says what Amethyst items and shards are called, with their colors and the item that stands for shards. Everything players see follows: items, crates, menus, messages and the sidebar. Names of your own are written as you write them there, also inside a sentence (`Earn 1 Star per minute`, where BagelSMP has `Earn one shard per minute`). Items that players already have change when they are next seen. Ids in commands and files stay (`/smp keys give Steve amethyst 1`).

**Shards and AFK.** Set the AFK area in `/smp setup` by standing in it. `/afk` takes players there after the teleport countdown, with BagelSMP's title, and every minute each player within `afk.radius` (25 blocks) earns `afk.shards-per-minute` (1) shard.

**Random teleport.** `/rtp` picks a random spot within `rtp.radius` blocks of the center, loads that chunk without freezing the server, and checks it. It moves the player only to solid, dry ground with room to stand, and never to an ocean, lava, fire, magma, cactus or powder snow. The spot isn't at the bottom of a ravine or hole, and there is room to walk around it. Otherwise it tries another spot, up to 100 times. Nether trips land under the roof and above the lava sea, with at least 6 blocks of air overhead, and End trips land on an island. The search starts after the teleport countdown and usually takes under a second. Players wait `rtp.cooldown-seconds` between trips.

**Teleport requests.** `/tpa` and `/tpahere` open BagelSMP's Confirm Request menu (the other player's location, head, and your region and ping), then send the request with a `[CLICK]` link. Accepting opens the same menu. A request lasts 60 seconds; the sender is told when it expires. Once accepted, the player who moves gets BagelSMP's countdown above the hotbar (`Teleporting in 5s`, then 4s...), which moving cancels. `/home`, `/rtp` and `/afk` use the same countdown, `teleport-delay-seconds` long. Each player can turn off TPA Requests or TPA Here Requests, skip the menus (TPA Confirm Menus), or accept everything (TP Auto, `/tpauto`). Chat messages are clickable to `/tpa` their writer; hovering shows the writer's money, kills, playtime, deaths and shards, and the bounty on them.

**Homes.** `/sethome` gives you a Home Bed in place of the item you're holding. Place it and that bed is your home; scroll away, drop it or move it and you get your item back. A home bed can't be slept in. Right-clicking it opens its settings for the owner: Rename (on a sign), Bed Color (cycles the bed through the 16 colors) and Set Respawn Point. Anyone else sees the owner's head. Anyone can break a home bed after a confirmation: it deletes the home and drops nothing, and the owner is told who did it. Explosions and pistons can't break one. `/sethome` on a used number moves that home and removes its old bed. Players get `homes.limit` (2) homes; + players get `homes.plus-limit` (5). In the worlds listed in `homes.blocked-worlds`, such as a spawn or an arena, `/sethome` and `/team sethome` answer "You can't set a home here." Homes that are already there stay.

**Fast hoppers.** Hoppers move up to `hoppers.items-per-transfer` (12) items each cycle instead of 1, like the faster-hoppers mod: 30 items a second instead of 2.5. The cooldown stays vanilla's, and each extra item is the server's own one-item move, so furnaces, sided containers, redstone locks and protection plugins work as usual. Picking items up from the ground and hopper minecarts stay vanilla. Set it to 1 for vanilla hoppers, in `/smp setup` or the config. It relies on Paper's hopper events, so leave `hopper.disable-move-event` off in Paper's world config.

**Worth tooltips.** With PacketEvents installed, hovering over an item shows `Worth: $X` at the bottom of its tooltip: what `/sell` would pay for the whole stack at your current multiplier. For a shulker box, that's its sellable contents. The line exists only in what each player's game shows. Real items never change, and players in creative mode see plain items. SMPCore's own menu buttons don't get it. Turn it off per player with the Worth Display setting.

**Settings.** These change something in SMPCore:

| Setting | Effect |
| --- | --- |
| Public Chat | Off hides other players' chat. |
| Chat Server Messages | Off hides SMPCore's chat notices that also appear above the hotbar, such as teleport notices. Direct command responses and individually controlled alerts remain available. |
| Private Messages | Off blocks `/msg` to and from you. |
| Hotbar Server Messages | Sale and delivery summaries, and BagelSMP's home and teleport messages, above the hotbar too. |
| Pay Alerts | Messages when someone pays you. |
| Bounty Alerts | Messages when a bounty is set or paid. |
| Payments | Off refuses `/pay` to you. |
| Auction Alerts | Messages when your listing sells. |
| Order Alerts | Messages when someone delivers to your order. |
| Order Notifications | Messages when your order completes or expires. |
| Sound Notifications | Sound with alerts and messages. |
| Quick Auction Buy, Auction Quick Sell (+) | Skip the confirmation menus. |
| Chainmail on Respawn | Equips chainmail armor in empty armor slots after you respawn. These pieces can't be sold. |
| Mob Spawning | Off stops hostile mobs spawning on their own (in the dark, and patrols) wherever every player within 128 blocks has it off. Animals, spawners, spawn eggs and raids are unaffected; phantoms have their own setting. |
| Phantom Spawning | Off (the default) stops phantoms spawning for you. |
| Night Vision | Permanent night vision. |
| Player Visibility | Off hides other players. |
| Scoreboard | BagelSMP's sidebar: the server name fading from the theme color to the second color, then money, shards, kills, deaths and playtime, each with its own icon and color. Your server address and ping are at the bottom. |
| Team Invites, Team Chat | Off refuses team invites. Team Chat on sends your chat to your team only. |
| Worth Display | The `Worth: $X` tooltip line (needs PacketEvents). |
| Display Rank (+) | A `+` before your name in chat. It keeps any chat format another plugin sets. |
| TPA Requests, TPA Here Requests | Off refuses `/tpa` or `/tpahere` requests to you. |
| TPA Confirm Menus | Off sends and accepts requests without the confirmation menu. |
| TP Auto | Accepts teleport requests as they arrive (`/tpauto` toggles it). |

Duel Alerts, Fast Crystals, Totem Particles, Explosion Particles, Voice Chat, Hide Name, Random Coords, After Duel Songs and Quiet Spawn are unavailable. They are hidden by default. `settings.show-preference-only: true` displays them as “Unavailable”, without an ON/OFF control. Stored preferences remain readable by other plugins, but SMPCore does not claim to implement those features. Worth Display is also hidden or unavailable without PacketEvents.

**Leaderboards.** Kills, deaths, mobs killed, blocks placed and broken, and playtime come from vanilla statistics, so play from before SMPCore was installed counts. They're copied to the database every 5 minutes, when players join, leave or die, when they kill a player, and before a leaderboard opens, but not while they are vanished. Team totals are the sums of their members' totals.

## Prices

`prices.yml` holds BagelSMP's 1,348 sell prices: every `/worth` entry, including 128 enchanted-book levels and 136 potion variants. Each entry has its sell-multiplier category and filter group:

```yaml
"diamond": { price: 120, category: ores, group: ingredients }
"enchanted_book[sharpness=5]": { price: 1500, category: enchanted_books, group: books }
"splash_potion[strong_healing]": { price: 10, category: potions, group: potions }
```

Edit it and run `/smp reload`, or change one price in game with `/smp setworth`. Items without an entry can't be sold. BagelSMP lists 17 enchanted books at $0: both curses, and every level of Breach, Density, Wind Burst and Lunge. They show in `/worth` but sell for nothing.

The prices are BagelSMP's as of 2026-10-15. Between 10-12 and 10-15 it cut 62 stone-family prices, such as cobblestone from $3 to $1.

[docs/bagelsmp-prices.csv](docs/bagelsmp-prices.csv) has the same table as a spreadsheet, plus 289 rows with `in_worth_menu` false. Those are items that BagelSMP's `/worth <item>` prices but its `/worth` menu and `/sellmulti` leave out, such as Apple ($3), Bread ($58) and every boat, wall and pottery sherd. They have no category and aren't in `prices.yml`, so SMPCore doesn't sell them. Spawn eggs, command blocks, Mace, Nether Star, Enchanted Golden Apple, Spawner, Player Head and most music discs have no price at all on BagelSMP.

BagelSMP rounds prices on screen ($1.1K, $0.3), so the 169 entries marked `possibly_rounded` (any shown in K/M/B or with one decimal) may be slightly off. Neither its menu nor `/worth` shows more precision.

[docs/bagelsmp-guis.json](docs/bagelsmp-guis.json) has every BagelSMP screen captured: slots, items, names, lore and item components, with player and team names replaced. [docs/bagelsmp-reference.md](docs/bagelsmp-reference.md) summarizes the layouts and messages.

## Configuration

`/smp setup` changes most of these in game.

```yaml
server: { name: "", theme: yellow, second: white, region: "" }   # region: shown with ping, like BagelSMP's "NA East (41ms)"
starting-balance: 0
sell-multiplier: { step: 0.1, thresholds: [25000, 150000, ...] }   # dollars, at most 20 tiers
auction: { duration-hours: 2160, tax-percent: 0, min-price: 1, listing-limit: 18, plus-listing-limit: 45 }
orders: { duration-hours: 168, order-limit: 18, plus-order-limit: 45 }
teams: { max-members: 50, friendly-fire: false }
pay: { minimum: 1 }
combat: { tag-seconds: 15, kill-on-quit: true, blocked-commands: [spawn, warp, back, fly, ...] }   # 0 seconds turns it off; commands of other plugins
bounty: { minimum: 1000 }
max-item-kilobytes: 32   # the largest item for /ah and orders
settings: { show-preference-only: false }
sidebar: { enabled: true, title: "", footer: play.example.net }   # title: MiniMessage text, blank for the server's name; footer: any text (& color codes work), shown with the player's ping
rtp: { world: "", radius: 10000, center-x: 0, center-z: 0, cooldown-seconds: 10, nether: true, end: true }
afk: { world: "", x: 0, y: 0, z: 0, radius: 25, shards-per-minute: 1 }   # set by /smp setup
spawners: { seconds-per-cycle: 25, mobs-per-cycle: 2, capacity-per-spawner: 2304, player-range: 16, loot-rolls-per-tick: 1024, loot-profile: bagel }
hoppers: { items-per-transfer: 12 }   # 1 is vanilla
teleport-delay-seconds: 5   # the countdown before /tpa, /home, /rtp and /afk teleports (0 skips it)
homes: { limit: 2, plus-limit: 5, blocked-worlds: [] }   # at most 8; homes above a player's limit stay, but need the + rank again; worlds where no home can be set
names: { amethyst: Amethyst, amethyst-color: "#6E3AAD", shard: Shard, shards: Shards, shard-color: "#A303F9", shard-icon: amethyst_shard }
amethyst: { self-destruct-hours: 72, shard-booster-hours: 24, shard-booster-multiplier: 4, gift-box-item: amethyst_cluster }
crates: { keyall-interval-minutes: 60, keyall-crate: common, keyall-amount: 1 }   # 0 minutes turns Key-All off
```

## Data

Everything is stored in `plugins/SMPCore/data.db` (SQLite): balances, shards, personal and shared team homes, the + ranks given with `/smp plus`, stats, settings, sell progress and history, listings with their items, orders with delivered items, teams, crate keys, bounties, ignore lists, and rewards that wait for their player. Money is stored in cents. Back up this file with the world. Balances reject overflow instead of becoming floating-point values; cumulative stats saturate at the integer limit.

When the server stops, open `/sell` and delivery chests are processed, and items waiting in a menu or a price prompt go back to their owner.

## Not copied from BagelSMP

- **Order matching from `/sell`.** DonutSMP sends `/sell` items to higher-paying orders first. SMPCore doesn't.
- **AFK zones.** BagelSMP has several numbered AFK zones with a 200-player cap each. SMPCore has one AFK area.
- **Treats.** BagelSMP's Halloween currency (and its sidebar line) isn't included.
- **Staff `/tphere`.** Use Paper's `/tp <player> <admin>`; SMPCore does not add a separate alias.
- **Respawning.** BagelSMP sends players to a random spot when they die without a respawn bed. SMPCore leaves respawning to the server unless a home is set as the respawn point.
- **Duels.** They aren't included, along with their leaderboards and stats.

[The dated feature audit](docs/audit-2026-10-12.md) separates classic features, current DonutSMP changes, known omissions and research uncertainty.

## For other plugins

Add SMPCore to `depend` in your `plugin.yml` and compile against its jar.

```java
// An item for crates.yml: {custom: "myplugin:crown", weight: 5}
CrateType.custom("myplugin:crown", () -> crown());

// Your own animation for every crate opening. SMPCore has taken the key, chosen the reward and saved it.
SMPCore.get().crates().opener(new Opener() {
    public boolean open(Opening opening) {
        if (opening.at() == null) return false;      // SMPCore plays its own
        play(opening.player(), opening.crate(), opening.items(), opening::finish);
        return true;
    }
    public boolean ready(Player player, CrateType crate, Location at) { return true; } // false: no key is taken
});

SMPCore.get().crates().menu(player, CrateType.named("common"), block.getLocation());
SMPCore.get().plus().grantUntil(player.getUniqueId(), System.currentTimeMillis() + 86_400_000); // doesn't add up, never shortens
SMPCore.get().plus().extend(player.getUniqueId(), Duration.ofDays(30));                        // adds up, for bought days
```

```java
// Players who don't exist, to fill the market of a new server. They are in leaderboards, /bal and stats like anybody else.
SMPCore.get().npcs().save(List.of(new Npcs.Row(uuid, "SneakyFox", balance, firstJoin, lastSeen, playtime, kills, deaths, mobs, placed, broken, sold, spent)));
Listing listing = SMPCore.get().auctions().show(uuid, "SneakyFox", item, price, created, expires);   // hide(listing.id()) takes it away
Order order = SMPCore.get().orders().show(uuid, "SneakyFox", "oak_log", 800, 0, price, created, expires);
SMPCore.get().auctions().buyAs(uuid, "SneakyFox", playersListing.id());      // pays the player and tells them
SMPCore.get().orders().deliverAs("SneakyFox", playersOrder, 64);             // the items are there to collect
```

NPCs' rows in `players` have `npc = 1`, and their listings and orders have ids below 0 and are only in memory: show them again after a restart. Their money is yours to keep: when a player buys from an NPC or delivers to one, `ListingSoldEvent` and `OrderDeliveredEvent` say so. `npcs().clear()` removes them all. Anything that is for real people, such as a prize, has to ask for `npc = 0`.

`opening.finish()` hands over the reward. SMPCore calls it after 30 seconds if you don't. If the player leaves first, `opening.over()` is true and they get the reward when they are back. Register items and the opener in `onEnable`. A custom item that no plugin provides is left out of the crate, with a line in the log.

```java
// Who is hidden from ordinary players. /msg, /tpa, /team invite and the rest then answer as if they were offline.
Online.vanished(player -> myVanish.has(player));
Online.find(viewer, "Steve");                                   // null if they are offline or hidden from viewer

// Fights that are yours, such as duels: nobody is tagged and no bounty is paid.
SMPCore.get().combat().except((a, b) -> duels.isIn(a) || duels.isIn(b));
if (SMPCore.get().combat().stops(player)) return;                // in combat; it has told them to wait
if (SMPCore.get().ignores().refuses(target, player)) return;     // target ignores player; it has told them
```

## Development

```sh
JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew build   # unit tests + build/libs/smp-core-<version>.jar
```

`e2e/` drives a real server with two [mineflayer](https://github.com/PrismarineJS/mineflayer) bots. It checks:

- /worth, and the worth tooltip
- /sell, including multipliers, shulker boxes and unsellable items
- /ah: both listing routes, buying, taking back
- /orders: create, deliver, collect, cancel
- sign input
- /settings, /pay, /team, /msg, /leaderboard and /sellhistory
- that leaving mid-menu loses nothing
- /shop with money and shards; shop spawners placing, stacking, mining one at a time, storing drops instead of spawning, taking and Sell All
- /smp setup, setworth and plus, and that `smpcore:` commands are hidden
- the /afk countdown and earning, and /rtp in all three dimensions
- a death: both sidebars, and the chainmail afterwards
- /tpa, /tpahere, deny, cancel, TP Auto and click-to-/tpa in chat
- the teleport countdown, and moving to cancel it
- hoppers moving 12 items a cycle, without losing or copying any
- /sethome with cancelling by scrolling, the home bed's menus, /homes, going home, and another player breaking a home

1. Start a disposable Paper server with `online-mode=false`, `white-list=false`, `allow-flight=true`, `Tester` in `ops.json`, and PacketEvents installed. The plugin needs a fresh `plugins/SMPCore` folder with `ui: {dialogs: false}` in its `config.yml`, since the bots use the signs and menus. The bots have physics disabled; allow-flight prevents false flight kicks.
2. Run:

```sh
cd e2e && npm install
MC_PORT=25565 MC_VERSION=1.21.11 npm test   # mineflayer speaks up to 1.21.11 and 26.1
MC_PORT=25565 MC_VERSION=1.21.11 node audit.js   # then run the admin, team-home and navigation checks
MC_PORT=25565 SMPCORE_FOLDER=/path/to/plugins/SMPCore node crates.js   # crates.yml, names, timed + and homes
MC_PORT=25565 node trades.js   # items lost, copied or made permanent; its first lines say how to check a crash
```

`MC_PORT=25565 AUDIT_STAGE=restart node audit.js` checks team membership, its shared home and configuration after restarting that same disposable server. The audit also checks 45 auction listings, permission revocation during a sign prompt, offline player controls, unavailable preferences, individual threshold signs, partial order refunds, and blaze-spawner pagination and sales. `AUDIT_ROSTER=true` additionally checks a roster seeded with more than 27 members while the test server was stopped.

`e2e/world.js` needs real terrain: a server with a normal world and `difficulty=normal`. It runs 20 random teleports across the three dimensions and checks each lands on safe ground outside oceans. It also checks that hostile mobs spawn at night with Mob Spawning on and none spawn with it off. It takes about two minutes:

```sh
MC_PORT=25565 MC_VERSION=1.21.11 node world.js
```

# SMPCore

A Paper plugin with DonutSMP/BagelSMP's economy and social menus: `/sell`, `/sellmulti`, `/worth`, `/ah`, `/orders`, `/shop`, `/rtp`, `/tpa`, `/home`, `/settings`, `/team` and `/leaderboard`, plus the money commands they need and an in-game setup menu for your server's name and colors. Menu layouts, colors, small-caps titles, messages and the full price table were captured from BagelSMP (a DonutSMP copy) on 2026-10-12.

## Existing plugins

Nothing open source covered all of this well when this was written (October 2026):

- [UltimateDonutSMP](https://github.com/BeestoXd/UltimateDonutSMP) is the closest copy, but its license forbids redistribution, and it's a large all-in-one core (duels, crates, staff tools) that also replaces your economy.
- [SMP-Core (FolksyPizza)](https://github.com/FolksyPizza/SMP-Core) is Apache-2.0 but keeps all of its code in one 26,000-line class. Its prices and sell-multiplier thresholds don't match DonutSMP's.
- [DonutAuction](https://github.com/MeherBenSalem/DonutAuction) and [DonutOrders](https://github.com/MeherBenSalem/DonutOrders) (Apache-2.0) are clean, but cover only `/ah` and `/orders`.

## Install

Requires **Paper 1.21.11 or newer** and Java 21+. The full menu test suite passes on Paper 1.21.11 and 26.1.2, and the plugin starts cleanly on 26.3 with all prices loaded.

1. Put `smp-core-<version>.jar` in `plugins/`.
2. Optional: install [PacketEvents](https://modrinth.com/plugin/packetevents) 2.14+ for BagelSMP's `Worth: $X` line under items when you hover over them.
3. Optional: install [Vault](https://github.com/MilkBowl/Vault). SMPCore then provides the server's economy, so shops and other plugins use the same balances. Remove any other economy plugin, such as EssentialsX Economy.
4. Start the server. It creates `plugins/SMPCore/config.yml`, `prices.yml`, `shop.yml` and `data.db`.
5. Join as an operator and run `/smp setup` to name the server and pick its colors.

SMPCore registers `/msg`, `/r`, `/bal` and `/pay` itself. If another plugin provides those, the one that loads first keeps the plain command name. Use the `smpcore:` prefix to reach SMPCore's version.

## Commands

Every amount or price you type, in a command or on a sign, accepts `1500`, `1.5k`, `10k`, `33m`, `1b` or `1t`. Order amounts and prices have no cap beyond what you can pay for.

| Command | What it does |
| --- | --- |
| `/sell` | 36-slot chest. Put items in, close it to sell. The bottom row shows your multiplier progress per category. Unsellable items come back. A shulker box's sellable contents are sold and the rest stay inside it. |
| `/sellmulti [category]`, `/sell multi` | The nine categories. Click one for its 20-tier path: lime = done, yellow = working, white = not reached. Click its icon for the items that count. |
| `/sellhistory`, `/sell history` | Amount, money and last sale per item. Sortable and filterable. |
| `/worth` | Every price, 45 a page. Sort: highest, lowest or name. Filter: blocks, tools, food, combat, potions, books, ingredients, utilities. |
| `/worth <item>`, `/worth hand` | `1 Diamond is worth $120.` |
| `/ah [search]` | Auction house. Filter, sort (recently listed, oldest, most expensive, cheapest), search, and Your Items. |
| `/ah sell <price>` | List the held stack. Prices accept `1500`, `1.5k`, `2m`, `1b`. |
| `/orders [search]` | Buy orders. Click one to open a delivery chest. Matching items are paid for at the order's price. Your Orders creates, collects and cancels orders. |
| `/settings` | BagelSMP's 36 toggles. A click flips one in place. |
| `/team create\|info\|invite\|join\|leave\|kick\|transfer\|disband\|chat\|leaderboard` | Teams of up to 50. `/team chat` with no message toggles team chat. Teammates can't hurt each other unless `friendly-fire` is on. |
| `/leaderboard [board\|teams]` (`/lb`) | Money, deaths, playtime, blocks placed or broken, mobs killed, kills, and team totals. Click a player for their stats page. |
| `/bal [player]`, `/pay <player> <amount>`, `/baltop` | Money. `/pay` refuses amounts under `pay.minimum` and players with Payments off. |
| `/msg`, `/r` | Private messages, shown as `YOU -> name: hi`. They honor the Private Messages setting. |
| `/shop [category]` | BagelSMP's shop: End, Nether, Gear, Food and the Shard Shop. Pick an amount with the red and green panes, then Confirm. |
| `/rtp [overworld\|nether\|end]` (`/wild`) | Random teleport to safe ground, up to 10,000 blocks out by default. Without a dimension it opens BagelSMP's menu. |
| `/shards [player]`, `/afk` | Shards, spent in the Shard Shop. `/afk` goes to the AFK area, where players earn one shard a minute. |
| `/tpa <player>`, `/tpahere <player>` | Teleport requests. Confirm in BagelSMP's menu, and the other player gets a clickable request. Clicking anyone's chat message sends them a `/tpa`. |
| `/tpaccept [player]`, `/tpadeny [player]`, `/tpacancel [player]`, `/tpauto` | Answer the newest request (or that player's), cancel yours, or accept every request automatically. |
| `/sethome [number]` | Swaps what you're holding for a Home Bed; place it to set the home there. Scrolling away cancels and gives your item back. |
| `/home [number\|name]`, `/homes` | Your homes: click a bed to go there, or a dye for that home's settings. `/home 1` or `/home Base` goes straight there. |
| `/nightvision` (`/nv`) | Toggles the Night Vision setting. |
| `/eco give\|take\|set <player> <amount>` | Admin balance changes (`smpcore.admin`). |
| `/smp ...` | Admin tools (`smpcore.admin`); see below. |

Clicking cycles a sort or filter button forward; right-click cycles it back. Search, amount and price buttons open a sign, as on BagelSMP: type on the top line, above the arrows, and press Done. A blank sign cancels.

SMPCore hides its `smpcore:` command copies from chat suggestions, so typing `/smp` lists only its real commands.

### Admin: `/smp`

| Command | What it does |
| --- | --- |
| `/smp setup` | The setup menu. The first time, it asks for the server's name on a sign, then the theme color, then the second color. Type `Archer` (or `ArcherSMP`) and the server is ArcherSMP: Archer in the theme color, SMP in the second. The + rank becomes Archer+. The theme color also colors menu buttons. The menu also turns the sidebar on or off and sets its bottom line, the starting balance, the `/rtp` radius, center and cooldown, Nether and End RTP and the AFK area. It also sets the hopper speed and can reload the files. The sidebar's bottom line is typed on a sign whose first two lines join (about 30 characters), with `&` color codes (`&b`, `&l`, `&#FF8800`). |
| `/smp setworth <item\|hand> <price> [category]` | Sets a sell price in `prices.yml` and reloads it: `/smp setworth stone 10`. `0` makes an item worth nothing. An item that wasn't sellable before goes in the blocks category unless you name one (crops, ores, mob, natural, fish, armor, enchanted, potions, blocks). |
| `/smp plus give\|remove <player>`, `/smp plus list` | Gives or takes the + rank. It works offline and lasts until removed. |
| `/smp shards give\|take\|set <player> <amount>` | Changes a player's shards. |
| `/smp spawner <player> <mob> [amount]` | Gives shop spawners, which make loot instead of mobs. |
| `/smp reload` | Re-reads `config.yml`, `prices.yml` and `shop.yml`. |

### Permissions

- `smpcore.admin` (ops by default) unlocks `/smp` and `/eco`, and skips the `/rtp` cooldown.
- `smpcore.plus` is BagelSMP's + rank, named after your server (Archer+). Give it with `/smp plus give` or a permissions plugin. It raises the listing and order limits from 18 to 45 and unlocks the + settings: Quick Auction Buy (no purchase confirmation), Auction Quick Sell (no listing confirmation), Hide Name and Display Rank (a `+` before your name in chat).

## How it works

**Selling and multipliers.** Each item has a sell price and one of nine categories: crops, ores, mob drops, natural, fish, armor and tools, enchanted books, potions, blocks. Money earned in a category raises its multiplier by 0.1× at each threshold: $25K, $150K, $500K, $1M, $5M, $25M, $250M, $550M, $850M, $1B, $2B, $4B, $8B, $10B, $20B, $40B, $80B, $160B, $320B, $640B (3.0×). A sale uses the multipliers you had when it started. Enchanted books with several enchantments sell for the sum of their single-enchantment prices.

**Auction house.** A listing holds the real item until it's bought or taken back. Listings last `auction.duration-hours`; BagelSMP's last 90 days. Expired listings leave the auction and wait in the seller's Your Items. Optional `tax-percent` is taken from the seller's share.

**Orders.** Creating an order takes `amount × price` from your balance up front. Deliverers are paid from that as they deliver, and the items wait in the order until you collect them. Clicking your own order opens Edit Order, where you can collect items or cancel. Cancelling or expiring refunds the undelivered part. Any survival item can be ordered, plus each enchanted book level and potion type.

**Shop.** `shop.yml` holds BagelSMP's shop: what each category sells, the price of one item, and where the buy screen starts (End Stone starts at 16). The buy screen shows only the amount buttons that fit: none for unstackable items, and 16 instead of 64 for ender pearls. Edit the file and run `/smp reload`; its comments explain the fields. The Shard Shop sells spawners for shards (see Spawners). BagelSMP also sells crate keys there. SMPCore has no crates, but `shop.yml` shows how to sell another plugin's keys by running its command.

**Spawners.** Spawners from the shop (or `/smp spawner`) work like BagelSMP's; natural spawners stay vanilla. A shop spawner never spawns mobs. While a player is within `spawners.player-range` (16) blocks, every `spawners.seconds-per-cycle` (25) each spawner in the block adds the drops of `spawners.mobs-per-cycle` (2) mobs to its storage, rolled from the mob's own loot table. Drops that need a player kill, such as spider eyes, don't come, and there's no XP. Each spawner holds `spawners.capacity-per-spawner` (2,304) items. Right-clicking one with the same kind of spawner stacks it into the block (`This spawner now holds 39 Skeleton spawners.`; sneak to add your whole hand). Right-clicking it otherwise opens its storage, titled `39 ꜱᴋᴇʟᴇᴛᴏɴ ꜱᴘᴀᴡɴᴇʀꜱ`: click a stack to take it, Sell All (gold ingot) sells everything sellable at your `/sell` prices, the mob's head shows what's stored and how full it is, and Drop Page (dropper) throws the page's items where you're looking, like pressing Q. Mining one, with or without Silk Touch, drops one spawner; the block stays until the last one is mined, which drops what's stored like a chest. Explosions can't break them. Anyone can open or mine any spawner.

**Shards and AFK.** Set the AFK area in `/smp setup` by standing in it. `/afk` takes players there with BagelSMP's title, and every minute each player within `afk.radius` (25 blocks) earns `afk.shards-per-minute` (1) shard.

**Random teleport.** `/rtp` picks a random spot within `rtp.radius` blocks of the center, loads that chunk without freezing the server, and checks it. It moves the player only to solid, dry ground with room to stand, and never to an ocean, lava, fire, magma, cactus or powder snow. Otherwise it tries another spot, up to 100 times. Nether trips land under the roof and above the lava sea, and End trips land on an island. The search starts after the teleport countdown and usually takes under a second. Players wait `rtp.cooldown-seconds` between trips.

**Teleport requests.** `/tpa` and `/tpahere` open BagelSMP's Confirm Request menu (the other player's location, head, and your region and ping), then send the request with a `[CLICK]` link. Accepting opens the same menu. A request lasts 60 seconds; the sender is told when it expires. Once accepted, the player who moves gets BagelSMP's countdown above the hotbar (`Teleporting in 5s`, then 4s...), which moving cancels. `/home` and `/rtp` use the same countdown, `teleport-delay-seconds` long. Each player can turn off TPA Requests or TPA Here Requests, skip the menus (TPA Confirm Menus), or accept everything (TP Auto, `/tpauto`). Chat messages are clickable to `/tpa` their writer; hovering shows the writer's money, kills, playtime, deaths and shards.

**Homes.** `/sethome` gives you a Home Bed in place of the item you're holding. Place it and that bed is your home; scroll away, drop it or move it and you get your item back. A home bed can't be slept in. Right-clicking it opens its settings for the owner: Rename (on a sign), Bed Color (cycles the bed through the 16 colors) and Set Respawn Point. Anyone else sees the owner's head. Anyone can break a home bed after a confirmation: it deletes the home and drops nothing, and the owner is told who did it. Explosions and pistons can't break one. `/sethome` on a used number moves that home and removes its old bed. Players get `homes.limit` (2) homes; + players get `homes.plus-limit` (5).

**Fast hoppers.** Hoppers move up to `hoppers.items-per-transfer` (12) items each cycle instead of 1, like the faster-hoppers mod: 30 items a second instead of 2.5. The cooldown stays vanilla's, and each extra item is the server's own one-item move, so furnaces, sided containers, redstone locks and protection plugins work as usual. Picking items up from the ground and hopper minecarts stay vanilla. Set it to 1 for vanilla hoppers, in `/smp setup` or the config. It relies on Paper's hopper events, so leave `hopper.disable-move-event` off in Paper's world config.

**Worth tooltips.** With PacketEvents installed, hovering over an item shows `Worth: $X` at the bottom of its tooltip: what `/sell` would pay for the whole stack at your current multiplier. For a shulker box, that's its sellable contents. The line exists only in what each player's game shows. Real items never change, and players in creative mode see plain items. SMPCore's own menu buttons don't get it. Turn it off per player with the Worth Display setting.

**Settings.** These change something in SMPCore:

| Setting | Effect |
| --- | --- |
| Public Chat | Off hides other players' chat. |
| Private Messages | Off blocks `/msg` to and from you. |
| Hotbar Server Messages | Sale and delivery summaries, and BagelSMP's home and teleport messages, above the hotbar too. |
| Pay Alerts | Messages when someone pays you. |
| Payments | Off refuses `/pay` to you. |
| Auction Alerts | Messages when your listing sells. |
| Order Alerts | Messages when someone delivers to your order. |
| Order Notifications | Messages when your order completes or expires. |
| Sound Notifications | Sound with alerts and messages. |
| Quick Auction Buy, Auction Quick Sell (+) | Skip the confirmation menus. |
| Chainmail on Respawn | Equips chainmail armor in empty armor slots after you respawn. |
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

The rest are stored so players see BagelSMP's full menu: Chat Server Messages, Bounty Alerts, Duel Alerts, Fast Crystals, Totem Particles, Explosion Particles, Voice Chat, Hide Name, Random Coords, After Duel Songs and Quiet Spawn. Other plugins can read them with `SMPCore.get().settings().on(player, Setting.X)`. To hide them from the menu, set `settings.show-preference-only: false`.

**Leaderboards.** Kills, deaths, mobs killed, blocks placed and broken, and playtime come from vanilla statistics, so play from before SMPCore was installed counts. They're copied to the database every 5 minutes, when players join or leave, and before a leaderboard opens. Team totals are the sums of their members' totals.

## Prices

`prices.yml` holds BagelSMP's 1,348 sell prices: every `/worth` entry, including 128 enchanted-book levels and 136 potion variants. Each entry has its sell-multiplier category and filter group:

```yaml
"diamond": { price: 120, category: ores, group: ingredients }
"enchanted_book[sharpness=5]": { price: 1500, category: enchanted_books, group: books }
"splash_potion[strong_healing]": { price: 10, category: potions, group: potions }
```

Edit it and run `/smp reload`, or change one price in game with `/smp setworth`. Items without an entry can't be sold. BagelSMP lists 17 enchanted books at $0: both curses, and every level of Breach, Density, Wind Burst and Lunge. They show in `/worth` but sell for nothing.

[docs/bagelsmp-prices.csv](docs/bagelsmp-prices.csv) has the same table as a spreadsheet. BagelSMP rounds prices on screen ($1.1K, $0.3), so 34 entries marked `possibly_rounded` may be slightly off. Neither its menu nor `/worth` shows more precision.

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
settings: { show-preference-only: true }
sidebar: { enabled: true, footer: play.example.net }   # footer: any text (& color codes work), shown with the player's ping
rtp: { radius: 10000, center-x: 0, center-z: 0, cooldown-seconds: 10, nether: true, end: true }
afk: { world: "", x: 0, y: 0, z: 0, radius: 25, shards-per-minute: 1 }   # set by /smp setup
spawners: { seconds-per-cycle: 25, mobs-per-cycle: 2, capacity-per-spawner: 2304, player-range: 16 }   # shop spawners only
hoppers: { items-per-transfer: 12 }   # 1 is vanilla
teleport-delay-seconds: 5   # the countdown before /tpa, /home and /rtp teleports (0 skips it)
homes: { limit: 2, plus-limit: 5 }
```

## Data

Everything is stored in `plugins/SMPCore/data.db` (SQLite): balances, shards, homes, the + ranks given with `/smp plus`, stats, settings, sell progress and history, listings with their items, orders with delivered items, and teams. Money is stored in cents. Back up this file with the world.

When the server stops, open `/sell` and delivery chests are processed, and items waiting in a menu or a price prompt go back to their owner.

## Not copied from BagelSMP

- **Order matching from `/sell`.** DonutSMP sends `/sell` items to higher-paying orders first. SMPCore doesn't.
- **AFK zones.** BagelSMP has several numbered AFK zones with a 200-player cap each. SMPCore has one AFK area.
- **Crates.** The Shard Shop's keys need a crate plugin, and the sidebar has no Keyall countdown.
- **Treats.** BagelSMP's Halloween currency (and its sidebar line) isn't included.
- **Team homes and `/tphere`.** BagelSMP's homes menu has a team home, and staff have `/tphere`. SMPCore has neither.
- **Respawning.** BagelSMP sends players to a random spot when they die without a respawn bed. SMPCore leaves respawning to the server unless a home is set as the respawn point.
- **Other systems.** Duels and bounties aren't included, along with their leaderboards and stats.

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
- /afk earning, and /rtp in all three dimensions
- /tpa, /tpahere, deny, cancel, TP Auto and click-to-/tpa in chat
- the teleport countdown, and moving to cancel it
- hoppers moving 12 items a cycle, without losing or copying any
- /sethome with cancelling by scrolling, the home bed's menus, /homes, going home, and another player breaking a home

1. Start a Paper server with `online-mode=false`, `white-list=false`, `Tester` in `ops.json`, and PacketEvents installed. The plugin needs a fresh `plugins/SMPCore` folder.
2. Run:

```sh
cd e2e && npm install
MC_PORT=25565 MC_VERSION=1.21.11 npm test   # mineflayer speaks up to 1.21.11 and 26.1
```

`e2e/world.js` needs real terrain: a server with a normal world and `difficulty=normal`. It runs 20 random teleports across the three dimensions and checks each lands on safe ground outside oceans. It also checks that hostile mobs spawn at night with Mob Spawning on and none spawn with it off. It takes about two minutes:

```sh
MC_PORT=25565 MC_VERSION=1.21.11 node world.js
```

# SMPCore

A Paper plugin with DonutSMP/BagelSMP's economy and social menus: `/sell`, `/sellmulti`, `/worth`, `/ah`, `/orders`, `/settings`, `/team` and `/leaderboard`, plus the money commands they need. Menu layouts, colors, small-caps titles, messages and the full price table were captured from BagelSMP (a DonutSMP copy) on 2026-10-12.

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
4. Start the server. It creates `plugins/SMPCore/config.yml`, `prices.yml` and `data.db`.

SMPCore registers `/msg`, `/r`, `/bal` and `/pay` itself. If another plugin provides those, the one that loads first keeps the plain command name. Use the `smpcore:` prefix to reach SMPCore's version.

## Commands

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
| `/nightvision` (`/nv`) | Toggles the Night Vision setting. |
| `/eco give\|take\|set <player> <amount>` | Admin balance changes (`smpcore.admin`). |
| `/smpcore reload` | Re-reads `config.yml` and `prices.yml` (`smpcore.admin`). |

Clicking cycles a sort or filter button forward; right-click cycles it back. Search, amount and price buttons open a sign, as on BagelSMP: type on the top line, above the arrows, and press Done. A blank sign cancels.

### Permissions

- `smpcore.admin` (ops by default) unlocks `/eco` and `/smpcore reload`.
- `smpcore.plus` stands for BagelSMP's "+" rank. It raises the listing and order limits from 18 to 45 and unlocks the + settings: Quick Auction Buy (no purchase confirmation), Auction Quick Sell (no listing confirmation), Hide Name and Display Rank.

## How it works

**Selling and multipliers.** Each item has a sell price and one of nine categories: crops, ores, mob drops, natural, fish, armor and tools, enchanted books, potions, blocks. Money earned in a category raises its multiplier by 0.1× at each threshold: $25K, $150K, $500K, $1M, $5M, $25M, $250M, $550M, $850M, $1B, $2B, $4B, $8B, $10B, $20B, $40B, $80B, $160B, $320B, $640B (3.0×). A sale uses the multipliers you had when it started. Enchanted books with several enchantments sell for the sum of their single-enchantment prices.

**Auction house.** A listing holds the real item until it's bought or taken back. Listings last `auction.duration-hours`; BagelSMP's last 90 days. Expired listings leave the auction and wait in the seller's Your Items. Optional `tax-percent` is taken from the seller's share.

**Orders.** Creating an order takes `amount × price` from your balance up front. Deliverers are paid from that as they deliver, and the items wait in the order until you collect them. Clicking your own order opens Edit Order, where you can collect items or cancel. Cancelling or expiring refunds the undelivered part. Any survival item can be ordered, plus each enchanted book level and potion type.

**Worth tooltips.** With PacketEvents installed, hovering over an item shows `Worth: $X` at the bottom of its tooltip: what `/sell` would pay for the whole stack at your current multiplier. For a shulker box, that's its sellable contents. The line exists only in what each player's game shows. Real items never change, and players in creative mode see plain items. SMPCore's own menu buttons don't get it. Turn it off per player with the Worth Display setting.

**Settings.** These change something in SMPCore:

| Setting | Effect |
| --- | --- |
| Public Chat | Off hides other players' chat. |
| Private Messages | Off blocks `/msg` to and from you. |
| Hotbar Server Messages | Sale and delivery summaries above the hotbar. |
| Pay Alerts | Messages when someone pays you. |
| Payments | Off refuses `/pay` to you. |
| Auction Alerts | Messages when your listing sells. |
| Order Alerts | Messages when someone delivers to your order. |
| Order Notifications | Messages when your order completes or expires. |
| Sound Notifications | Sound with alerts and messages. |
| Quick Auction Buy, Auction Quick Sell (+) | Skip the confirmation menus. |
| Chainmail on Respawn | Equips chainmail armor in empty armor slots after you respawn. |
| Mob Spawning | Natural hostile mobs don't spawn near players who all have it off. |
| Phantom Spawning | Off (the default) stops phantoms spawning for you. |
| Night Vision | Permanent night vision. |
| Player Visibility | Off hides other players. |
| Scoreboard | The sidebar with money, kills, deaths, playtime and team. |
| Team Invites, Team Chat | Off refuses team invites. Team Chat on sends your chat to your team only. |
| Worth Display | The `Worth: $X` tooltip line (needs PacketEvents). |

The rest are stored so players see BagelSMP's full menu: Chat Server Messages, Bounty Alerts, Duel Alerts, Fast Crystals, Totem Particles, Explosion Particles, TP Auto, Voice Chat, Hide Name, TPA Confirm Menus, Random Coords, Display Rank, TPA Requests, TPA Here Requests, After Duel Songs and Quiet Spawn. Other plugins can read them with `SMPCore.get().settings().on(player, Setting.X)`. To hide them from the menu, set `settings.show-preference-only: false`.

**Leaderboards.** Kills, deaths, mobs killed, blocks placed and broken, and playtime come from vanilla statistics, so play from before SMPCore was installed counts. They're copied to the database every 5 minutes, when players join or leave, and before a leaderboard opens. Team totals are the sums of their members' totals.

## Prices

`prices.yml` holds BagelSMP's 1,348 sell prices: every `/worth` entry, including 128 enchanted-book levels and 136 potion variants. Each entry has its sell-multiplier category and filter group:

```yaml
"diamond": { price: 120, category: ores, group: ingredients }
"enchanted_book[sharpness=5]": { price: 1500, category: enchanted_books, group: books }
"splash_potion[strong_healing]": { price: 10, category: potions, group: potions }
```

Edit it and run `/smpcore reload`. Items without an entry can't be sold. BagelSMP lists 17 enchanted books at $0: both curses, and every level of Breach, Density, Wind Burst and Lunge. They show in `/worth` but sell for nothing.

[docs/bagelsmp-prices.csv](docs/bagelsmp-prices.csv) has the same table as a spreadsheet. BagelSMP rounds prices on screen ($1.1K, $0.3), so 34 entries marked `possibly_rounded` may be slightly off. Neither its menu nor `/worth` shows more precision.

[docs/bagelsmp-guis.json](docs/bagelsmp-guis.json) has every BagelSMP screen captured: slots, items, names, lore and item components, with player and team names replaced. [docs/bagelsmp-reference.md](docs/bagelsmp-reference.md) summarizes the layouts and messages.

## Configuration

```yaml
starting-balance: 0
sell-multiplier: { step: 0.1, thresholds: [25000, 150000, ...] }   # dollars, at most 20 tiers
auction: { duration-hours: 2160, tax-percent: 0, min-price: 1, max-price: 1t, listing-limit: 18, plus-listing-limit: 45 }
orders: { duration-hours: 168, max-amount: 10000, order-limit: 18, plus-order-limit: 45 }
teams: { max-members: 50, friendly-fire: false }
pay: { minimum: 1 }
settings: { show-preference-only: true }
sidebar: { enabled: true, title: SMP, footer: play.example.net }
```

## Data

Everything is stored in `plugins/SMPCore/data.db` (SQLite): balances, stats, settings, sell progress and history, listings with their items, orders with delivered items, and teams. Money is stored in cents. Back up this file with the world.

When the server stops, open `/sell` and delivery chests are processed, and items waiting in a menu or a price prompt go back to their owner.

## Not copied from BagelSMP

- **Order matching from `/sell`.** DonutSMP sends `/sell` items to higher-paying orders first. SMPCore doesn't.
- **Other systems.** Shards, duels, bounties, treats and TPA aren't included, along with their leaderboards and stats.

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

1. Start a Paper server with `online-mode=false`, `white-list=false`, `Tester` in `ops.json`, and PacketEvents installed. The plugin needs a fresh `plugins/SMPCore` folder.
2. Run:

```sh
cd e2e && npm install
MC_PORT=25565 MC_VERSION=1.21.11 npm test   # mineflayer speaks up to 1.21.11 and 26.1
```

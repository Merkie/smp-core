# BagelSMP reference

Observed on BagelSMP (Minecraft 1.21.11 protocol) on 2026-10-12, with a bot account, at about one command or click every 1.5–3 seconds. `bagelsmp-guis.json` has the full item data for each screen, one screen per line. This is a record of what BagelSMP showed that day, not a spec; SMPCore follows it except where the README says otherwise.

## Style

- Titles and button names use small-caps Unicode (`ᴀᴜᴄᴛɪᴏɴ`), with page numbers in normal digits: `ᴀᴜᴄᴛɪᴏɴ (Page 1/562)`. Changing a page, sort or filter reopens the menu.
- Button names are `#FFDD00`. Selected options read `● Name` in `#FFDD00`, the others `○ Name` in white. Back panes are named in red `#E00202`; confirmation menus use `#FD0100` for Cancel and `#01FC01` for Confirm.
- Prices are `#00FC00` or `#00FF00`. Names in chat are `#FFB347`. ON is bold `#7AFC00` and OFF is bold `#FC0000`.
- Rounding: `$0.5`, `$120`, `$1.1K`, `$10.5K`, `$999K` (for $999,999, so it rounds down), `$2.1B`. Leaderboards show the same numbers without `$`. `/bal` prints the exact amount: `You have $32,242.50.`

## Screens

| Screen | Rows | Layout |
| --- | --- | --- |
| `/worth` → `ɪᴛᴇᴍ ᴘʀɪᴄᴇꜱ (Page x/30)` | 6 | 0–44 items with lore `Price: $X`. 45 previous, 48 cauldron sort (Highest Price / Lowest Price / By name), 49 anvil refresh, 50 hopper filter (All, Blocks, Tools, Food, Combat, Potions, Books, Ingredients, Utilities), 53 next. |
| `/sell` → `ᴘʟᴀᴄᴇ ɪᴛᴇᴍꜱ ɪɴ ʜᴇʀᴇ ᴛᴏ ꜱᴇʟʟ` | 5 | 0–35 free slots. 36–44 category icons with `Progress to 1.1x` and a 21-character strikethrough bar with a percentage. Closing sells and prints `+$80`. |
| `/sellmulti` → `ꜱᴇʟʟ ᴍᴜʟᴛɪᴘʟɪᴇʀ` | 3 | 9–17: crops (wheat), ores (diamond), mob drops (bone), natural (oak leaves), fish (tropical fish), armor and tools (netherite helmet), enchanted books (book), potions (brewing stand), blocks (brick). |
| `<ᴄᴀᴛᴇɢᴏʀʏ> ᴘʀᴏɢʀᴇꜱꜱ` | 6 | Gray filler. 1 icon (click for items). The 1.1×–3.0× panes follow slots 10, 19, 28, 37, 38, 39, 30, 21, 12, 13, 14, 23, 32, 41, 42, 43, 34, 25, 16, 7. Pane names: `ᴄᴏᴍᴘʟᴇᴛᴇ` (lime), `ᴡᴏʀᴋɪɴɢ` (yellow), `ɪɴᴄᴏᴍᴘʟᴇᴛᴇ` (white). Lore: bar + `1.1x 0.0%`, then `$0 / $25K`. 45 is the red Back pane. |
| `<ᴄᴀᴛᴇɢᴏʀʏ> ɪᴛᴇᴍꜱ (Page x/y)` | 6 | Items cheapest first. 45 is Back on page 1 and Previous after that. 53 next. |
| `/ah` → `ᴀᴜᴄᴛɪᴏɴ (Page x/y)` | 6 | Lore `Price:`, `Seller:`, `Time Left: 89d 23h`. 47 cauldron filter, 48 hopper sort (Recently Listed / Oldest First / Most Expensive / Cheapest First), 49 anvil (`/ah sell (price)` hint), 50 sign search, 51 chest Your Items, 53 next. |
| `ᴄᴏɴꜰɪʀᴍ ᴘᴜʀᴄʜᴀꜱᴇ`, `ᴄᴏɴꜰɪʀᴍ ʟɪꜱᴛɪɴɢ`, `ᴄᴏɴꜰɪʀᴍ ᴄᴀɴᴄᴇʟ` | 3 | 11 red Cancel, 13 item, 15 lime Confirm. |
| `ᴀᴜᴄᴛɪᴏɴ -> ʏᴏᴜʀ ɪᴛᴇᴍꜱ` | 4 | 0 map "Sell Item" (opens a hopper `ɪɴꜱᴇʀᴛ ɪᴛᴇᴍ`: 0 cancel, 2 item, 4 confirm). Listings from 1. 26 book `Listing Limit: 0/18`. |
| `/orders` → `ᴏʀᴅᴇʀꜱ (Page x/y)` | 6 | White item name. Lore: blank, `$20M each`, `0/1 Delivered`, blank, `Click to deliver items`. 47 cauldron filter, 48 hopper sort (Most Delivered / Most Paid / Recently Listed / Most Money Per Item), 49 refresh, 50 search, 51 Your Orders, 52 next. |
| `ᴏʀᴅᴇʀꜱ -> ʏᴏᴜʀ ᴏʀᴅᴇʀꜱ` | 6 | Your orders first, with lore `1 requested`, blank, `$1 each`, `0/1 Delivered`, blank, `6d 23h 59m Until Order expires`. Then gray `New Order` panes up to slot 17, and red `Max Orders / + access only.` for 18–44. 48 sort, 49 refresh, 50 book. |
| `ᴏʀᴅᴇʀꜱ -> ᴇᴅɪᴛ ᴏʀᴅᴇʀ` | 3 | Gray panes 0, 1, 2, 9, 11, 18, 19, 20 framing the order at 10. 13 red `ᴄᴀɴᴄᴇʟ` (`Click to cancel this order`), 15 chest `ᴄᴏʟʟᴇᴄᴛ` (`Click to collect items`). |
| `ᴏʀᴅᴇʀꜱ -> ᴄᴀɴᴄᴇʟ ᴏʀᴅᴇʀ` | 3 | 10 red Cancel (`Click to return`), 13 the order, 16 lime Confirm (`Click to cancel order`). |
| `ᴏʀᴅᴇʀꜱ -> ɴᴇᴡ ᴏʀᴅᴇʀ` | 3 | 10 cancel, 12 item (default Stone), 13 chest amount, 14 emerald price, 16 confirm `(Total: $0)`. |
| `ᴏʀᴅᴇʀꜱ -> ꜱᴇʟᴇᴄᴛ ɪᴛᴇᴍ` | 6 | Every item A–Z, `Click to select`. 45 back, 48 sort A-Z/Z-A, 49 filter, 50 search, 53 next. |
| `ᴏʀᴅᴇʀꜱ -> ᴅᴇʟɪᴠᴇʀ ɪᴛᴇᴍꜱ` | 4 | All free slots. |
| `/settings` → `ꜱᴇᴛᴛɪɴɢꜱ` | 4 | 36 toggles in `Setting` order. Lore `Currently: ON/OFF`; + toggles add `+ access only.` |
| `/leaderboard` → `ʟᴇᴀᴅᴇʀʙᴏᴀʀᴅꜱ` | 3 | 9 team, 10 money, 11 deaths, 12 playtime, 13 placed, 14 broken, 15 mobs, 16 kills, 17 duels. |
| `ᴍᴏꜱᴛ ᴍᴏɴᴇʏ (Page x/y)` | 6 | Heads with `Money: 1.6B (#1)`. 45 back, 48 your own head and rank, 49 refresh, 50 search, 53 next. A head opens `<ɴᴀᴍᴇ> ꜱᴛᴀᴛꜱ`. |
| `ᴛᴇᴀᴍ ᴍᴏɴᴇʏ (Page x/y)` | 6 | Banners with `Money: 2.4B (#1)`, `Owner:`, `Members: 20/50`. 46 hopper sort (Kills, Money, Deaths, Mobs Killed, Blocks Placed, Blocks Broken, Playtime, Duel Wins, Duel Losses). |
| Team page | 6 | 4 banner (`Owner`, `Created: Aug 27, 2026`, `Members`). 9–17 totals with ranks. Member heads from 18: `[Leader] name`, `Joined: date`. Gray `ᴏᴘᴇɴ ꜱʟᴏᴛ` panes after. 45 back. |
| `/sellhistory` → `ꜱᴇʟʟ ʜɪꜱᴛᴏʀʏ (Page x/y)` | 6 | 48 sort (Most Sold, Least Sold, Most Money, Least Money, Recently Sold, Oldest Sold), 49 refresh, 50 filter. |
| `/shop` → `ꜱʜᴏᴘ` | 3 | 11 End (end stone), 12 Nether (netherrack), 13 Gear (totem), 14 Food (cooked beef), 15 Shard Shop (amethyst shard, `#A303F9`). Lore `Click to view the end shop`. |
| `ꜱʜᴏᴘ - ᴇɴᴅ` and the others | 3 | Items at 9–17 with white names and `Buy Price: $X` for the starting amount (End Stone starts at 16, $64). 18 red Back. `ꜱʜᴏᴘ - ꜱʜᴀʀᴅꜱ`: crate keys at 2–6 and spawners at 9–17, named like `ᴘɪɢ ꜱᴘᴀᴡɴᴇʀ` in the mob's color, with `Buy Price: 750x Shards` (purple, `Shards` bold). |
| `ʙᴜʏɪɴɢ ᴘᴏᴛᴀᴛᴏ` | 3 | 13 the item at the chosen amount, with the total. Red `1` (9), `-16` (10), `-1` (11); green `+1` (15), `+16` (16), `64` (17). A pane shows only if its change stays between 1 and a full stack, so unstackable items get none and ender pearls get `16` instead of `64`. 21 red Cancel goes back to the category; 23 green Confirm buys and stays open at the same amount (seen 2026-11-13; an amount pane opens a new menu). A Confirm within about two ticks of the last purchase is ignored with no message. With no empty slot it answers `You don't have enough inventory space.` (red). `You bought 384 End Stone for $1.5K.` comes once, about 3 seconds after the last purchase, with the total. Reds `#E00202`, greens `#02DE4F`. |
| `/rtp` → `ʀᴀɴᴅᴏᴍ ᴛᴇʟᴇᴘᴏʀᴛ` | 3 | 11 Overworld (grass block), 13 Nether (netherrack), 15 End (end stone). Lore: `Click to randomly teleport`, blank, `Players (907)`, `NA East (290ms)`. `/rtp overworld\|nether\|end` skips the menu. |
| `/afk` → `ᴀꜰᴋ ᴀʀᴇᴀꜱ (Page x/y)` | 6 | AFK zones (`ᴀꜰᴋ 1`, `119/200`). Arriving shows the title `ᴀꜰᴋ` (`#A500F8`) over `Earn one shard per minute`. |

## Teleport requests

Commands: `/tpa`, `/tpahere`, `/tpaccept`, `/tpadeny`, `/tpacancel`, `/tpauto` (and staff `/tphere`). `/tpa` and `/tpaccept` open `ᴄᴏɴꜰɪʀᴍ ʀᴇǫᴜᴇꜱᴛ` (3 rows): 10 red Cancel (closes; the request stays), 12 `ʟᴏᴄᴀᴛɪᴏɴ` (grass block `Overworld`, amethyst block `AFK Lobby`...), 13 the other player's head `ᴘʟᴀʏᴇʀ` with their name, 14 feather `ʀᴇɢɪᴏɴ` `NA East (41ms)`, 16 lime Confirm. Names `#FFDD00`, lore gray. Requests expire after 60 seconds. An accepted request starts the teleport countdown for whoever moves; when it ends, `You teleported.` shows above the hotbar.

Public chat lines run `/tpa <name>` when clicked. Hovering shows the name (`#B5B4B9`), a strikethrough `----------` (`#BEC3CB`), the sidebar's Money, Kills, Playtime, Deaths and Shards lines, another rule, and `ᴄʟɪᴄᴋ ᴛᴏ ᴛᴇʟᴇᴘᴏʀᴛ` in gray.

```text
You sent Bot2 a teleport request. This teleport request might be a tp trap.   (trap warning red)
Bot sent you a tpa request.          [CLICK] or type /tpaccept Bot.     This teleport request might be a tp trap.
You sent Bot a tpahere.              Bot2 sent you a tpahere request.
You accepted this tpa.               Bot2 accepted your teleport request.
You denied Bot's teleport request.   Bot2 denied your teleport request.
You cancelled your teleport request to Bot2.        Your teleport request to Bot2 expired.
You've turned on tpauto.             You've turned off tpauto.
You can not teleport to yourself.    This user is offline or does not exist.          (red)
You already have a pending teleport request to this player.   You have no pending teleport requests.   You have no outgoing teleport requests.
```

## Homes

`/home` and `/homes` open `ʜᴏᴍᴇꜱ` (4 rows): 10 and 19 the team home (red banner and dye, `You don't have a team.`). Homes 1-5 are beds at 12-16 and dyes at 21-25 (SMPCore has no teams, so it centers them at 11-15 and 20-24). A set home shows its bed color, named `ʜᴏᴍᴇ 1` (`#FFB347`) plus its name, with `Click to teleport to your home` or `Click to open home settings`. An empty slot is a light gray bed or gray dye, `ɴᴏ ʜᴏᴍᴇ ꜱᴇᴛ`, `Click to create a home`. A locked slot is a red bed or dye, `ɴᴏ ᴘᴇʀᴍɪꜱꜱɪᴏɴ`, `You need Bagel+ for this home.` Normal players get 2 homes.

`/sethome [1-5]` puts an orange `ʜᴏᴍᴇ ʙᴇᴅ` (`#FFB347`, lore `Place it where you want your home.`) in place of the held item: `Place the bed where you want your home.` Scrolling to another slot gives the item back: `Home creation cancelled.` Placing it: `Home 1 set.` and the item comes back. Setting a used number moves the home and removes its old bed. Going home runs the teleport countdown and lands beside the bed, with no message on arrival.

Right-clicking your own home bed opens a menu titled with the home's name (`ʜᴏᴍᴇ 1`): 11 oak sign `ʀᴇɴᴀᴍᴇ` (sign `Set home name`; `Home 1 renamed.`), 13 `ʙᴇᴅ ᴄᴏʟᴏʀ` (`Click to cycle.`, through the dye colors in order), 15 compass `ꜱᴇᴛ ʀᴇꜱᴘᴀᴡɴ ᴘᴏɪɴᴛ` (`Respawn at this bed when you die.`, then `Currently your respawn point.`; `Respawn point set.`). Names `#FFB347`, lore gray. Someone else's bed opens `ᴘʟᴀʏᴇʀ'ꜱ ʜᴏᴍᴇ` with the owner's head at 13 and `This bed is Player's home.`

Breaking a home bed opens `ʙʀᴇᴀᴋ ʜᴏᴍᴇ`: 11 Cancel, 13 the bed (`ʙʀᴇᴀᴋ ʜᴏᴍᴇ 1`, `Breaking this bed deletes home 1.`, or for someone else's `ʙʀᴇᴀᴋ ᴘʟᴀʏᴇʀ'ꜱ ʜᴏᴍᴇ`, `This bed is Player's home.`, `Breaking it deletes their home.`), 15 Confirm. Confirming: `Home 1 Base deleted.`, or `You broke Player's home.` and the owner gets `Bot2 broke your home 1.` The bed drops nothing.

## Spawners

From the owner's screenshots and description (2026-10-12); the bots can't afford one (750+ shards). Natural spawners are vanilla. Spawners from the Shard Shop spawn no mobs and give no XP: they collect the drops their mobs would have given, like a chest. Right-clicking one with the same kind of spawner stacks it into the block, and chat says `This spawner now holds ` (gray) `39 Skeleton spawners` (`#FFB347`) `.` (gray), the only spawner message. Right-clicking it otherwise opens `39 ꜱᴋᴇʟᴇᴛᴏɴ ꜱᴘᴀᴡɴᴇʀꜱ` (6 rows): the drops in full stacks at 0-44, a gold ingot at 48, the mob's head at 49, a dropper at 50, and an arrow at 53 (next page). The head is named like the title in `#FFDD00`, with lore lines such as `14K` (yellow) ` Bone` (white), `14.2K Arrow`, then `(32% filled)` (yellow). Mining a stacked spawner, with or without Silk Touch, drops one and leaves the rest until the last is mined. The dropper throws the page's items from the player, the way they're facing, like pressing Q. The gold ingot's and dropper's names weren't captured; SMPCore calls them Sell All and Drop Page, after DonutSMP.

## Teleport countdown

`/home`, `/rtp` and an accepted `/tpa` show `Teleporting in 5s` above the hotbar (gray, the `5s` `#FFB347`), then 4s, 3s, 2s, 1s, a second apart, and teleport a second after `1s`. Moving cancels it: `Teleport cancelled because you moved.` in red, in chat and above the hotbar. Turning in place doesn't.

## Hotbar messages

With Hotbar Server Messages on (the default), BagelSMP repeats most messages above the hotbar too: `Place the bed where you want your home.`, `Home 1 set.`, `Home 1 deleted.`, `You teleported to a random location.`, `X sent you a tpa request.` (the first line only), `You accepted this tpa.`, `X accepted your teleport request.` Sending a /tpa shows a shorter `You sent a teleport request.` there. mineflayer drops this packet (`action_bar`), so the explorer listens for it directly.

## Sidebar

Title: `Bagel SMP` in bold, each letter a step from `#FFB347` to `#FFCC33`. Score numbers are hidden. The lines are built from team prefixes:

```text
                                        (blank)
$ Money 100K          $ bold #00FF00, value #00FF00
🍭 Treats 100         #FF6A00 (Halloween event)
★ Shards 47           #A503FC
🗡 Kills 0            #FF0000
☠ Deaths 0            #FC7703
⌛ Keyall 18m 22s     #00A6FF (time to the next key-all)
⌚ Playtime 2h 36m     #FFDD00
                        (24 spaces, which set the width)
NA East (41ms)        gray, ping #FFB347
```

Labels are white; each icon and value share the line's color.

## Signs

Amount, price and search buttons open a sign that exists only for that player: an oak sign a few blocks away, reading `""`, `↑↑↑↑↑↑↑↑↑↑↑↑`, then `Amount`, `Price` or `Search`, then `""`. The answer goes on the first line. After an amount or price, the New Order menu reopens with the value filled in.

## Worth tooltips

Items in your inventory, in other containers, and in some menu slots get one more lore line: `Worth: ` (gray) and the stack's value (`#00FF00`), such as `Worth: $80` for 16 cooked beef.

## Messages

```text
1 Diamond is worth $120.
+$80
You have $80.00.
You paid knockoutjs $1.5.            knockoutjs paid you $10.5K.
You don't have enough funds to do this.   You can not pay yourself.   This user does not exist.
The minimum payment is $1.           That number is invalid.
You listed Stone Sword for $999K.    You unlisted Stone Sword.
Purchased Chainmail Chestplate from Seller!   (then back to /ah)
You ordered 1 Stone.                 (then back to /orders)
You cancelled the order successfully.
You bought 1 Potato for $50.          (the buy screen stays open)
You teleported to a random location.  (about 5 seconds after clicking)
You have ★1.2K.                       (/shards)
You are not in a team. Use /team create (name).
Usage: /team join (team)             Link your Discord account with /link before creating a team.
YOU -> name: message                 name -> YOU: message
ᴍᴏʙ ꜱᴘᴀᴡɴɪɴɢ ɪꜱ ɴᴏᴡ ᴏɴ
```

Public chat shows a `+` (`#FFB347`) before a + player's name, the name in `#B5B4B9` and `: message` in `#CDCFD7`.

## Not observed

These weren't captured: delivering to an order, an order that completed or expired, and buying from the Shard Shop.

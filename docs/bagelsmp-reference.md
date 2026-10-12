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
| `ʙᴜʏɪɴɢ ᴘᴏᴛᴀᴛᴏ` | 3 | 13 the item at the chosen amount, with the total. Red `1` (9), `-16` (10), `-1` (11); green `+1` (15), `+16` (16), `64` (17). A pane shows only if its change stays between 1 and a full stack, so unstackable items get none and ender pearls get `16` instead of `64`. 21 red Cancel goes back to the category; 23 green Confirm buys and stays open. Reds `#E00202`, greens `#02DE4F`. |
| `/rtp` → `ʀᴀɴᴅᴏᴍ ᴛᴇʟᴇᴘᴏʀᴛ` | 3 | 11 Overworld (grass block), 13 Nether (netherrack), 15 End (end stone). Lore: `Click to randomly teleport`, blank, `Players (907)`, `NA East (290ms)`. `/rtp overworld\|nether\|end` skips the menu. |
| `/afk` → `ᴀꜰᴋ ᴀʀᴇᴀꜱ (Page x/y)` | 6 | AFK zones (`ᴀꜰᴋ 1`, `119/200`). Arriving shows the title `ᴀꜰᴋ` (`#A500F8`) over `Earn one shard per minute`. |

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

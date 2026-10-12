# BagelSMP reference

Observed on BagelSMP (Minecraft 1.21.11 protocol) on 2026-10-12, with a bot account, at about one command or click every 1.5–3 seconds. `bagelsmp-guis.json` has the full item data for each screen, one screen per line. This is a record of what BagelSMP showed that day, not a spec; SMPCore follows it except where the README says otherwise.

## Style

- Titles and button names use small-caps Unicode (`ᴀᴜᴄᴛɪᴏɴ`), with page numbers in normal digits: `ᴀᴜᴄᴛɪᴏɴ (Page 1/562)`. Changing a page, sort or filter reopens the menu.
- Button names are `#FFDD00`. Selected options read `● Name` in `#FFDD00`, the others `○ Name` in white.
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
You are not in a team. Use /team create (name).
Usage: /team join (team)             Link your Discord account with /link before creating a team.
YOU -> name: message                 name -> YOU: message
ᴍᴏʙ ꜱᴘᴀᴡɴɪɴɢ ɪꜱ ɴᴏᴡ ᴏɴ
```

## Not observed

These weren't captured: delivering to an order, and an order that completed or expired.

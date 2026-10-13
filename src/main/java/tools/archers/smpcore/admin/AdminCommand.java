package tools.archers.smpcore.admin;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.catalog.Catalog;
import tools.archers.smpcore.catalog.SellCategory;
import tools.archers.smpcore.economy.Accounts;
import tools.archers.smpcore.economy.Shards;

/** /smp: server setup and admin tools (smpcore.admin). */
public final class AdminCommand implements TabExecutor {
    private static final List<String> SUBCOMMANDS = List.of("setup", "setworth", "plus", "shards", "spawner", "reload");

    private final SMPCore plugin;

    public AdminCommand(SMPCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "setup" -> {
                if (sender instanceof Player player) SetupMenu.start(player);
                else sender.sendMessage(Text.error("Run /smp setup in game."));
            }
            case "setworth" -> setWorth(sender, args);
            case "plus" -> plus(sender, args);
            case "shards" -> shards(sender, args);
            case "spawner" -> spawner(sender, args);
            case "reload" -> {
                plugin.reload();
                sender.sendMessage(Text.of("SMPCore reloaded: " + plugin.catalog().entries().size() + " prices.", Text.MONEY));
            }
            default -> {
                sender.sendMessage(Text.of("SMPCore admin commands:", Text.accent()));
                for (String line : List.of(
                    "/smp setup - name, colors, random teleport, AFK area",
                    "/smp setworth (item|hand) (price) [category] - set a sell price",
                    "/smp plus give|remove (player) - give or take the + rank",
                    "/smp plus list - everyone with the + rank",
                    "/smp shards give|take|set (player) (amount)",
                    "/smp spawner (player) (mob) [amount] - give shop spawners",
                    "/smp reload - re-read config.yml, prices.yml and shop.yml")) {
                    sender.sendMessage(Text.of(line, Text.GRAY));
                }
            }
        }
        return true;
    }

    /** Sets an item's sell price in prices.yml and reloads it. A new item needs a category; it defaults to blocks. */
    private void setWorth(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(Text.error("Usage: /smp setworth (item|hand) (price) [category]"));
            return;
        }
        String key = itemKey(sender, args[1]);
        if (key == null) return;
        long price = Money.parse(args[2]);
        if (price < 0) {
            sender.sendMessage(Text.error("That number is invalid."));
            return;
        }
        Optional<SellCategory> category = args.length > 3 ? SellCategory.parse(args[3]) : Optional.empty();
        if (args.length > 3 && category.isEmpty()) {
            sender.sendMessage(Text.error("Categories: " + String.join(", ", categoryNames())));
            return;
        }
        File file = new File(plugin.getDataFolder(), "prices.yml");
        YamlConfiguration prices = YamlConfiguration.loadConfiguration(file);
        Optional<Catalog.Entry> existing = plugin.catalog().entry(key);
        BigDecimal dollars = BigDecimal.valueOf(price, 2).stripTrailingZeros();
        prices.set(key + ".price", dollars.scale() > 0 ? dollars.doubleValue() : dollars.longValueExact());
        if (category.isPresent() || existing.isEmpty()) prices.set(key + ".category", category.map(SellCategory::id).orElse("blocks"));
        if (existing.isEmpty()) {
            Material material = Material.matchMaterial(key);
            prices.set(key + ".group", material != null ? plugin.catalog().group(new ItemStack(material)).name().toLowerCase(Locale.ROOT) : "utilities");
        }
        try {
            prices.save(file);
        } catch (IOException e) {
            sender.sendMessage(Text.error("Couldn't save prices.yml: " + e.getMessage()));
            return;
        }
        plugin.reload();
        String name = plugin.catalog().entry(key).map(Catalog.Entry::name).orElse(key);
        sender.sendMessage(price == 0
            ? Text.of("1 " + name, Text.NAME, " now sells for nothing.", Text.GRAY)
            : Text.of("1 " + name, Text.NAME, " is now worth ", Text.GRAY, Money.brief(price), Text.MONEY, ".", Text.GRAY));
    }

    /** prices.yml key for "hand", an item name ("Diamond"), an id ("diamond") or a full key ("enchanted_book[sharpness=5]"). */
    private String itemKey(CommandSender sender, String typed) {
        if (typed.equalsIgnoreCase("hand")) {
            if (!(sender instanceof Player player) || player.getInventory().getItemInMainHand().isEmpty()) {
                sender.sendMessage(Text.error("Hold the item you want to price."));
                return null;
            }
            return Catalog.key(player.getInventory().getItemInMainHand());
        }
        Optional<Catalog.Entry> entry = plugin.catalog().find(typed.replace('_', ' '));
        if (entry.isPresent()) return entry.get().key();
        String key = typed.toLowerCase(Locale.ROOT).replace("minecraft:", "");
        if (plugin.catalog().entry(key).isPresent()) return key;
        Material material = Material.matchMaterial(key);
        if (material == null || !material.isItem() || material.isAir()) {
            sender.sendMessage(Text.error("There is no item called " + typed + "."));
            return null;
        }
        return Catalog.key(new ItemStack(material));
    }

    private void plus(CommandSender sender, String[] args) {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        String rank = plugin.brand().plainPlus();
        if (action.equals("list")) {
            List<String> names = plugin.plus().names();
            sender.sendMessage(Text.of(rank + " players (" + names.size() + "): ", Text.GRAY, names.isEmpty() ? "none" : String.join(", ", names), Text.NAME));
            return;
        }
        if (args.length < 3 || !List.of("give", "remove").contains(action)) {
            sender.sendMessage(Text.error("Usage: /smp plus give|remove (player) or /smp plus list"));
            return;
        }
        Optional<Accounts.Account> target = plugin.accounts().find(args[2]);
        if (target.isEmpty()) {
            sender.sendMessage(Text.error("This user does not exist."));
            return;
        }
        UUID uuid = target.get().uuid();
        String name = target.get().name();
        if (action.equals("give")) {
            if (!plugin.plus().grant(uuid)) {
                sender.sendMessage(Text.error(name + " already has " + rank + "."));
                return;
            }
            sender.sendMessage(Text.of("Gave ", Text.GRAY, name, Text.NAME, " ", Text.GRAY).append(plugin.brand().plus()).append(Text.of(".", Text.GRAY)));
            Player online = Bukkit.getPlayer(uuid);
            if (online != null) online.sendMessage(Text.of("You now have ", Text.GRAY).append(plugin.brand().plus()).append(Text.of("!", Text.GRAY)));
        } else {
            if (!plugin.plus().revoke(uuid)) {
                sender.sendMessage(Text.error(name + " doesn't have " + rank + " from /smp plus."));
                return;
            }
            sender.sendMessage(Text.of("Took ", Text.GRAY).append(plugin.brand().plus()).append(Text.of(" from ", Text.GRAY, name, Text.NAME, ".", Text.GRAY)));
        }
    }

    /** Gives shop spawners, which make loot instead of mobs, like the Shard Shop's. */
    private void spawner(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(Text.error("Usage: /smp spawner (player) (mob) [amount]"));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        EntityType mob = Registry.ENTITY_TYPE.get(NamespacedKey.minecraft(args[2].toLowerCase(Locale.ROOT).replace("minecraft:", "")));
        long amount = args.length > 3 ? Money.count(args[3]) : 1; // "1k" works
        if (target == null) {
            sender.sendMessage(Text.error("This user is offline or does not exist."));
        } else if (mob == null || !mob.isAlive() || !mob.isSpawnable()) {
            sender.sendMessage(Text.error("There is no mob called " + args[2] + "."));
        } else if (amount < 1) {
            sender.sendMessage(Text.error("That number is invalid."));
        } else {
            // Only what fits in their inventory, rather than thousands of items on the ground
            ItemStack item = plugin.shop().spawner(mob);
            long given = Math.min(amount, Items.room(target, item));
            for (long left = given; left > 0; left -= item.getMaxStackSize()) target.getInventory().addItem(item.asQuantity((int) Math.min(left, item.getMaxStackSize())));
            sender.sendMessage(Text.of("Gave ", Text.GRAY, target.getName(), Text.NAME, " " + given + " ", Text.GRAY).append(item.effectiveName()).append(Text.of(".", Text.GRAY)));
            if (given < amount) sender.sendMessage(Text.error((amount - given) + " didn't fit in their inventory."));
        }
    }

    private void shards(CommandSender sender, String[] args) {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (args.length < 4 || !List.of("give", "take", "set").contains(action)) {
            sender.sendMessage(Text.error("Usage: /smp shards give|take|set (player) (amount)"));
            return;
        }
        Optional<Accounts.Account> target = plugin.accounts().find(args[2]);
        long amount = Money.count(args[3]); // "10k" works
        if (target.isEmpty()) {
            sender.sendMessage(Text.error("This user does not exist."));
            return;
        }
        if (amount < 0) {
            sender.sendMessage(Text.error("That number is invalid."));
            return;
        }
        UUID uuid = target.get().uuid();
        Shards shards = plugin.shards();
        switch (action) {
            case "give" -> shards.add(uuid, amount);
            case "take" -> shards.set(uuid, Math.max(0, shards.balance(uuid) - amount));
            default -> shards.set(uuid, amount);
        }
        sender.sendMessage(Text.of(target.get().name(), Text.NAME, " now has ", Text.GRAY, Shards.format(shards.balance(uuid)), Text.SHARDS, ".", Text.GRAY));
    }

    private static List<String> categoryNames() {
        List<String> names = new ArrayList<>();
        for (SellCategory category : SellCategory.values()) names.add(category.shortName());
        return names;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        String sub = args.length > 1 ? args[0].toLowerCase(Locale.ROOT) : "";
        List<String> options = switch (args.length) {
            case 1 -> SUBCOMMANDS;
            case 2 -> switch (sub) {
                case "setworth" -> {
                    List<String> items = new ArrayList<>(List.of("hand"));
                    plugin.catalog().entries().forEach(e -> items.add(e.key()));
                    yield items;
                }
                case "plus" -> List.of("give", "remove", "list");
                case "shards" -> List.of("give", "take", "set");
                case "spawner" -> null;
                default -> List.of();
            };
            case 3 -> sub.equals("plus") || sub.equals("shards") ? null
                : sub.equals("spawner") ? Registry.ENTITY_TYPE.stream().filter(t -> t.isAlive() && t.isSpawnable()).map(t -> t.getKey().getKey()).toList()
                : List.of();
            case 4 -> sub.equals("setworth") ? categoryNames() : List.of();
            default -> List.of();
        };
        if (options == null) return null;
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(last)).limit(100).toList();
    }
}

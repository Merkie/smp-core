package tools.archers.smpcore.spawners;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.PlayerSaves;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.catalog.Catalog;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;
import tools.archers.smpcore.sell.SellService;

/**
 * A shop spawner's storage, titled like BagelSMP's "39 ꜱᴋᴇʟᴇᴛᴏɴ ꜱᴘᴀᴡɴᴇʀꜱ": the drops at 0-44 (click one
 * to take it), previous page at 45, Sell All at 48, the mob's head (or the block) with what's stored and how full
 * at 49, Drop Page at 50 (throws the page's items like pressing Q) and next page at 53.
 */
public final class SpawnerMenu extends Menu {
    private static final int PAGE_SIZE = Buttons.PAGE_SIZE;

    final Spawner spawner;
    long page;
    private final Player player;

    SpawnerMenu(Player player, Spawner spawner, long page) {
        super(6, Money.number(spawner.count) + " " + Text.smallCaps(spawner.type.displayName() + (spawner.count == 1 ? " Spawner" : " Spawners")));
        this.player = player;
        this.spawner = spawner;
        this.page = page;
        render();
    }

    /** Draws the current page; also used when the spawner's storage changes while it's open. */
    void render() {
        long pages = Math.max(1, (spawner.stackCount() - 1) / PAGE_SIZE + 1);
        page = Math.min(page, pages - 1);
        List<ItemStack> stacks = spawner.page(page);
        for (int slot = 0; slot < PAGE_SIZE; slot++) {
            int index = slot;
            if (index >= stacks.size()) {
                set(slot, null);
                continue;
            }
            ItemStack stack = stacks.get(index);
            button(slot, stack, e -> take(stack));
        }
        if (page > 0) button(45, Buttons.previous(), e -> turn(-1));
        else set(45, null);
        if (page < pages - 1) button(53, Buttons.next(), e -> turn(1));
        else set(53, null);

        SellService sell = SMPCore.get().sell();
        long value;
        try { value = spawner.stock().stream().mapToLong(stock -> sell.quote(player.getUniqueId(), stock)).reduce(0, Math::addExact); }
        catch (ArithmeticException e) { value = Long.MAX_VALUE; }
        button(48, Icon.of(Material.GOLD_INGOT).name("Sell All")
            .lore(Text.of("Worth: ", Text.GRAY, Money.brief(value), Text.MONEY))
            .lore("Click to sell everything inside").build(), e -> sellAll());
        set(49, info());
        button(50, Icon.of(Material.DROPPER).name("Drop Page").lore("Click to drop this page's items").build(), e -> dropPage());
    }

    /** The mob's head or the block: "39 ꜱᴋᴇʟᴇᴛᴏɴ ꜱᴘᴀᴡɴᴇʀꜱ", optional custom rate, then each item stored ("14K Bone"), then how full it is. */
    private ItemStack info() {
        Icon head = Icon.of(head(spawner.type)).name(Money.number(spawner.count) + " " + Text.smallCaps(spawner.type.displayName() + (spawner.count == 1 ? " Spawner" : " Spawners")));
        if (Math.abs(spawner.rate - 1.0) >= 1e-6) head.lore(Text.of("Rate: ", Text.GRAY, Spawners.formatRate(spawner.rate), Text.accent()));
        for (Spawner.Entry entry : spawner.loot) head.lore(Text.of(Money.number(entry.amount), Text.accent(), " " + Catalog.name(entry.item), Text.WHITE));
        long capacity = spawner.capacity(SMPCore.get().getConfig().getLong("spawners.capacity-per-spawner", 2304));
        long percent = Math.round(spawner.stored() * 100.0 / Math.max(1, capacity));
        return head.lore(Text.of("(" + percent + "% filled)", Text.accent())).build();
    }

    private static Material head(SpawnerType type) {
        if (type.isBlock()) return type.block();
        return switch (type.mob()) {
            case SKELETON -> Material.SKELETON_SKULL;
            case WITHER_SKELETON -> Material.WITHER_SKELETON_SKULL;
            case ZOMBIE -> Material.ZOMBIE_HEAD;
            case CREEPER -> Material.CREEPER_HEAD;
            case PIGLIN -> Material.PIGLIN_HEAD;
            case ENDER_DRAGON -> Material.DRAGON_HEAD;
            default -> {
                Material egg = Material.matchMaterial(type.key() + "_spawn_egg");
                yield egg != null ? egg : Material.SPAWNER;
            }
        };
    }

    private void turn(int by) {
        new SpawnerMenu(player, spawner, page + by).open(player);
    }

    /** Moves the clicked stack into the player's inventory, as much as fits. */
    private void take(ItemStack stack) {
        int amount = (int) Math.min(Math.min(stack.getAmount(), spawner.amountOf(stack)), Items.room(player, stack));
        if (amount <= 0) {
            if (spawner.amountOf(stack) > 0) player.sendMessage(Text.error("Your inventory is full."));
            render();
            return;
        }
        spawner.take(stack, amount);
        SMPCore.get().spawners().save(spawner); // before the items are given, so a crash can't copy them
        player.getInventory().addItem(stack.asQuantity(amount));
        PlayerSaves.soon(player);
        SMPCore.get().spawners().refresh(spawner, false);
    }

    /** Sells every sellable item inside at the player's /sell prices; the rest stays. */
    private void sellAll() {
        SellService.StockSale sale = SMPCore.get().sell().sellStock(player, spawner.stock(), kept -> SMPCore.get().spawners().saveStock(spawner, kept));
        spawner.stock(sale.kept());
        SMPCore.get().spawners().refresh(spawner, false);
        if (sale.total() <= 0) {
            player.sendMessage(Text.error("Nothing in this spawner can be sold."));
            return;
        }
        player.updateInventory(); // worth tooltips follow a new multiplier
        player.sendMessage(Text.of("+" + Money.brief(sale.total()), Text.MONEY));
        SMPCore.get().effects().hotbar(player, Text.of("Sold " + Money.number(sale.count()) + " items for ", Text.GRAY, Money.brief(sale.total()), Text.MONEY));
    }

    /** Throws this page's items the way the player is looking, as if they pressed Q. */
    private void dropPage() {
        List<ItemStack> stacks = spawner.page(page);
        List<ItemStack> dropped = new ArrayList<>();
        for (int i = 0; i < stacks.size(); i++) {
            ItemStack stack = stacks.get(i);
            long taken = spawner.take(stack, stack.getAmount());
            if (taken > 0) dropped.add(stack.asQuantity((int) taken));
        }
        if (dropped.isEmpty()) return;
        SMPCore.get().spawners().save(spawner);
        for (ItemStack item : dropped) player.dropItem(item);
        SMPCore.get().spawners().refresh(spawner, false);
    }

    /** The drops show their worth in tooltips, like items in a chest. */
    @Override
    public boolean showsWorth(int slot) {
        return slot < PAGE_SIZE;
    }

    @Override
    public boolean canUse(Player viewer) {
        var at = spawner.center();
        return at != null && SMPCore.get().spawners().at(at.getBlock()).orElse(null) == spawner;
    }
}

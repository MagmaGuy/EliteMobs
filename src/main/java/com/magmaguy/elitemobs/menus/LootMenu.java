package com.magmaguy.elitemobs.menus;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.CustomModelsConfig;
import com.magmaguy.elitemobs.config.menus.premade.LootMenuConfig;
import com.magmaguy.elitemobs.items.customloottable.SharedLootTable;
import com.magmaguy.elitemobs.items.customloottable.SharedLootTable.LootRollEntry;
import com.magmaguy.elitemobs.quests.dialogue.OffsetFontUtil;
import com.magmaguy.elitemobs.utils.CustomModelAdder;
import com.magmaguy.magmacore.util.ItemStackGenerator;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Each roll has a matching position in the Greed and Need trays, even for identical drops. */
public class LootMenu extends EliteMenu {
    private static final Map<UUID, List<LootMenu>> playerLoot = new HashMap<>();
    private static final Map<UUID, Integer> nextSessionIndex = new HashMap<>();
    private static final int PREVIOUS = 0, GREED = 1, CLOCK = 4, NEED = 7, NEXT = 8;
    private static final int COLUMNS = 4, TRAY_OFFSET = 5, COMPACT_ROWS = 2, FULL_ROWS = 5;
    private static final String COMPACT_BOARD = "\uDB83\uDE0F", FULL_BOARD = "\uDB83\uDE10";

    private final SharedLootTable sharedLootTable;
    private final SharedLootTable.PlayerTable playerTable;
    private final Player player;
    private final Map<Integer, LootRollEntry> displayedEntries = new HashMap<>();
    private List<LootRollEntry> visible = List.of();
    private Inventory inventory;
    private BukkitTask refresh;
    private boolean packed;
    private int page, entriesPerPage;

    public LootMenu(Player player, SharedLootTable sharedLootTable, SharedLootTable.PlayerTable playerTable) {
        this.sharedLootTable = sharedLootTable;
        this.playerTable = playerTable;
        this.player = player;
        List<LootMenu> sessions = playerLoot.computeIfAbsent(player.getUniqueId(), ignored -> new ArrayList<>());
        sessions.add(this);
        nextSessionIndex.put(player.getUniqueId(), sessions.size() - 1);
    }

    public static void shutdown() {
        for (List<LootMenu> sessions : new ArrayList<>(playerLoot.values()))
            for (LootMenu menu : new ArrayList<>(sessions))
                menu.removeMenu();
        playerLoot.clear();
        nextSessionIndex.clear();
    }

    /** Backward-compatible snapshot exposing the most recent active loot menu per player. */
    public static HashMap<UUID, LootMenu> getPlayerLoot() {
        HashMap<UUID, LootMenu> latest = new HashMap<>();
        playerLoot.forEach((playerId, sessions) -> {
            if (!sessions.isEmpty()) latest.put(playerId, sessions.get(sessions.size() - 1));
        });
        return latest;
    }

    public Inventory getInventory() {
        // Participants are registered before any drops are added. Choose the board on first view
        // and keep its size stable if another boss adds drops while this vote is open.
        if (inventory == null) {
            int rows = sharedLootTable.getLoot(player).size() <= COMPACT_ROWS * COLUMNS ? COMPACT_ROWS : FULL_ROWS;
            entriesPerPage = rows * COLUMNS;
            packed = RewardMenuStyle.usePack(player) && CustomModelsConfig.useModels;
            inventory = Bukkit.createInventory(player, (rows + 1) * 9, heading(rows));
        }
        return inventory;
    }

    private String heading(int rows) {
        String title = LootMenuConfig.getTitle();
        String greed = LootMenuConfig.getGreedLabel(), need = LootMenuConfig.getNeedLabel();
        if (!packed) {
            String labels = "   " + greed + "    " + title + "    " + need;
            return ChatColor.DARK_GRAY + ChatColor.stripColor(RewardMenuStyle.width(labels) <= 164 ? labels : title);
        }
        String board = RewardMenuStyle.board(rows == COMPACT_ROWS ? COMPACT_BOARD : FULL_BOARD);
        // The three carved panels have independent widths. Long translations stay on the tooltips.
        return board + label(greed, 32, 34) + label(title, 86, 64) + label(need, 140, 34);
    }

    private static String label(String text, int center, int limit) {
        int width = RewardMenuStyle.width(text);
        if (width > limit) return "";
        int start = center - width / 2;
        // Return to the board origin, accounting for the font's final one-pixel advance.
        return OffsetFontUtil.pixels(start) + text + ChatColor.WHITE + OffsetFontUtil.pixels(-start - width - 1);
    }

    public static void openMenu(Player player) {
        List<LootMenu> sessions = playerLoot.get(player.getUniqueId());
        if (sessions == null || sessions.isEmpty()) {
            player.sendMessage(LootMenuConfig.getNoGroupLootMessage());
            return;
        }
        int index = Math.min(nextSessionIndex.getOrDefault(player.getUniqueId(), sessions.size() - 1), sessions.size() - 1);
        LootMenu lootMenu = sessions.get(index);
        nextSessionIndex.put(player.getUniqueId(), index == 0 ? sessions.size() - 1 : index - 1);
        lootMenu.open();
    }

    private void open() {
        getInventory();
        render(sharedLootTable.getLoot(player));
        if (!isOpen()) player.openInventory(inventory);
        if (isOpen() && refresh == null)
            refresh = Bukkit.getScheduler().runTaskTimer(MetadataHandler.PLUGIN, this::tick, 20L, 20L);
    }

    private boolean isOpen() {
        return inventory != null && player.isOnline() && player.getOpenInventory().getTopInventory().equals(inventory);
    }

    private void tick() {
        if (!isOpen()) {
            stopRefresh();
            return;
        }
        List<LootRollEntry> entries = sharedLootTable.getLoot(player);
        if (!entries.equals(visible)) render(entries);
        else updateClock();
    }

    private void stopRefresh() {
        if (refresh != null) refresh.cancel();
        refresh = null;
    }

    private int pages() {
        return Math.max(1, (visible.size() + entriesPerPage - 1) / entriesPerPage);
    }

    private String pageLabel() {
        return LootMenuConfig.getPageIndicatorTitle().replace("$current", String.valueOf(page + 1))
                .replace("$total", String.valueOf(pages()));
    }

    private void updateClock() {
        int seconds = sharedLootTable.remainingSeconds();
        var clock = ItemStackGenerator.generateItemStack(Material.CLOCK,
                LootMenuConfig.getRollTimer().replace("$seconds", String.valueOf(seconds)),
                List.of(LootMenuConfig.getTitle(), pageLabel(), LootMenuConfig.getVoteHint()));
        clock.setAmount(Math.max(1, seconds));
        inventory.setItem(CLOCK, clock);
    }

    private void render(List<LootRollEntry> entries) {
        visible = entries;
        page = Math.min(page, pages() - 1);
        inventory.clear();
        displayedEntries.clear();
        inventory.setItem(GREED, legend(false));
        inventory.setItem(NEED, legend(true));
        updateClock();
        if (page > 0) inventory.setItem(PREVIOUS,
                ItemStackGenerator.generateItemStack(Material.ARROW, LootMenuConfig.getPreviousPageTitle(), List.of(pageLabel())));
        if (page + 1 < pages()) inventory.setItem(NEXT,
                ItemStackGenerator.generateItemStack(Material.ARROW, LootMenuConfig.getNextPageTitle(), List.of(pageLabel())));
        if (!packed) {
            var divider = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
            RewardMenuStyle.hideFrameTooltip(divider);
            for (int slot = 13; slot < inventory.getSize(); slot += 9) inventory.setItem(slot, divider);
        }
        if (entries.isEmpty()) {
            inventory.setItem(13, ItemStackGenerator.generateItemStack(Material.PAPER, LootMenuConfig.getEmpty()));
            return;
        }
        int first = page * entriesPerPage;
        for (int i = 0; i < entriesPerPage && first + i < entries.size(); i++) {
            LootRollEntry entry = entries.get(first + i);
            int greedSlot = 9 + i / COLUMNS * 9 + i % COLUMNS;
            boolean need = playerTable.needs(entry.id());
            int slot = need ? greedSlot + TRAY_OFFSET : greedSlot;
            inventory.setItem(slot, preview(entry.itemStack(), need));
            displayedEntries.put(slot, entry);
            if (need && packed) {
                // The vacated Greed cell draws a border five slots to the right, with no second button.
                var frame = CustomModelAdder.addCustomModel(new ItemStack(Material.PAPER), "elitemobs:ui/loot_selection");
                RewardMenuStyle.hideFrameTooltip(frame);
                inventory.setItem(greedSlot, frame);
            }
        }
    }

    private ItemStack legend(boolean need) {
        var item = need
                ? ItemStackGenerator.generateItemStack(Material.GOLDEN_HELMET, LootMenuConfig.getNeedListTitle(),
                        List.of(LootMenuConfig.getNeedListLore2(), LootMenuConfig.getNeedListLore3()))
                : ItemStackGenerator.generateItemStack(Material.GOLD_NUGGET, LootMenuConfig.getGreedListTitle(),
                        List.of(LootMenuConfig.getGreedListLore2(), LootMenuConfig.getGreedListLore3()));
        if (need) {
            var meta = item.getItemMeta();
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            item.setItemMeta(meta);
        }
        return packed ? CustomModelAdder.addCustomModel(item, need ? "elitemobs:ui/yellowcrown" : CustomModelsConfig.bagOfCoins) : item;
    }

    private ItemStack preview(ItemStack reward, boolean need) {
        ItemStack copy = reward.clone();
        var meta = copy.getItemMeta();
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        lore.add("");
        lore.add(need ? LootMenuConfig.getNeedLabel() : LootMenuConfig.getGreedLabel());
        lore.add(ChatColor.GRAY + (need ? LootMenuConfig.getNeedListLore1() : LootMenuConfig.getGreedListLore1()));
        meta.setLore(lore);
        copy.setItemMeta(meta);
        return copy;
    }

    private void click(int slot) {
        if (slot == PREVIOUS && page > 0) page--;
        else if (slot == NEXT && page + 1 < pages()) page++;
        else {
            LootRollEntry entry = displayedEntries.get(slot);
            if (entry == null) return;
            playerTable.setNeed(entry, !playerTable.needs(entry.id()));
        }
        render(sharedLootTable.getLoot(player));
    }

    public void removeMenu() {
        stopRefresh();
        if (isOpen()) player.closeInventory();
        List<LootMenu> sessions = playerLoot.get(player.getUniqueId());
        if (sessions == null) return;
        sessions.remove(this);
        if (sessions.isEmpty()) {
            playerLoot.remove(player.getUniqueId());
            nextSessionIndex.remove(player.getUniqueId());
        } else {
            nextSessionIndex.put(player.getUniqueId(), sessions.size() - 1);
        }
    }

    private static LootMenu findOpenMenu(Player player, Inventory inventory) {
        List<LootMenu> sessions = playerLoot.get(player.getUniqueId());
        if (sessions == null) return null;
        for (LootMenu session : sessions)
            if (inventory.equals(session.inventory)) return session;
        return null;
    }

    public static class LootMenuEvents implements Listener {
        @EventHandler(priority = EventPriority.HIGHEST)
        public void onInventoryInteract(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player player)) return;
            LootMenu menu = findOpenMenu(player, event.getView().getTopInventory());
            if (menu == null) return;
            boolean allowed = !event.isCancelled() && (event.getClick() == ClickType.LEFT || event.getClick() == ClickType.RIGHT);
            event.setCancelled(true);
            if (allowed && isTopMenu(event)) menu.click(event.getRawSlot());
        }

        @EventHandler
        public void onDrag(InventoryDragEvent event) {
            if (event.getWhoClicked() instanceof Player player && findOpenMenu(player, event.getView().getTopInventory()) != null)
                event.setCancelled(true);
        }

        @EventHandler
        public void onClose(InventoryCloseEvent event) {
            if (!(event.getPlayer() instanceof Player player)) return;
            LootMenu menu = findOpenMenu(player, event.getInventory());
            if (menu != null) menu.stopRefresh();
        }

        @EventHandler
        public void onPlayerQuit(PlayerQuitEvent event) {
            SharedLootTable.onPlayerQuit(event.getPlayer().getUniqueId());
            playerLoot.remove(event.getPlayer().getUniqueId());
            nextSessionIndex.remove(event.getPlayer().getUniqueId());
        }
    }
}

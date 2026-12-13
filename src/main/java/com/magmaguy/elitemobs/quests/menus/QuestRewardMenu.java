package com.magmaguy.elitemobs.quests.menus;

import com.magmaguy.easyminecraftgoals.thirdparty.BedrockChecker;
import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.CustomModelsConfig;
import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.config.EconomySettingsConfig;
import com.magmaguy.elitemobs.items.customloottable.CommandLootTable;
import com.magmaguy.elitemobs.items.customloottable.CurrencyCustomLootEntry;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.quests.CustomQuest;
import com.magmaguy.elitemobs.quests.Quest;
import com.magmaguy.elitemobs.quests.dialogue.OffsetFontUtil;
import com.magmaguy.elitemobs.quests.objectives.CustomFetchObjective;
import com.magmaguy.elitemobs.quests.rewards.QuestRewardOffer;
import com.magmaguy.elitemobs.quests.rewards.QuestRewardOffer.Reward;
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
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.map.MinecraftFont;

import java.util.*;

import static com.magmaguy.elitemobs.config.menus.premade.QuestRewardMenuConfig.*;

/** Separate read-only reward and choice rows. Selection decorations never touch the actual reward. */
public final class QuestRewardMenu implements InventoryHolder {
    private static final int PAGE_SIZE = 7, CLAIM = 40, PREVIOUS = 37, NEXT = 43;
    private static final String BOARD = "\uDB83\uDEF1\uDB83\uDE0E\uDB83\uDEF5";
    private static final Set<Player> declined = Collections.newSetFromMap(new WeakHashMap<>());
    private final Player player;
    private final CustomQuest quest;
    private final QuestRewardOffer offer;
    private final List<Reward> available, fixed;
    private final Map<Integer, Reward> buttons = new HashMap<>();
    private final boolean packed;
    private final Inventory inventory;
    private int page, fixedPage;
    private boolean submitting;

    private QuestRewardMenu(Player player, CustomQuest quest, QuestRewardOffer offer, List<Reward> available) {
        this.player = player;
        this.quest = quest;
        this.offer = offer;
        this.available = available;
        this.fixed = offer.included(player).stream().filter(r -> !(r.entry() instanceof CommandLootTable)).toList();
        packed = DefaultConfig.useResourcePackModels() && !BedrockChecker.isBedrock(player) && !declined.contains(player);
        inventory = Bukkit.createInventory(this, 45, heading());
        render();
    }

    @Override public Inventory getInventory() { return inventory; }

    private String heading() {
        String header = format(title).replace("$quest", quest.getQuestName());
        if (!packed) return header;
        // The title strip is 168 pixels wide. Long quest names remain available on the claim button.
        int width = width(header);
        if (width > 164) {
            header = format(shortTitle);
            width = width(header);
        }
        return ChatColor.WHITE + BOARD + OffsetFontUtil.pixels(Math.max(3, 86 - width / 2)) + header;
    }

    private static int width(String text) {
        String plain = ChatColor.stripColor(text);
        return MinecraftFont.Font.isValid(plain) ? MinecraftFont.Font.getWidth(plain) : plain.codePointCount(0, plain.length()) * 9;
    }

    private static boolean current(Player player, CustomQuest quest) {
        return player.isOnline() && PlayerData.isInMemory(player) && quest.getPlayerUUID().equals(player.getUniqueId())
                && PlayerData.getQuest(player.getUniqueId(), quest.getQuestID()) == quest && quest.isAccepted()
                && quest.getQuestObjectives().isOver() && !quest.getQuestObjectives().isTurnedIn();
    }

    public static void open(Player player, CustomQuest quest) {
        // The originating inventory or dialog finishes closing at the end of its click.
        Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, () -> {
            if (!current(player, quest) || !CustomFetchObjective.prepareTurnIn(quest.getQuestObjectives(), player, false)) return;
            var offer = quest.getQuestObjectives().getQuestReward().prepareOffer(quest, player);
            var available = offer.options(player);
            offer.reconcile(available);
            if (available.size() < offer.required()) {
                Quest.completeQuest(quest.getQuestID(), player, offer.claim());
                return;
            }
            player.openInventory(new QuestRewardMenu(player, quest, offer, available).inventory);
        });
    }

    private String format(String line) {
        return line.replace("$count", String.valueOf(offer.required()))
                .replace("$selected", String.valueOf(offer.selectedCount()));
    }

    private ItemStack icon(Material fallback, String model, String label, List<String> lore) {
        ItemStack item = ItemStackGenerator.generateItemStack(fallback, label, lore);
        return packed && model != null ? CustomModelAdder.addCustomModel(item, model) : item;
    }

    private ItemStack display(Reward reward, boolean selectable) {
        if (reward.entry() instanceof CurrencyCustomLootEntry currency) {
            ItemStack coins = icon(Material.GOLD_NUGGET, CustomModelsConfig.bagOfCoins,
                    ChatColor.GOLD + String.valueOf(currency.getCurrencyAmount()) + " " + EconomySettingsConfig.getCurrencyName(),
                    List.of(included));
            if (currency.getCurrencyAmount() > 0 && currency.getCurrencyAmount() <= coins.getMaxStackSize())
                coins.setAmount(currency.getCurrencyAmount());
            return coins;
        }
        ItemStack display = reward.item();
        if (reward.entry().getAmount() > 1 && reward.entry().getAmount() <= display.getMaxStackSize())
            display.setAmount(reward.entry().getAmount());
        var meta = display.getItemMeta();
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        lore.add("");
        if (reward.entry().getAmount() > 1)
            lore.add(quantity.replace("$amount", String.valueOf(reward.entry().getAmount())));
        if (!selectable) lore.add(included);
        else if (offer.selected(reward)) {
            lore.add(selected);
            if (available.size() > offer.required()) lore.add(swap);
        } else lore.add(format(choose));
        meta.setLore(lore);
        display.setItemMeta(meta);
        return display;
    }

    private void render() {
        inventory.clear();
        buttons.clear();
        row(fixed, fixedPage, 4, false);
        row(available, page, 22, true);
        if (fixed.isEmpty()) inventory.setItem(4, icon(Material.BOOK, null, quest.getQuestName(), List.of(format(summary))));
        navigation(fixedPage, fixed.size(), 0, 8);
        navigation(page, available.size(), PREVIOUS, NEXT);
        boolean ready = offer.selectedCount() == offer.required();
        inventory.setItem(CLAIM, icon(ready ? Material.LIME_DYE : Material.GRAY_DYE,
                ready ? "elitemobs:ui/checkmark" : "elitemobs:ui/darkgraylock",
                ready ? claim : format(remaining), List.of(quest.getQuestName())));
    }

    private void row(List<Reward> rewards, int index, int center, boolean selectable) {
        int start = index * PAGE_SIZE;
        int size = Math.min(PAGE_SIZE, rewards.size() - start);
        for (int i = 0; i < size; i++) {
            int slot = center + i - size / 2;
            if (size % 2 == 0 && slot >= center) slot++;
            Reward reward = rewards.get(start + i);
            inventory.setItem(slot, display(reward, selectable));
            if (!selectable) continue;
            buttons.put(slot, reward);
            if (offer.selected(reward)) {
                ItemStack marker = icon(Material.LIME_DYE, "elitemobs:ui/quest_selection", selected,
                        available.size() == offer.required() ? List.of() : List.of(swap));
                var meta = marker.getItemMeta();
                if (meta.hasItemModel()) {
                    // The frame renders entirely over the reward above. Leave its source cell inert.
                    meta.setHideTooltip(true);
                    marker.setItemMeta(meta);
                } else {
                    buttons.put(slot + 9, reward);
                }
                inventory.setItem(slot + 9, marker);
            }
        }
    }

    private void navigation(int index, int total, int back, int forward) {
        int pages = (total + PAGE_SIZE - 1) / PAGE_SIZE;
        if (index > 0) inventory.setItem(back, arrow(previous, index, pages));
        if (index + 1 < pages) inventory.setItem(forward, arrow(next, index + 2, pages));
    }

    private ItemStack arrow(String label, int target, int pages) {
        return icon(Material.ARROW, null, label.replace("$pages", String.valueOf(pages))
                .replace("$page", String.valueOf(target)), List.of());
    }

    private void click(int slot) {
        if (submitting || slot < 0 || slot >= inventory.getSize() || inventory.getItem(slot) == null) return;
        if (slot == CLAIM) {
            if (offer.selectedCount() != offer.required()) return;
            submitting = true;
            Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, () -> {
                if (player.getOpenInventory().getTopInventory() != inventory) return;
                player.closeInventory();
                if (!current(player, quest)) return;
                if (!available.equals(offer.options(player))) {
                    player.sendMessage(changed);
                    open(player, quest);
                    return;
                }
                Quest.completeQuest(quest.getQuestID(), player, offer.claim());
            });
            return;
        }
        if (slot == PREVIOUS) page--;
        else if (slot == NEXT) page++;
        else if (slot == 0) fixedPage--;
        else if (slot == 8) fixedPage++;
        else if (buttons.containsKey(slot) && available.size() > offer.required()) offer.toggle(buttons.get(slot));
        else return;
        render();
    }

    public static final class Events implements Listener {
        @EventHandler(priority = EventPriority.HIGHEST)
        public void onClick(InventoryClickEvent event) {
            if (!(event.getView().getTopInventory().getHolder() instanceof QuestRewardMenu menu)) return;
            boolean allowed = !event.isCancelled() && event.getWhoClicked() == menu.player && event.getClick() == ClickType.LEFT;
            event.setCancelled(true);
            if (allowed) menu.click(event.getRawSlot());
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void onDrag(InventoryDragEvent event) {
            if (event.getView().getTopInventory().getHolder() instanceof QuestRewardMenu) event.setCancelled(true);
        }

        @EventHandler
        public void onPack(PlayerResourcePackStatusEvent event) {
            switch (event.getStatus()) {
                case SUCCESSFULLY_LOADED -> declined.remove(event.getPlayer());
                case DECLINED, FAILED_DOWNLOAD -> declined.add(event.getPlayer());
                default -> { }
            }
        }
    }
}

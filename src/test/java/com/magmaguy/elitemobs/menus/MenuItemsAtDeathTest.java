package com.magmaguy.elitemobs.menus;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.config.EconomySettingsConfig;
import com.magmaguy.elitemobs.config.menus.premade.EliteScrollMenuConfig;
import com.magmaguy.elitemobs.config.menus.premade.ItemEnchantmentMenuConfig;
import com.magmaguy.elitemobs.config.menus.premade.RepairMenuConfig;
import com.magmaguy.elitemobs.config.menus.premade.SellMenuConfig;
import com.magmaguy.elitemobs.config.menus.premade.UnbinderMenuConfig;
import com.magmaguy.elitemobs.economy.EconomyHandler;
import org.bukkit.Material;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.RETURNS_DEFAULTS;
import static org.mockito.Mockito.mockStatic;

/** Items in an open menu exist exactly once after its player died, however the death ends. */
class MenuItemsAtDeathTest {
    private enum Menu {
        SELL(player -> new SellMenu().constructSellMenu(player), SellMenuConfig.class, "storeSlots"),
        REPAIR(player -> new RepairMenu().constructRepairMenu(player), RepairMenuConfig.class, "eliteItemInputSlot"),
        UNBIND(player -> new UnbindMenu().constructUnbinderMenu(player), UnbinderMenuConfig.class, "eliteItemInputSlot", "eliteUnbindInputSlot"),
        SCROLL(EliteScrollMenu::new, EliteScrollMenuConfig.class, "eliteScrollItemSlot", "nonEliteItemSlot"),
        ENCHANT(ItemEnchantmentMenu::new, ItemEnchantmentMenuConfig.class, "itemSlot", "enchantedBookSlot", "luckyTicketSlot");

        private final Consumer<Player> open;
        private final Class<?> config;
        private final String[] inputs;

        Menu(Consumer<Player> open, Class<?> config, String... inputs) {
            this.open = open;
            this.config = config;
            this.inputs = inputs;
        }
    }

    private final Map<Field, Object> previous = new HashMap<>();
    private final List<MockedStatic<?>> mocks = new ArrayList<>();
    private ServerMock server;
    private PlayerMock player;
    private int inMenu;

    @BeforeEach
    void open() throws ReflectiveOperationException {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        player = server.addPlayer();
        for (Class<?> type : List.of(DefaultConfig.class, EconomyHandler.class, EconomySettingsConfig.class))
            mocks.add(mockStatic(type, call -> call.getMethod().getReturnType() == String.class ? "text" : RETURNS_DEFAULTS.answer(call)));
        for (Menu menu : Menu.values()) fill(menu.config);
        for (Listener listener : List.of(new SellMenu(), new RepairMenu.RepairMenuEvents(), new UnbindMenu.UnbinderMenuEvents(),
                new EliteScrollMenu.EliteScrollMenuEvents(), new ItemEnchantmentMenu.ItemEnchantMenuEvents(), new EliteMenu.DeathEvents()))
            server.getPluginManager().registerEvents(listener, MetadataHandler.PLUGIN);
    }

    @AfterEach
    void close() throws ReflectiveOperationException {
        player.closeInventory();
        for (MockedStatic<?> mock : mocks) mock.close();
        for (Map.Entry<Field, Object> field : previous.entrySet()) field.getKey().set(null, field.getValue());
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    /** Every setting gets a value of its own, so each slot of a menu is another one. */
    private void fill(Class<?> config) throws ReflectiveOperationException {
        ItemStack button = new ItemStack(Material.STONE);
        var meta = button.getItemMeta();
        meta.setLore(List.of("text"));
        button.setItemMeta(meta);
        int slot = 0;
        for (Field field : config.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || Modifier.isFinal(field.getModifiers())) continue;
            field.setAccessible(true);
            previous.putIfAbsent(field, field.get(null));
            if (field.getType() == int.class) field.set(null, slot++);
            else if (field.getType() == String.class) field.set(null, "text");
            else if (field.getType() == ItemStack.class) field.set(null, button.clone());
            else if (field.getType() == List.class) field.set(null, List.of(20, 21, 22));
        }
    }

    @ParameterizedTest
    @EnumSource(Menu.class)
    void itemsDropWithTheInventory(Menu menu) throws ReflectiveOperationException {
        put(menu);
        assertEquals(inMenu, die(false).size());
    }

    @ParameterizedTest
    @EnumSource(Menu.class)
    void aKeptInventoryGetsThemBack(Menu menu) throws ReflectiveOperationException {
        put(menu);
        assertEquals(0, die(true).size());
        assertEquals(inMenu, carried());
    }

    /** EliteMobs' own worlds do this at the lowest priority, other plugins later. */
    @ParameterizedTest
    @EnumSource(Menu.class)
    void anInventoryKeptByAnotherPluginGetsThemBack(Menu menu) throws ReflectiveOperationException {
        for (EventPriority priority : List.of(EventPriority.LOWEST, EventPriority.HIGHEST)) {
            player.getInventory().clear();
            put(menu);
            Listener other = listen(priority, event -> {
                event.setKeepInventory(true);
                event.getDrops().clear();
            });
            assertEquals(0, die(false).size(), priority.name());
            assertEquals(inMenu, carried(), priority.name());
            org.bukkit.event.HandlerList.unregisterAll(other);
        }
    }

    @ParameterizedTest
    @EnumSource(Menu.class)
    void anInventoryLostToAnotherPluginDropsThem(Menu menu) throws ReflectiveOperationException {
        put(menu);
        listen(EventPriority.NORMAL, event -> event.setKeepInventory(false));
        assertEquals(inMenu, die(true).size());
        assertEquals(0, carried());
    }

    /** ResurrectionChest and most grave plugins take the drops at a high priority. Ours join later and fall beside them. */
    @ParameterizedTest
    @EnumSource(Menu.class)
    void theyFallBesideAGrave(Menu menu) throws ReflectiveOperationException {
        put(menu);
        List<ItemStack> grave = new ArrayList<>();
        listen(EventPriority.HIGHEST, event -> {
            grave.addAll(event.getDrops());
            event.getDrops().clear();
        });
        assertEquals(inMenu, die(false).size());
        assertEquals(0, grave.size());
        assertEquals(0, carried());
    }

    /** AngelChest can do this: it stores what drops, clears it, and keeps the inventory. */
    @ParameterizedTest
    @EnumSource(Menu.class)
    void aGraveThatKeepsTheInventoryDoublesNothing(Menu menu) throws ReflectiveOperationException {
        put(menu);
        List<ItemStack> grave = new ArrayList<>();
        listen(EventPriority.HIGHEST, event -> {
            grave.addAll(event.getDrops());
            event.getDrops().clear();
            event.setKeepInventory(true);
        });
        assertEquals(0, die(false).size());
        assertEquals(inMenu, grave.size() + carried());
    }

    /** The menu returns the items while it closes, so nothing is left for the end of the event. */
    @ParameterizedTest
    @EnumSource(Menu.class)
    void aMenuClosedByAnotherPluginLosesNothing(Menu menu) throws ReflectiveOperationException {
        for (boolean prevented : new boolean[]{false, true}) {
            player.getInventory().clear();
            put(menu);
            Listener other = listen(EventPriority.HIGHEST, event -> {
                if (prevented) ((Cancellable) (Event) event).setCancelled(true);
                else event.setKeepInventory(true);
                event.getEntity().closeInventory();
            });
            assertEquals(0, die(false).size(), prevented ? "prevented" : "kept");
            assertEquals(inMenu, carried(), prevented ? "prevented" : "kept");
            org.bukkit.event.HandlerList.unregisterAll(other);
        }
    }

    /** Only Paper lets a plugin do this. The menu stays open there, with everything in it. */
    @ParameterizedTest
    @EnumSource(Menu.class)
    void aPreventedDeathLeavesTheMenuAsItWas(Menu menu) throws ReflectiveOperationException {
        Inventory open = put(menu);
        ItemStack[] before = open.getContents();
        listen(EventPriority.NORMAL, event -> ((Cancellable) (Event) event).setCancelled(true));
        assertEquals(0, die(false).size());
        assertSame(open, player.getOpenInventory().getTopInventory());
        assertEquals(Arrays.asList(before), Arrays.asList(open.getContents()));
        player.closeInventory();
        assertEquals(inMenu, carried());
    }

    /** Opens the menu and lays one item into each of its input slots. */
    private Inventory put(Menu menu) throws ReflectiveOperationException {
        menu.open.accept(player);
        Inventory inventory = player.getOpenInventory().getTopInventory();
        inMenu = 0;
        for (String input : menu.inputs) {
            Field field = menu.config.getDeclaredField(input);
            field.setAccessible(true);
            for (Object slot : field.get(null) instanceof List<?> slots ? slots : List.of(field.get(null)))
                inventory.setItem((int) slot, new ItemStack(List.of(Material.DIAMOND_SWORD, Material.PAPER, Material.EMERALD).get(inMenu++)));
        }
        return inventory;
    }

    /** What Spigot and Paper do: collect the drops, fire the event, drop, close the menu, empty the inventory. */
    private List<ItemStack> die(boolean keepInventory) {
        List<ItemStack> drops = new ArrayList<>();
        var event = new PlayerDeathEvent(player, DamageSource.builder(DamageType.GENERIC).build(), drops, 0, "died");
        event.setKeepInventory(keepInventory);
        server.getPluginManager().callEvent(event);
        if ((Event) event instanceof Cancellable death && death.isCancelled()) return List.copyOf(event.getDrops());
        List<ItemStack> dropped = List.copyOf(event.getDrops());
        player.closeInventory();
        if (!event.getKeepInventory()) player.getInventory().clear();
        return dropped;
    }

    private Listener listen(EventPriority priority, Consumer<PlayerDeathEvent> action) {
        Listener listener = new Listener() {
        };
        server.getPluginManager().registerEvent(PlayerDeathEvent.class, listener, priority,
                (ignored, event) -> action.accept((PlayerDeathEvent) event), MetadataHandler.PLUGIN);
        return listener;
    }

    private int carried() {
        int count = 0;
        for (ItemStack item : player.getInventory().getContents()) if (item != null) count += item.getAmount();
        return count;
    }
}

package fun.kuzeyarcade.fracturepaper;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;
import java.util.function.Consumer;

/** A chest menu with click actions. Players can never take items out of it. */
public final class Gui implements InventoryHolder {
    public record Click(Player p, ClickType type, int slot) {
        public boolean right() { return type.isRightClick(); }
        public boolean shift() { return type.isShiftClick(); }
    }

    private final Inventory inv;
    private final Map<Integer, Consumer<Click>> actions = new HashMap<>();
    public Runnable onClose;
    /** Lets the player put items in these slots (used by the auction sell box). */
    public final Set<Integer> open = new HashSet<>();

    public Gui(int rows, String title) { inv = Bukkit.createInventory(this, rows * 9, T.c(title)); }

    @Override public Inventory getInventory() { return inv; }
    public int size() { return inv.getSize(); }

    public Gui set(int slot, ItemStack icon, Consumer<Click> act) {
        inv.setItem(slot, icon);
        if (act == null) actions.remove(slot); else actions.put(slot, act);
        return this;
    }
    public Gui set(int slot, ItemStack icon) { return set(slot, icon, null); }

    public Gui fill(Material glass) {
        ItemStack g = icon(glass, " ");
        for (int i = 0; i < inv.getSize(); i++) if (inv.getItem(i) == null) inv.setItem(i, g);
        return this;
    }

    public Gui border(Material glass) {
        ItemStack g = icon(glass, " ");
        int rows = inv.getSize() / 9;
        for (int i = 0; i < inv.getSize(); i++) {
            int r = i / 9, c = i % 9;
            if ((r == 0 || r == rows - 1 || c == 0 || c == 8) && inv.getItem(i) == null) inv.setItem(i, g);
        }
        return this;
    }

    public void show(Player p) { p.openInventory(inv); }

    // ------------------------------------------------------------ icons

    public static ItemStack icon(Material m, String name, String... lore) { return icon(m, 1, name, Arrays.asList(lore)); }

    public static ItemStack icon(Material m, int count, String name, List<String> lore) {
        ItemStack s = new ItemStack(m == null || m.isAir() ? Material.BARRIER : m, Math.max(1, Math.min(99, count)));
        ItemMeta meta = s.getItemMeta();
        meta.displayName(T.i(name));
        List<net.kyori.adventure.text.Component> l = new ArrayList<>();
        for (String line : lore) for (String part : line.split("\n")) l.add(T.i("<gray>" + part));
        meta.lore(l);
        meta.addItemFlags(ItemFlag.values());
        s.setItemMeta(meta);
        return s;
    }

    public static ItemStack glow(ItemStack s) {
        ItemMeta m = s.getItemMeta();
        m.setEnchantmentGlintOverride(true);
        s.setItemMeta(m);
        return s;
    }

    /** Wrap a long text into lore lines of about 34 characters. */
    public static List<String> wrap(String text) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String w : text.split(" ")) {
            if (line.length() + w.length() > 34 && line.length() > 0) { out.add(line.toString()); line.setLength(0); }
            if (line.length() > 0) line.append(' ');
            line.append(w);
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    public static String[] lore(String text, String... more) {
        List<String> l = new ArrayList<>(wrap(text));
        l.addAll(Arrays.asList(more));
        return l.toArray(new String[0]);
    }

    // ------------------------------------------------------------ events

    public static final class Events implements Listener {
        @EventHandler(ignoreCancelled = false)
        public void click(InventoryClickEvent e) {
            if (!(e.getView().getTopInventory().getHolder() instanceof Gui g)) return;
            int raw = e.getRawSlot();
            boolean inTop = raw >= 0 && raw < g.size();
            if (inTop && g.open.contains(raw)) return;
            if (!inTop && !e.isShiftClick() && e.getClick() != ClickType.DOUBLE_CLICK) return; // own inventory is fine
            e.setCancelled(true);
            if (!inTop) return;
            Consumer<Click> a = g.actions.get(raw);
            if (a != null && e.getWhoClicked() instanceof Player p) {
                T.sound(p, org.bukkit.Sound.UI_BUTTON_CLICK, 0.4f, 1.2f);
                try { a.accept(new Click(p, e.getClick(), raw)); }
                catch (Exception ex) { FracturePlugin.get().getLogger().warning("Menu error: " + ex); T.bad(p, "Something went wrong."); }
            }
        }

        @EventHandler
        public void drag(InventoryDragEvent e) {
            if (!(e.getView().getTopInventory().getHolder() instanceof Gui g)) return;
            for (int s : e.getRawSlots()) if (s < g.size() && !g.open.contains(s)) { e.setCancelled(true); return; }
        }

        @EventHandler
        public void close(InventoryCloseEvent e) {
            if (e.getInventory().getHolder() instanceof Gui g && g.onClose != null) g.onClose.run();
        }
    }
}

package fun.kuzeyarcade.fracturepaper;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

/** Auction house: list items for coins. Sellers are paid even while offline. */
public final class Auction {
    private Auction() {}
    static final long LIFE = 3L * 24 * 3600_000;

    public static class Listing {
        public int id;
        public String seller = "", sellerName = "", item = "";
        public long price, time;
    }

    public static boolean sellable(ItemStack s) {
        String id = Items.id(s);
        if (id == null) return true;
        return !id.startsWith("gem_") && Legendary.Weapon.parse(id) == null;
    }

    public static String sell(Player p, long price) {
        if (!Plugins.on(Plugins.Plugin.AUCTION_HOUSE)) return "The auction house is off.";
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) return "Hold the item you want to sell.";
        if (!sellable(hand)) return "Legendary weapons and gems can't be sold.";
        if (price < 1 || price > 10_000_000) return "Price must be 1 to 10,000,000.";
        String id = p.getUniqueId().toString();
        long mine = Store.I.auctions.stream().filter(l -> l.seller.equals(id)).count();
        if (mine >= Cfg.auctionMax) return "You can list up to " + Cfg.auctionMax + " items at once.";
        Listing l = new Listing();
        l.id = ++Store.I.auctionSeq;
        l.seller = id; l.sellerName = p.getName(); l.item = Store.enc(hand.clone()); l.price = price; l.time = System.currentTimeMillis();
        Store.I.auctions.add(l);
        p.getInventory().setItemInMainHand(null);
        T.good(p, "Listed " + T.pretty(hand.getType().name()) + " x" + hand.getAmount() + " for " + price + " " + T.COIN + ". " + Cfg.auctionTax + "% tax when it sells.");
        Economy.unlock(p, "merchant");
        Store.save();
        return null;
    }

    public static String buy(Player p, int id) {
        Listing l = find(id);
        if (l == null) return "That item was already sold.";
        if (l.seller.equals(p.getUniqueId().toString())) return cancel(p, id);
        if (!Economy.pay(p, l.price)) return "You need " + l.price + " " + T.COIN + " (you have " + Economy.coins(p) + ").";
        Store.I.auctions.remove(l);
        ItemStack it = Store.dec(l.item);
        Items.give(p, it);
        long earn = l.price - l.price * Cfg.auctionTax / 100;
        Player s = Bukkit.getPlayer(UUID.fromString(l.seller));
        if (s != null) { Economy.add(s, earn, "auction sale"); T.toast(s, "<gold>⚖ Sold!", p.getName() + " bought your " + T.pretty(it.getType().name()) + " for " + l.price + " " + T.COIN + "."); }
        else Store.I.profile(UUID.fromString(l.seller)).coins += earn;
        T.good(p, "Bought " + T.pretty(it.getType().name()) + " x" + it.getAmount() + " from " + l.sellerName + ".");
        T.sound(p, Sound.ENTITY_VILLAGER_YES, 0.8f, 1.2f);
        Store.save();
        return null;
    }

    public static String cancel(Player p, int id) {
        Listing l = find(id);
        if (l == null) return "No such listing.";
        if (!l.seller.equals(p.getUniqueId().toString()) && !p.isOp()) return "That isn't your listing.";
        Store.I.auctions.remove(l);
        Items.give(p, Store.dec(l.item));
        T.msg(p, "Listing taken back.");
        return null;
    }

    static Listing find(int id) { for (Listing l : Store.I.auctions) if (l.id == id) return l; return null; }

    /** Old listings go back to their sellers' mail. */
    public static void expire() {
        long now = System.currentTimeMillis();
        for (Iterator<Listing> it = Store.I.auctions.iterator(); it.hasNext(); ) {
            Listing l = it.next();
            if (now - l.time < LIFE) continue;
            it.remove();
            Player s = Bukkit.getPlayer(UUID.fromString(l.seller));
            if (s != null) { Items.give(s, Store.dec(l.item)); T.msg(s, "Your auction listing expired and came back to you."); }
            else Store.I.profile(UUID.fromString(l.seller)).mail.add(l.item);
        }
    }

    public static void deliverMail(Player p) {
        Profile pr = Store.I.profile(p);
        if (pr.mail.isEmpty()) return;
        for (String s : pr.mail) Items.give(p, Store.dec(s));
        T.msg(p, pr.mail.size() + " expired auction item(s) came back to you.");
        pr.mail.clear();
    }

    // ------------------------------------------------------------ menu

    public static void open(Player p, int page, boolean mine) {
        if (!Plugins.on(Plugins.Plugin.AUCTION_HOUSE)) { T.bad(p, "The auction house is off."); return; }
        String me = p.getUniqueId().toString();
        List<Listing> list = new ArrayList<>(Store.I.auctions);
        if (mine) list.removeIf(l -> !l.seller.equals(me));
        list.sort(Comparator.comparingLong((Listing l) -> l.time).reversed());
        int pages = Math.max(1, (list.size() + 44) / 45);
        page = Math.max(0, Math.min(page, pages - 1));
        Gui g = new Gui(6, "<dark_gray>⚖ Auction House" + (mine ? " · Mine" : "") + " (" + (page + 1) + "/" + pages + ")");
        for (int i = 0; i < 45 && page * 45 + i < list.size(); i++) {
            Listing l = list.get(page * 45 + i);
            ItemStack shown = Store.dec(l.item);
            if (shown.getType().isAir()) continue;
            ItemMeta m = shown.getItemMeta();
            List<net.kyori.adventure.text.Component> lore = m.hasLore() ? new ArrayList<>(m.lore()) : new ArrayList<>();
            lore.add(T.i("<dark_gray>────────"));
            lore.add(T.i("<gold>Price: " + l.price + " " + T.COIN));
            lore.add(T.i("<gray>Seller: " + l.sellerName));
            lore.add(T.i("<gray>Ends in " + T.time(Math.max(0, l.time + LIFE - System.currentTimeMillis()))));
            lore.add(T.i(l.seller.equals(me) ? "<red>Click to take it back" : "<green>Click to buy"));
            m.lore(lore);
            shown.setItemMeta(m);
            final int id = l.id, pg = page;
            g.set(i, shown, c -> { String err = buy(c.p(), id); if (err != null) T.bad(c.p(), err); open(c.p(), pg, mine); });
        }
        final int pg = page;
        if (page > 0) g.set(45, Gui.icon(Material.ARROW, "<yellow>← Previous"), c -> open(c.p(), pg - 1, mine));
        g.set(47, Gui.icon(Material.EMERALD, "<green>How to sell", "Hold an item and type", "<white>/ah sell <price>", "Max " + Cfg.auctionMax + " listings, " + Cfg.auctionTax + "% tax.", "Listings end after 3 days."));
        g.set(48, Gui.icon(mine ? Material.CHEST : Material.ENDER_CHEST, mine ? "<yellow>All listings" : "<yellow>My listings"), c -> open(c.p(), 0, !mine));
        g.set(49, Gui.icon(Material.SUNFLOWER, "<gold>Your coins: " + Economy.coins(p) + " " + T.COIN));
        g.set(50, Gui.icon(Material.OAK_DOOR, "<gray>Back to menu"), c -> Menu.main(c.p()));
        if (page < pages - 1) g.set(53, Gui.icon(Material.ARROW, "<yellow>Next →"), c -> open(c.p(), pg + 1, mine));
        g.fill(Material.BLACK_STAINED_GLASS_PANE);
        g.show(p);
    }
}

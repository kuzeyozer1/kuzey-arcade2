package fun.kuzeyarcade.fracture.smp;

import com.google.gson.JsonParser;
import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;

import java.util.*;

/** Auction House: sell the item in your hand for coins; buyers pay even while you're offline. */
public final class Auction {
    private Auction() {}

    public static class Listing {
        public long id;
        public String seller = "", sellerName = "", item = "";
        public long price;
        public long time;
    }

    public static final long MAX_AGE = 3L * 24 * 3600_000; // listings run for 3 days

    static ItemStack stack(Listing l) {
        try { return Kits.dec(JsonParser.parseString(l.item)); } catch (Exception e) { return ItemStack.EMPTY; }
    }

    static Listing find(long id) {
        for (Listing l : Data.I.auctions) if (l.id == id) return l;
        return null;
    }

    public static String sell(ServerPlayerEntity p, long price) {
        String off = Plugins.off(Plugins.Plugin.AUCTION_HOUSE); if (off != null) return off;
        if (!Config.I.coinsEnabled) return "Coins are turned off.";
        if (price < 1 || price > 10_000_000) return "Pick a price between 1 and 10,000,000.";
        ItemStack s = p.getMainHandStack();
        if (s.isEmpty()) return "Hold the item you want to sell.";
        if (Rules.isBanned(s)) return "That item is banned here.";
        if (s.getItem() instanceof fun.kuzeyarcade.fracture.item.LegendaryItem) return "Legendary weapons can't be sold. Someone has to take it from you.";
        if (s.getItem() instanceof fun.kuzeyarcade.fracture.item.PowerItem pi && pi.kind == fun.kuzeyarcade.fracture.item.PowerItem.Kind.GEM) return "Gems are bound to you.";
        int mine = 0;
        for (Listing l : Data.I.auctions) if (l.seller.equals(p.getUuidAsString())) mine++;
        if (mine >= Config.I.auctionMaxListings) return "You can only have " + Config.I.auctionMaxListings + " listings at once.";
        Listing l = new Listing();
        l.id = ++Data.I.auctionSeq;
        l.seller = p.getUuidAsString(); l.sellerName = p.getName().getString();
        l.item = Kits.enc(s.copy()).toString();
        l.price = price; l.time = System.currentTimeMillis();
        p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
        Data.I.auctions.add(l);
        Msg.toast(p, "⚖ Listed #" + l.id, s.getCount() + "x " + s.getName().getString() + " for " + price + " " + Economy.COIN, Registries.ITEM.getId(s.getItem()).toString());
        Msg.sound(p, SoundEvents.ENTITY_VILLAGER_TRADE, 0.8f, 1.1f);
        Economy.unlock(p, "merchant");
        return null;
    }

    public static String buy(ServerPlayerEntity p, long id) {
        String off = Plugins.off(Plugins.Plugin.AUCTION_HOUSE); if (off != null) return off;
        Listing l = find(id);
        if (l == null) return "That listing is gone.";
        if (l.seller.equals(p.getUuidAsString())) return "That's your own listing. Use cancel to take it back.";
        if (!Economy.spend(p, l.price)) return "You need " + l.price + " " + Economy.COIN + ".";
        ItemStack s = stack(l);
        Data.I.auctions.remove(l);
        Economy.give(p, s);
        long tax = l.price * Math.max(0, Math.min(50, Config.I.auctionTaxPercent)) / 100;
        long pay = l.price - tax;
        MinecraftServer server = p.getEntityWorld().getServer();
        ServerPlayerEntity seller = server.getPlayerManager().getPlayer(UUID.fromString(l.seller));
        if (seller != null) {
            Economy.add(seller, pay, "sold " + s.getName().getString() + " to " + p.getName().getString());
            Msg.toast(seller, "⚖ Sold!", p.getName().getString() + " bought " + s.getName().getString() + " (+" + pay + " " + Economy.COIN + ")", "minecraft:emerald");
        } else {
            Profile sp = Data.I.profiles.get(l.seller);
            if (sp != null) { sp.coins += pay; sp.coinsEarned += pay; }
        }
        Msg.toast(p, "⚖ Bought", s.getCount() + "x " + s.getName().getString() + " for " + l.price + " " + Economy.COIN, Registries.ITEM.getId(s.getItem()).toString());
        Msg.sound(p, SoundEvents.ENTITY_VILLAGER_YES, 0.8f, 1.2f);
        return null;
    }

    public static String cancel(ServerPlayerEntity p, long id) {
        Listing l = find(id);
        if (l == null) return "That listing is gone.";
        if (!l.seller.equals(p.getUuidAsString()) && !Msg.isOp(p)) return "That isn't your listing.";
        Data.I.auctions.remove(l);
        Economy.give(p, stack(l));
        return null;
    }

    /** Old listings go back to their owner (as soon as they're online). */
    public static void tick(MinecraftServer server) {
        if (server.getTicks() % 200 != 0) return;
        long now = System.currentTimeMillis();
        for (Iterator<Listing> it = Data.I.auctions.iterator(); it.hasNext(); ) {
            Listing l = it.next();
            if (now - l.time < MAX_AGE) continue;
            ServerPlayerEntity o = server.getPlayerManager().getPlayer(UUID.fromString(l.seller));
            if (o == null) continue;
            it.remove();
            Economy.give(o, stack(l));
            Msg.toast(o, "⚖ Listing expired", "Nobody bought it, so it's back in your inventory.", "minecraft:clock");
        }
    }

    public static List<Map<String, Object>> describe(ServerPlayerEntity p) {
        List<Map<String, Object>> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        List<Listing> sorted = new ArrayList<>(Data.I.auctions);
        sorted.sort((a, b) -> Long.compare(b.time, a.time));
        for (Listing l : sorted) {
            if (out.size() >= 60) break;
            ItemStack s = stack(l);
            if (s.isEmpty()) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.id);
            m.put("item", Registries.ITEM.getId(s.getItem()).toString());
            m.put("name", s.getName().getString());
            m.put("n", s.getCount());
            m.put("glint", s.hasGlint());
            m.put("price", l.price);
            m.put("seller", l.sellerName);
            m.put("mine", l.seller.equals(p.getUuidAsString()));
            m.put("left", Math.max(0, MAX_AGE - (now - l.time)));
            List<String> ench = new ArrayList<>();
            for (var e : s.getEnchantments().getEnchantmentEntries())
                ench.add(net.minecraft.enchantment.Enchantment.getName(e.getKey(), e.getIntValue()).getString());
            m.put("ench", ench);
            out.add(m);
        }
        return out;
    }
}

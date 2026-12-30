package fun.kuzeyarcade.fracture.bot;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.Potions;
import net.minecraft.registry.Registries;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * The "inventory" a bot fights with, besides what it wears and holds: rockets, wind charges,
 * pearls, cobwebs, a water bucket, potions, and the spare elytra, mace, axe, trident or shield
 * its kit came with. The playstyles in {@link BotTactics} use up these items.
 */
public final class BotBag {
    public ItemStack elytra = ItemStack.EMPTY, mace = ItemStack.EMPTY, axe = ItemStack.EMPTY, trident = ItemStack.EMPTY, shield = ItemStack.EMPTY;
    public int rockets, wind, pearls, webs;
    public boolean water, riptide;
    /** Splash potions: heals for the bot, buffs for the bot, and bad ones to throw at enemies. */
    public final Deque<ItemStack> heals = new ArrayDeque<>(), buffs = new ArrayDeque<>(), harms = new ArrayDeque<>();
    /** Sword bots W-tap when the style asks for it (or on Hard and Insane). */
    public boolean combo;

    static final int CAP = 64, POT_CAP = 12;

    public boolean empty() {
        return elytra.isEmpty() && mace.isEmpty() && axe.isEmpty() && trident.isEmpty() && shield.isEmpty() && rockets == 0 && wind == 0
            && pearls == 0 && webs == 0 && !water && heals.isEmpty() && buffs.isEmpty() && harms.isEmpty() && !combo;
    }

    /** Counts one kit item into the bag. */
    public void add(ItemStack st) {
        if (st == null || st.isEmpty()) return;
        String id = Registries.ITEM.getId(st.getItem()).getPath();
        int n = st.getCount();
        if (st.isOf(Items.ELYTRA)) { if (elytra.isEmpty()) elytra = st.copyWithCount(1); }
        else if (st.isOf(Items.MACE)) { if (mace.isEmpty()) mace = st.copyWithCount(1); }
        else if (id.endsWith("_axe")) { if (axe.isEmpty()) axe = st.copyWithCount(1); }
        else if (st.isOf(Items.TRIDENT)) {
            boolean rip = false;
            for (var e : st.getEnchantments().getEnchantments()) if (e.matchesKey(Enchantments.RIPTIDE)) rip = true;
            if (trident.isEmpty() || (rip && !riptide)) { trident = st.copyWithCount(1); riptide = rip; }
        }
        else if (st.isOf(Items.SHIELD)) { if (shield.isEmpty()) shield = st.copyWithCount(1); }
        else if (st.isOf(Items.FIREWORK_ROCKET)) rockets = Math.min(CAP, rockets + n);
        else if (st.isOf(Items.WIND_CHARGE)) wind = Math.min(CAP, wind + n);
        else if (st.isOf(Items.ENDER_PEARL)) pearls = Math.min(16, pearls + n);
        else if (st.isOf(Items.COBWEB)) webs = Math.min(CAP, webs + n);
        else if (st.isOf(Items.WATER_BUCKET)) water = true;
        else if (st.isOf(Items.SPLASH_POTION) || st.isOf(Items.LINGERING_POTION) || st.isOf(Items.POTION)) addPotion(st, n);
    }

    void addPotion(ItemStack st, int n) {
        PotionContentsComponent pc = st.get(DataComponentTypes.POTION_CONTENTS);
        if (pc == null) return;
        boolean heal = false, harm = false, any = false;
        for (StatusEffectInstance e : pc.getEffects()) {
            any = true;
            if (e.getEffectType().equals(StatusEffects.INSTANT_HEALTH)) heal = true;
            else if (e.getEffectType().value().getCategory() == StatusEffectCategory.HARMFUL) harm = true;
        }
        if (!any) return;
        Deque<ItemStack> q = heal ? heals : harm ? harms : buffs;
        // a drinkable potion is "splashed" on the bot itself, so it works the same way
        ItemStack one = st.isOf(Items.POTION) ? st.copyComponentsToNewStack(Items.SPLASH_POTION, 1) : st.copyWithCount(1);
        if (harm && st.isOf(Items.POTION)) return; // nobody drinks poison
        for (int i = 0; i < n && q.size() < POT_CAP; i++) q.add(one.copy());
    }

    /** Hands the bot the items a playstyle needs. */
    public void giveFor(BotStyle s) {
        switch (s) {
            case ELYTRA_MACE -> { give(new ItemStack(Items.ELYTRA)); give(new ItemStack(Items.MACE)); rockets = Math.max(rockets, 24); }
            case WIND_GLIDER -> { give(new ItemStack(Items.ELYTRA)); give(new ItemStack(Items.MACE)); wind = Math.max(wind, 16); }
            case WIND_BULLY -> wind = Math.max(wind, 32);
            case SHIELD -> give(new ItemStack(Items.SHIELD));
            case SHIELD_BREAKER -> give(new ItemStack(Items.DIAMOND_AXE));
            case COMBO -> combo = true;
            case TRIDENT -> give(new ItemStack(Items.TRIDENT));
            case POTIONS -> {
                for (int i = 0; i < 4; i++) heals.add(PotionContentsComponent.createStack(Items.SPLASH_POTION, Potions.STRONG_HEALING));
                buffs.add(PotionContentsComponent.createStack(Items.SPLASH_POTION, Potions.STRONG_STRENGTH));
                buffs.add(PotionContentsComponent.createStack(Items.SPLASH_POTION, Potions.STRONG_SWIFTNESS));
                harms.add(PotionContentsComponent.createStack(Items.SPLASH_POTION, Potions.STRONG_HARMING));
                harms.add(PotionContentsComponent.createStack(Items.SPLASH_POTION, Potions.SLOWNESS));
            }
            case COBWEB -> webs = Math.max(webs, 16);
            case WATER_CLUTCH -> water = true;
            case PEARL_ESCAPE -> {
                pearls = Math.max(pearls, 8);
                // a pearl away only helps if the bot can heal once it is safe
                while (heals.size() < 3) heals.add(PotionContentsComponent.createStack(Items.SPLASH_POTION, Potions.STRONG_HEALING));
            }
            case EVERYTHING -> { for (BotStyle o : BotStyle.values()) if (o != BotStyle.EVERYTHING && o != BotStyle.AUTO && o != BotStyle.WIND_GLIDER) giveFor(o); wind = Math.max(wind, 16); }
            default -> {}
        }
    }

    void give(ItemStack st) {
        if (st.isOf(Items.ELYTRA) && !elytra.isEmpty()) return;
        if (st.isOf(Items.MACE) && !mace.isEmpty()) return;
        if (st.isOf(Items.SHIELD) && !shield.isEmpty()) return;
        if (st.isOf(Items.TRIDENT) && !trident.isEmpty()) return;
        if (st.getItem().toString().contains("_axe") && !axe.isEmpty()) return;
        add(st);
    }

    public String describe() {
        StringBuilder b = new StringBuilder();
        if (!elytra.isEmpty()) b.append("elytra, ");
        if (!mace.isEmpty()) b.append("mace, ");
        if (rockets > 0) b.append(rockets).append(" rockets, ");
        if (wind > 0) b.append(wind).append(" wind charges, ");
        if (!shield.isEmpty()) b.append("shield, ");
        if (!axe.isEmpty()) b.append("axe, ");
        if (!trident.isEmpty()) b.append(riptide ? "riptide trident, " : "trident, ");
        if (!heals.isEmpty()) b.append(heals.size()).append(" healing potions, ");
        if (!buffs.isEmpty()) b.append(buffs.size()).append(" buff potions, ");
        if (!harms.isEmpty()) b.append(harms.size()).append(" bad potions, ");
        if (webs > 0) b.append(webs).append(" cobwebs, ");
        if (water) b.append("water bucket, ");
        if (pearls > 0) b.append(pearls).append(" pearls, ");
        if (combo) b.append("combo, ");
        return b.length() == 0 ? "nothing extra" : b.substring(0, b.length() - 2);
    }
}

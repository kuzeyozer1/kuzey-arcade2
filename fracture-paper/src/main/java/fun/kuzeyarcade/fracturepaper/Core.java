package fun.kuzeyarcade.fracturepaper;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.projectiles.ProjectileSource;

import java.util.*;

/** Joins, deaths, damage, special items and the F key. */
public final class Core implements Listener {

    @EventHandler
    public void join(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Profile pr = Store.I.profile(p);
        boolean first = pr.kills == 0 && pr.deaths == 0 && pr.lastDaily == 0 && pr.kitUsed.isEmpty();
        Modes.setup(p);
        Clans.refresh(p);
        Auction.deliverMail(p);
        Bukkit.getScheduler().runTaskLater(FracturePlugin.get(), () -> {
            if (!p.isOnline()) return;
            T.msg(p, "Welcome to <white>" + T.esc(Cfg.serverName) + "</white>! Type <yellow>/fracture</yellow> for the menu.");
            if (first) T.msg(p, "New here? Claim the <yellow>Starter</yellow> kit and your daily reward in /fracture.");
            if (Economy.dailyWait(pr) == 0) T.msg(p, "<gold>Your daily reward is ready!</gold> /daily");
        }, 30);
    }

    @EventHandler
    public void quit(PlayerQuitEvent e) { Store.I.profile(e.getPlayer()).name = e.getPlayer().getName(); }

    // ------------------------------------------------------------ deaths

    static Player killerOf(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile pr) { ProjectileSource s = pr.getShooter(); if (s instanceof Player p) return p; }
        if (damager instanceof TNTPrimed t && t.getSource() instanceof Player p) return p;
        if (damager instanceof Tameable t && t.getOwner() instanceof Player p) return p;
        return null;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void death(PlayerDeathEvent e) {
        Player v = e.getEntity();
        Player k = v.getKiller();
        if (k == v) k = null;
        List<ItemStack> drops = e.getKeepInventory() ? new ArrayList<>() : e.getDrops();
        if (e.getKeepInventory() && Modes.on(Modes.Mode.GEM_POWERS)) { /* gems stay in the inventory anyway */ }
        Modes.onDeath(v, k, drops);
        Profile vp = Store.I.profile(v);
        if (k != null) {
            Economy.onPlayerKill(k, v);
            if (Plugins.on(Plugins.Plugin.PLAYER_HEADS)) drops.add(Gameplay.head(v, k));
        } else { vp.deaths++; vp.streak = 0; }
        Store.save();
    }

    @EventHandler
    public void respawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(FracturePlugin.get(), () -> { if (p.isOnline()) Modes.afterRespawn(p); });
    }

    @EventHandler
    public void mobDeath(EntityDeathEvent e) {
        if (e.getEntity() instanceof Player) return;
        Player k = e.getEntity().getKiller();
        if (k == null) return;
        Modes.onKilledOther(k, e.getEntity());
        if (e.getEntity() instanceof Enemy) {
            Profile pr = Store.I.profile(k);
            pr.mobKills++;
            if (Cfg.coinsPerMob > 0) pr.coins += Cfg.coinsPerMob;
            Economy.progress(k, "kill_mob", 1);
            if (pr.mobKills % 100 == 0) Economy.checkAchievements(k);
        }
    }

    // ------------------------------------------------------------ who can hurt whom

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void damage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player v)) return;
        Player a = killerOf(e.getDamager());
        if (a == null || a == v) return;
        if (!Modes.allowDamage(v, a)) { e.setCancelled(true); T.bar(a, "<gray>You can't hurt " + v.getName() + " (ally)."); }
    }

    @EventHandler(ignoreCancelled = true)
    public void fall(EntityDamageEvent e) {
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL && e.getEntity() instanceof Player p && Modes.on(Modes.Mode.ELEMENTAL) && Store.I.profile(p).element.equals("air")) e.setCancelled(true);
    }

    // ------------------------------------------------------------ special items

    @EventHandler(priority = EventPriority.HIGH)
    public void use(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack it = e.getItem();
        String id = Items.id(it);
        if (id == null || Legendary.Weapon.parse(id) != null) return;
        Player p = e.getPlayer();
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        boolean used = switch (id) {
            case "heart_crystal" -> Modes.useHeart(p);
            case "energy_shard" -> Powers.useShard(p);
            case "reroll_token" -> Powers.reroll(p);
            case "orbital_core" -> Orbital.strike(p);
            case "recipe_journal" -> { Recipes.open(p); yield false; }
            case "revive_beacon" -> { Menu.revive(p); yield false; }
            default -> false; // gems: nothing on right-click
        };
        if (used) it.setAmount(it.getAmount() - 1);
    }

    @EventHandler(ignoreCancelled = true)
    public void place(BlockPlaceEvent e) { if (Items.id(e.getItemInHand()) != null) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void entityClick(PlayerInteractEntityEvent e) {
        String id = Items.id(e.getPlayer().getInventory().getItem(e.getHand()));
        if (id != null && Legendary.Weapon.parse(id) == null) e.setCancelled(true);
    }

    /** F = ability 1, Sneak + F = ability 2 (when the player has a power). */
    @EventHandler(ignoreCancelled = true)
    public void swap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        if (!Store.I.profile(p).fKey || Powers.active(p) == null) return;
        e.setCancelled(true);
        Powers.use(p, p.isSneaking() ? 2 : 1);
    }

    // ------------------------------------------------------------ quests

    @EventHandler(ignoreCancelled = true)
    public void eat(PlayerItemConsumeEvent e) {
        Material m = e.getItem().getType();
        if (m == Material.GOLDEN_APPLE || m == Material.ENCHANTED_GOLDEN_APPLE) Economy.progress(e.getPlayer(), "gapple", 1);
    }

    @EventHandler(ignoreCancelled = true)
    public void fish(PlayerFishEvent e) {
        if (e.getState() == PlayerFishEvent.State.CAUGHT_FISH) Economy.progress(e.getPlayer(), "fish", 1);
    }

    static final Map<UUID, Double> walked = new HashMap<>();

    @EventHandler(ignoreCancelled = true)
    public void move(PlayerMoveEvent e) {
        if (e.getFrom().getWorld() != e.getTo().getWorld() || e.getPlayer().getGameMode() == GameMode.SPECTATOR) return;
        double d = e.getFrom().distance(e.getTo());
        if (d > 8 || d < 0.01) return;
        double sum = walked.merge(e.getPlayer().getUniqueId(), d, Double::sum);
        if (sum >= 10) {
            walked.put(e.getPlayer().getUniqueId(), sum - 10);
            Store.I.profile(e.getPlayer()).walked += 10;
            Economy.progress(e.getPlayer(), "walk", 10);
        }
    }
}

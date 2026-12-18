package fun.kuzeyarcade.fracture.smp;

import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.bot.BotDifficulty;
import fun.kuzeyarcade.fracture.bot.BotEntity;
import fun.kuzeyarcade.fracture.bot.BotManager;
import fun.kuzeyarcade.fracture.bot.BotMode;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

import java.util.*;

/**
 * One event at a time:
 *  FFA      free-for-all inside a shrinking storm ring, last one standing wins
 *  KOTH     king of the hill, stand alone on the hill to score, first to 100
 *  BOSSRUSH waves of bots that get harder; clear wave 10 to win
 */
public final class Events {
    private Events() {}

    public enum Type { FFA, KOTH, BOSSRUSH }
    public enum Phase { NONE, LOBBY, COUNTDOWN, RUNNING }

    public static Type type;
    public static Phase phase = Phase.NONE;
    static ServerWorld world;
    static Vec3d center;
    static double radius = 40, startRadius = 40;
    static final LinkedHashSet<UUID> players = new LinkedHashSet<>();
    static final Set<UUID> alive = new HashSet<>();
    static final Map<UUID, Integer> score = new HashMap<>();
    static final List<BotEntity> eventBots = new ArrayList<>();
    static ServerBossBar bar;
    static int t, countdown, wave;
    static UUID host;

    public static String create(ServerPlayerEntity by, Type ty, int r) { return create(by.getEntityWorld(), by.getEntityPos(), by, ty, r); }

    public static String create(net.minecraft.server.world.ServerWorld w, net.minecraft.util.math.Vec3d at, ServerPlayerEntity by, Type ty, int r) {
        if (phase != Phase.NONE) return "An event is already happening. /event stop first.";
        type = ty; phase = Phase.LOBBY; world = w; center = at; host = by == null ? null : by.getUuid();
        radius = startRadius = Math.max(10, Math.min(120, r));
        players.clear(); alive.clear(); score.clear(); eventBots.clear(); t = 0; wave = 0;
        bar = new ServerBossBar(Text.literal(title() + " — lobby open: /event join"), BossBar.Color.PURPLE, BossBar.Style.PROGRESS);
        for (ServerPlayerEntity p : world.getServer().getPlayerManager().getPlayerList()) {
            Msg.toast(p, "★ " + title(), "Lobby open! /event join (or the Events tab)", "minecraft:firework_rocket");
            bar.addPlayer(p);
        }
        if (by != null) join(by);
        return null;
    }

    public static String title() {
        if (type == null) return "Event";
        return switch (type) { case FFA -> "⚔ Free-for-all"; case KOTH -> "♛ King of the Hill"; case BOSSRUSH -> "⚙ Bot Boss Rush"; };
    }

    public static String join(ServerPlayerEntity p) {
        if (phase == Phase.NONE) return "No event right now.";
        if (phase == Phase.RUNNING && type != Type.BOSSRUSH) return "The event already started.";
        if (!players.add(p.getUuid())) return "You already joined.";
        if (bar != null) bar.addPlayer(p);
        broadcast(p.getName().getString() + " joined " + title() + " (" + players.size() + ")");
        if (phase == Phase.RUNNING) { alive.add(p.getUuid()); sendIn(p, 0, 1); }
        return null;
    }

    public static String leave(ServerPlayerEntity p) {
        if (!players.remove(p.getUuid())) return "You are not in the event.";
        alive.remove(p.getUuid());
        if (bar != null) bar.removePlayer(p);
        return null;
    }

    /** Spawn bots as contestants (FFA/KOTH). */
    public static String addBots(int n, BotDifficulty d) {
        if (phase == Phase.NONE) return "No event right now.";
        for (int i = 0; i < n; i++) {
            double a = Math.random() * Math.PI * 2, r = radius * 0.6 * Math.random();
            try {
                BotEntity b = BotManager.summon(world, new Vec3d(center.x + Math.cos(a) * r, center.y, center.z + Math.sin(a) * r), 0, BotManager.uniqueName("Fighter"), d, null);
                b.mode = BotMode.FIGHT;
                b.setTeam("");
                eventBots.add(b);
            } catch (Exception e) { return e.getMessage(); }
        }
        return null;
    }

    public static String go(ServerPlayerEntity by) {
        if (phase != Phase.LOBBY) return "Nothing to start.";
        if (players.isEmpty()) return "Nobody joined.";
        phase = Phase.COUNTDOWN; countdown = 10 * 20;
        return null;
    }

    public static void stop(String why) {
        if (phase == Phase.NONE) return;
        if (bar != null) bar.clearPlayers();
        for (BotEntity b : eventBots) if (!b.isRemoved()) b.discard();
        eventBots.clear();
        if (why != null) broadcast(why);
        phase = Phase.NONE; type = null; players.clear(); alive.clear(); score.clear();
    }

    static void broadcast(String s) {
        if (world != null) world.getServer().getPlayerManager().broadcast(Msg.info(s), false);
    }

    static ServerPlayerEntity player(UUID id) { return world.getServer().getPlayerManager().getPlayer(id); }

    static void title(ServerPlayerEntity p, String big, String small, Formatting color) {
        p.networkHandler.sendPacket(new TitleS2CPacket(Text.literal(big).formatted(color, Formatting.BOLD)));
        p.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal(small).formatted(Formatting.GRAY)));
    }

    static void sendIn(ServerPlayerEntity p, int i, int n) {
        double a = i * Math.PI * 2 / Math.max(1, n);
        double r = type == Type.KOTH ? 12 : type == Type.BOSSRUSH ? 3 : radius * 0.75;
        Vec3d to = new Vec3d(center.x + Math.cos(a) * r, center.y, center.z + Math.sin(a) * r);
        int y = world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(to.x), (int) Math.floor(to.z));
        Teleports.now(p, new Data.Loc(world.getRegistryKey().getValue().toString(), to.x, y, to.z, 0, 0), title());
        p.setHealth(p.getMaxHealth());
        p.getHungerManager().setFoodLevel(20);
    }

    public static void tick(MinecraftServer server) {
        if (phase == Phase.NONE) return;
        t++;
        if (phase == Phase.COUNTDOWN) {
            if (countdown % 20 == 0) {
                int s = countdown / 20;
                for (UUID id : players) { ServerPlayerEntity p = player(id); if (p != null) { title(p, s > 0 ? String.valueOf(s) : "GO!", title(), s > 3 ? Formatting.YELLOW : Formatting.RED); Msg.sound(p, SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), 1f, s > 0 ? 1f : 2f); } }
                if (bar != null) bar.setName(Text.literal(title() + " starts in " + s));
            }
            if (--countdown <= 0) begin();
            return;
        }
        if (phase != Phase.RUNNING) return;
        switch (type) {
            case FFA -> tickFfa();
            case KOTH -> tickKoth();
            case BOSSRUSH -> tickBossRush();
        }
    }

    static void begin() {
        phase = Phase.RUNNING; t = 0;
        for (UUID id : players) { ServerPlayerEntity ep = player(id); if (ep != null) Economy.progress(ep, "event", 1); }
        int i = 0;
        List<UUID> list = new ArrayList<>(players);
        for (UUID id : list) { ServerPlayerEntity p = player(id); if (p != null) { alive.add(id); sendIn(p, i++, list.size()); } }
        for (BotEntity b : eventBots) alive.add(b.getUuid());
        if (type == Type.BOSSRUSH) wave = 0;
    }

    // ---- FFA: shrinking ring, outside = damage
    static final DustParticleEffect STORM = new DustParticleEffect(0xB04CFF, 2.5f);
    static void tickFfa() {
        int shrinkTicks = 20 * 180;
        radius = Math.max(6, startRadius - (startRadius - 6) * Math.min(1, t / (double) shrinkTicks));
        if (t % 5 == 0) {
            int n = (int) (radius * 3);
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n + t * 0.01;
                world.spawnParticles(STORM, true, false, center.x + Math.cos(a) * radius, center.y + 1 + (i % 3), center.z + Math.sin(a) * radius, 1, 0, 0.5, 0, 0);
            }
        }
        checkAlive();
        if (t % 20 == 0) {
            for (UUID id : alive) {
                Entity e = world.getEntity(id);
                if (e instanceof LivingEntity le && Math.hypot(le.getX() - center.x, le.getZ() - center.z) > radius)
                    le.damage(world, world.getDamageSources().outOfWorld(), 2f);
            }
        }
        if (bar != null) {
            bar.setName(Text.literal(title() + " — " + alive.size() + " left — ring " + (int) radius + "m"));
            bar.setPercent((float) (radius / startRadius));
        }
        if (alive.size() <= 1) finishWinner(alive.stream().findFirst().orElse(null));
    }

    static void checkAlive() {
        alive.removeIf(id -> {
            Entity e = world.getEntity(id);
            if (e == null) { ServerPlayerEntity p = player(id); return p == null || !p.isAlive(); }
            return !e.isAlive();
        });
    }

    // ---- KOTH: stand alone in the ring to score
    static void tickKoth() {
        if (t % 4 == 0) {
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI * 2 / 24 + t * 0.02;
                world.spawnParticles(new DustParticleEffect(0xFFD23F, 1.8f), true, false, center.x + Math.cos(a) * 3.5, center.y + 0.2, center.z + Math.sin(a) * 3.5, 1, 0, 0, 0, 0);
            }
        }
        if (t % 20 != 0) return;
        List<LivingEntity> on = new ArrayList<>();
        for (UUID id : players) { ServerPlayerEntity p = player(id); if (p != null && p.isAlive() && p.squaredDistanceTo(center) < 3.5 * 3.5 + 4) on.add(p); }
        for (BotEntity b : eventBots) if (b.isAlive() && b.squaredDistanceTo(center) < 3.5 * 3.5 + 4) on.add(b);
        String status;
        if (on.size() == 1) {
            LivingEntity k = on.get(0);
            int s = score.merge(k.getUuid(), 1, Integer::sum);
            status = k.getName().getString() + " holds the hill (" + s + "/100)";
            if (s >= 100) { finishWinner(k.getUuid()); return; }
        } else status = on.isEmpty() ? "The hill is empty" : "The hill is contested!";
        // bots go for the hill
        for (BotEntity b : eventBots) if (b.isAlive() && b.getTarget() == null) b.getNavigation().startMovingTo(center.x, center.y, center.z, 1.2);
        int best = score.values().stream().max(Integer::compare).orElse(0);
        if (bar != null) { bar.setName(Text.literal("♛ " + status)); bar.setPercent(best / 100f); }
        if (t > 20 * 600) finishWinner(score.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null));
    }

    // ---- Boss rush: waves of bots
    static void tickBossRush() {
        eventBots.removeIf(b -> b.isRemoved() || !b.isAlive());
        players.removeIf(id -> { ServerPlayerEntity p = player(id); return p == null; });
        boolean anyAlive = false;
        for (UUID id : players) { ServerPlayerEntity p = player(id); if (p != null && p.isAlive() && p.squaredDistanceTo(center) < 200 * 200) anyAlive = true; }
        if (!anyAlive && t > 40) { stop("⚙ The bots won the Boss Rush at wave " + wave + "."); return; }
        if (eventBots.isEmpty()) {
            if (wave >= 10) { for (UUID id : players) win(id); stop("♛ Boss Rush cleared! Everyone who survived wins."); return; }
            wave++;
            BotDifficulty d = wave <= 2 ? BotDifficulty.EASY : wave <= 5 ? BotDifficulty.NORMAL : wave <= 8 ? BotDifficulty.HARD : BotDifficulty.INSANE;
            int n = Math.min(8, 1 + wave / 2 + players.size() / 2);
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n;
                try {
                    BotEntity b = BotManager.summon(world, new Vec3d(center.x + Math.cos(a) * 14, center.y + 1, center.z + Math.sin(a) * 14), 0, BotManager.uniqueName("Wave" + wave + "_"), d, null);
                    if (wave % 5 == 0 && i == 0) { b.setBotName(BotManager.uniqueName("BOSS")); b.applyDifficulty(BotDifficulty.INSANE, true); b.weapon = "mace"; b.equipGear(); }
                    if (wave >= 4 && i % 3 == 2) { b.weapon = "bow"; b.equipGear(); }
                    b.mode = BotMode.FIGHT;
                    eventBots.add(b);
                } catch (Exception ignored) {}
            }
            for (UUID id : players) { ServerPlayerEntity p = player(id); if (p != null) title(p, "WAVE " + wave, d.name().toLowerCase() + " bots: " + n, Formatting.LIGHT_PURPLE); }
        }
        if (bar != null) { bar.setName(Text.literal("⚙ Wave " + wave + "/10 — " + eventBots.size() + " bots left")); bar.setPercent(wave / 10f); }
    }

    static void win(UUID id) {
        ServerPlayerEntity p = player(id);
        if (p != null) {
            Data.I.stats(p.getUuid(), p.getName().getString()).eventsWon++;
            Economy.add(p, fun.kuzeyarcade.fracture.Config.I.coinsPerEventWin, "won " + title());
            title(p, "VICTORY!", title(), Formatting.GOLD);
            Msg.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }
    }

    static void finishWinner(UUID id) {
        String name = "Nobody";
        if (id != null) {
            Entity e = world.getEntity(id);
            ServerPlayerEntity p = player(id);
            name = p != null ? p.getName().getString() : e != null ? e.getName().getString() : name;
            win(id);
        }
        stop("♛ " + name + " won " + title() + "!");
    }

    /** Called by the death hook: eliminated players stay out. */
    public static void onDeath(LivingEntity e) {
        if (phase == Phase.RUNNING) alive.remove(e.getUuid());
    }

    // ---- for the menu
    public static Map<String, Object> info(UUID viewer) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("phase", phase.name());
        m.put("type", type == null ? "" : type.name());
        m.put("title", title());
        m.put("players", players.size());
        m.put("joined", players.contains(viewer));
        m.put("alive", alive.size());
        m.put("wave", wave);
        m.put("radius", (int) radius);
        List<String> names = new ArrayList<>();
        if (world != null) for (UUID id : players) { ServerPlayerEntity p = player(id); if (p != null) names.add(p.getName().getString()); }
        m.put("names", names);
        List<Map<String, Object>> top = new ArrayList<>();
        score.entrySet().stream().sorted(Map.Entry.<UUID, Integer>comparingByValue().reversed()).limit(5).forEach(e -> {
            Entity en = world == null ? null : world.getEntity(e.getKey());
            top.add(Map.of("name", en == null ? "?" : en.getName().getString(), "score", e.getValue()));
        });
        m.put("scores", top);
        return m;
    }
}

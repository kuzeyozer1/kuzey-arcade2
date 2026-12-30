package fun.kuzeyarcade.fracture.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.FractureSMP;
import fun.kuzeyarcade.fracture.ModEntities;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.bot.BotDifficulty;
import fun.kuzeyarcade.fracture.bot.BotEntity;
import fun.kuzeyarcade.fracture.bot.BotManager;
import fun.kuzeyarcade.fracture.bot.BotMode;
import fun.kuzeyarcade.fracture.smp.Economy;
import fun.kuzeyarcade.fracture.smp.Kits;
import fun.kuzeyarcade.fracture.smp.UnstableKits;
import fun.kuzeyarcade.fracture.world.UnstableBuilds;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.Heightmap;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/**
 * Fight Simulator (/simulate): replay the big fights of the Unstable SMP.
 *
 * A fight (fights.json) has two sides; each side has fighters (one person, or an army of n) and maybe more waves.
 * One player opens a lobby, everyone in it picks a side and a fighter (friends can be on the other side),
 * the host picks how hard it is and presses Start. Bots play every fighter nobody picked.
 * Like in the story you can't really die: you are knocked out and watch. Your own items come back after.
 * Winning gives stars (1 on Easy, 2 on Normal, 3 on Hard or Insane) and coins for each new star.
 */
public final class Simulator {
    private Simulator() {}

    static final List<JsonObject> FIGHTS = new ArrayList<>();
    static final List<Sim> SIMS = new ArrayList<>();
    static final int MAX_SIMS = 3;                          // fights at the same time on one server
    static final String[] DIFFS = {"easy", "normal", "hard", "insane"};
    static final int TIME_LIMIT = 20 * 60 * 10;             // 10 minutes
    static final int LOBBY_TIME = 20 * 60 * 5;              // a lobby nobody starts closes after 5 minutes

    static void init() {
        try (InputStream in = Simulator.class.getResourceAsStream("/fracture_story/fights.json")) {
            if (in == null) { FractureSMP.LOG.warn("Fight simulator: no fights in the jar"); return; }
            JsonObject book = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            for (JsonElement e : book.getAsJsonArray("fights")) FIGHTS.add(e.getAsJsonObject());
        } catch (Exception e) { FractureSMP.LOG.error("Fight simulator: could not read the fights", e); return; }
        FractureSMP.LOG.info("Fight simulator: {} fights", FIGHTS.size());

        CommandRegistrationCallback.EVENT.register((d, a, env) -> register(d));
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> { for (Sim x : new ArrayList<>(SIMS)) x.end(); });
        ServerTickEvents.END_SERVER_TICK.register(Simulator::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((h, server) -> { Sim s = of(h.player); if (s != null) s.leave(h.player, true); });
        // no friendly fire between players on the same side
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, src, amount) -> {
            if (!(e instanceof ServerPlayerEntity p) || !(src.getAttacker() instanceof ServerPlayerEntity a) || a == p) return true;
            Sim s = of(p);
            if (s == null || !s.started || s != of(a)) return true;
            return s.sideOf(p) != s.sideOf(a);
        });
    }

    /** Every fighter needs a kit that is really in the jar; say so in the log if one is missing. */
    static void checkKits() {
        int bad = 0;
        for (JsonObject f : FIGHTS)
            for (JsonElement se : f.getAsJsonArray("sides"))
                for (JsonArray g : groups(se.getAsJsonObject()))
                    for (JsonElement fe : g) if (kit(fe.getAsJsonObject(), 0) == null) { bad++; FractureSMP.LOG.warn("Fight {}: no kit for {}", s(f, "id", "?"), s(fe.getAsJsonObject(), "name", "?")); }
        if (bad == 0) FractureSMP.LOG.info("Fight simulator: every fighter has a kit");
    }

    // ------------------------------------------------------------ small helpers

    static String s(JsonObject o, String k, String d) { return StoryMode.s(o, k, d); }
    static int i(JsonObject o, String k, int d) { return StoryMode.i(o, k, d); }
    static JsonObject fight(String id) { for (JsonObject f : FIGHTS) if (s(f, "id", "").equals(id)) return f; return null; }
    static JsonArray sides(JsonObject f) { return f.getAsJsonArray("sides"); }
    static JsonObject side(JsonObject f, int k) { return sides(f).get(k).getAsJsonObject(); }
    static JsonArray fighters(JsonObject f, int sd) { return side(f, sd).getAsJsonArray("fighters"); }
    /** The first group of a side, then its waves. */
    static List<JsonArray> groups(JsonObject side) {
        List<JsonArray> out = new ArrayList<>();
        out.add(side.getAsJsonArray("fighters"));
        if (side.has("waves")) for (JsonElement w : side.getAsJsonArray("waves")) out.add(w.getAsJsonArray());
        return out;
    }
    /** The kit of a fighter (pick = which of its kits, for armies that mix kits). */
    static String kit(JsonObject fighter, int pick) {
        List<String> ks = StoryMode.list(fighter, "kit");
        for (int t = 0; t < ks.size(); t++) {
            String id = StoryMode.kitId(ks.get((pick + t) % ks.size()));
            if (id != null) return id;
        }
        return null;
    }
    static Formatting color(JsonObject side) { return BotEntity.TEAM_COLORS.getOrDefault(s(side, "color", "white"), Formatting.WHITE); }
    static String vs(JsonObject f) { return s(side(f, 0), "name", "?") + " vs " + s(side(f, 1), "name", "?"); }

    static int stars(ServerPlayerEntity p, String id) {
        StoryMode.Progress pr = StoryMode.prog(p);
        if (pr.stars == null) pr.stars = new HashMap<>();
        return pr.stars.getOrDefault(id, 0);
    }
    static String starText(int n) { return "★".repeat(n) + "☆".repeat(3 - n); }

    static Sim of(ServerPlayerEntity p) { for (Sim s : SIMS) if (s.members.containsKey(p.getUuid())) return s; return null; }
    /** Is this player in a fight that has started (for the story's "you are knocked out")? */
    static boolean knockOut(ServerPlayerEntity p) {
        Sim s = of(p);
        if (s == null || !s.started) return false;
        s.knockedOut(p);
        return true;
    }

    // ------------------------------------------------------------ one fight

    static final class Sim {
        final MinecraftServer server;
        final JsonObject f;
        final int index;
        final UUID host;
        /** Who is in it and what they picked: {side, fighter} or {-1, -1}. */
        final LinkedHashMap<UUID, int[]> members = new LinkedHashMap<>();
        int diff = 1;
        boolean started, over;
        int age, endIn = -1, winner = -1;
        ServerWorld w;
        Vec3d center;
        Vec3d[] spawnAt = new Vec3d[2];
        /** The bots of each side, by id: the bot object can change when its chunk is saved and loaded again. */
        final List<Set<UUID>> bots = List.of(new LinkedHashSet<>(), new LinkedHashSet<>());
        final int[] wave = new int[2];
        final Set<UUID> out = new HashSet<>();
        final Map<UUID, GameMode> modes = new HashMap<>();
        final Map<UUID, String> oldTeam = new HashMap<>();
        final Map<UUID, Data.Loc> home = new HashMap<>();
        /** XP before the fight: kit items can unlock advancements, and those give XP that must not stay. */
        final Map<UUID, float[]> xp = new HashMap<>();
        ServerBossBar bar;

        Sim(MinecraftServer server, JsonObject f, ServerPlayerEntity host) {
            this.server = server; this.f = f; this.index = FIGHTS.indexOf(f); this.host = host.getUuid();
            members.put(host.getUuid(), new int[]{0, 0}); // the host starts as the first fighter of the first side
        }

        List<ServerPlayerEntity> players() {
            List<ServerPlayerEntity> l = new ArrayList<>();
            for (UUID u : members.keySet()) { ServerPlayerEntity p = server.getPlayerManager().getPlayer(u); if (p != null) l.add(p); }
            return l;
        }
        int sideOf(ServerPlayerEntity p) { int[] r = members.get(p.getUuid()); return r == null ? -1 : r[0]; }
        void all(Text t) { for (ServerPlayerEntity p : players()) p.sendMessage(t, false); }
        String title() { return s(f, "title", "Fight"); }

        /** How many players took this fighter. */
        int takenBy(int sd, int fi) { int n = 0; for (int[] r : members.values()) if (r[0] == sd && r[1] == fi) n++; return n; }
        boolean free(int sd, int fi) { return takenBy(sd, fi) < Math.max(1, i(fighters(f, sd).get(fi).getAsJsonObject(), "n", 1)); }

        // ---- lobby

        void pick(ServerPlayerEntity p, int sd, int fi) {
            if (started) { p.sendMessage(Msg.bad("The fight has started already."), false); return; }
            if (sd < 0 || sd >= 2 || fi < 0 || fi >= fighters(f, sd).size()) { p.sendMessage(Msg.bad("There is no fighter with that number."), false); return; }
            int[] mine = members.get(p.getUuid());
            if (mine[0] == sd && mine[1] == fi) return;
            if (!free(sd, fi)) { p.sendMessage(Msg.bad("Someone already plays " + s(fighters(f, sd).get(fi).getAsJsonObject(), "name", "them") + "."), false); return; }
            mine[0] = sd; mine[1] = fi;
            all(Text.literal(p.getName().getString() + " will play " + s(fighters(f, sd).get(fi).getAsJsonObject(), "name", "?")
                + " (" + s(side(f, sd), "name", "") + ")").formatted(Formatting.GOLD));
            show();
        }

        /** The lobby in chat: both sides, who plays who, difficulty and Start. */
        void show() {
            for (ServerPlayerEntity p : players()) {
                p.sendMessage(Text.literal("━━ ⚔ " + title() + " ⚔ ━━").formatted(Formatting.GOLD, Formatting.BOLD), false);
                p.sendMessage(Text.literal(s(f, "about", "")).formatted(Formatting.GRAY), false);
                for (int sd = 0; sd < 2; sd++) {
                    JsonObject side = side(f, sd);
                    p.sendMessage(Text.literal(" " + s(side, "name", "Side " + (sd + 1)) + (side.has("waves") ? "  (+" + side.getAsJsonArray("waves").size() + " more waves)" : ""))
                        .formatted(color(side), Formatting.BOLD), false);
                    JsonArray fs = fighters(f, sd);
                    for (int fi = 0; fi < fs.size(); fi++) {
                        JsonObject fe = fs.get(fi).getAsJsonObject();
                        int n = Math.max(1, i(fe, "n", 1));
                        List<String> who = new ArrayList<>();
                        for (Map.Entry<UUID, int[]> m : members.entrySet()) if (m.getValue()[0] == sd && m.getValue()[1] == fi) {
                            ServerPlayerEntity o = server.getPlayerManager().getPlayer(m.getKey());
                            if (o != null) who.add(o.getName().getString());
                        }
                        MutableText line = Text.literal("   " + (n > 1 ? n + " × " : "") + s(fe, "name", "?") + (fe.has("boss") ? " ☠" : "")).formatted(Formatting.WHITE);
                        line.append(Text.literal(who.isEmpty() ? "  - bot" : "  - " + String.join(", ", who)).formatted(who.isEmpty() ? Formatting.DARK_GRAY : Formatting.AQUA));
                        int[] mine = members.get(p.getUuid());
                        if (!(mine[0] == sd && mine[1] == fi) && free(sd, fi))
                            line.append(Text.literal("  ")).append(StoryMode.button("[Pick]", "/simulate pick " + (sd + 1) + " " + (fi + 1), Formatting.GREEN));
                        p.sendMessage(line, false);
                    }
                }
                MutableText d = Text.literal(" Difficulty: ").formatted(Formatting.GRAY);
                for (int k = 0; k < DIFFS.length; k++) {
                    String label = "[" + DIFFS[k].substring(0, 1).toUpperCase() + DIFFS[k].substring(1) + "]";
                    if (k == diff) d.append(Text.literal(label).formatted(Formatting.YELLOW, Formatting.BOLD));
                    else if (p.getUuid().equals(host)) d.append(StoryMode.button(label, "/simulate difficulty " + DIFFS[k], Formatting.GRAY));
                    else d.append(Text.literal(label).formatted(Formatting.DARK_GRAY));
                    d.append(Text.literal(" "));
                }
                d.append(Text.literal(" " + starText(Math.min(3, diff + 1)) + " if you win").formatted(Formatting.GOLD));
                p.sendMessage(d, false);
                MutableText b = Text.literal(" ");
                if (p.getUuid().equals(host)) b.append(StoryMode.button("[▶ START]", "/simulate start", Formatting.GREEN)).append(Text.literal("  "));
                else b.append(Text.literal("Waiting for the host to press Start.  ").formatted(Formatting.DARK_GRAY));
                b.append(StoryMode.button("[Leave]", "/simulate leave", Formatting.RED));
                p.sendMessage(b, false);
            }
        }

        void join(ServerPlayerEntity p) {
            if (started) { p.sendMessage(Msg.bad("That fight has started already."), false); return; }
            // take a free fighter: on the host's side first, then the other side
            int hs = members.get(host)[0];
            int[] slot = null;
            for (int sd : new int[]{hs, 1 - hs}) {
                for (int fi = 0; fi < fighters(f, sd).size() && slot == null; fi++) if (free(sd, fi)) slot = new int[]{sd, fi};
                if (slot != null) break;
            }
            if (slot == null) { p.sendMessage(Msg.bad("Every fighter in this fight is taken."), false); return; }
            members.put(p.getUuid(), slot);
            all(Msg.good(p.getName().getString() + " joined the fight!"));
            show();
        }

        void leave(ServerPlayerEntity p, boolean disconnected) {
            boolean wasHost = p.getUuid().equals(host);
            if (!started) {
                members.remove(p.getUuid());
                if (wasHost || members.isEmpty()) { all(Msg.bad("The host left, so the fight was cancelled.")); SIMS.remove(this); }
                else all(Msg.ok(p.getName().getString() + " left the fight."));
                return;
            }
            restore(p, disconnected);
            members.remove(p.getUuid());
            out.remove(p.getUuid());
            if (bar != null) bar.removePlayer(p);
            if (members.isEmpty()) end();
            else all(Msg.ok(p.getName().getString() + " left the fight."));
        }

        // ---- start

        void start() {
            started = true;
            JsonObject ch = new JsonObject();
            ch.addProperty("id", "sim_" + s(f, "id", "x"));
            ch.addProperty("at", s(f, "at", "arena"));
            StoryMode.Spot sp = StoryMode.spot(server, ch, 100 + index);
            w = sp.w();
            center = new Vec3d(sp.x(), sp.y(), sp.z());
            spawnAt[0] = ground(center.add(0, 0, -11));
            spawnAt[1] = ground(center.add(0, 0, 11));

            int[] k = new int[2];
            for (ServerPlayerEntity p : players()) {
                int[] r = members.get(p.getUuid());
                home.put(p.getUuid(), Data.Loc.of(p));
                xp.put(p.getUuid(), new float[]{p.experienceLevel, p.experienceProgress, p.totalExperience});
                StoryMode.Progress pr = StoryMode.prog(p);
                pr.backTo = Data.Loc.of(p); // in case they leave the game mid-fight
                equip(p, fighters(f, r[0]).get(r[1]).getAsJsonObject());
                oldTeam.put(p.getUuid(), BotManager.playerTeam(p.getUuid()));
                BotManager.setPlayerTeam(p.getUuid(), s(side(f, r[0]), "color", "white"));
                Vec3d at = spawnAt[r[0]].add((k[r[0]] % 3) - 1, 0, (r[0] == 0 ? -1 : 1) * (k[r[0]] / 3));
                k[r[0]]++;
                p.teleport(w, at.x, at.y, at.z, Set.of(), r[0] == 0 ? 0 : 180, 0, false);
                p.fallDistance = 0;
            }
            StoryMode.save();
            for (int sd = 0; sd < 2; sd++) spawnGroup(sd, fighters(f, sd), true);

            bar = new ServerBossBar(Text.literal(title()), BossBar.Color.RED, BossBar.Style.NOTCHED_10);
            for (ServerPlayerEntity p : players()) {
                bar.addPlayer(p);
                int sd = sideOf(p);
                StoryMode.title(p, Text.literal("⚔ " + title()).formatted(Formatting.GOLD),
                    Text.literal("You are " + s(fighters(f, sd).get(members.get(p.getUuid())[1]).getAsJsonObject(), "name", "?") + " · " + DIFFS[diff]).formatted(Formatting.YELLOW));
                Msg.sound(p, SoundEvents.EVENT_RAID_HORN.value(), 1f, 1f);
            }
            all(Text.literal("⚔ Beat everyone on the other side! You can't lose your items here. /simulate leave to stop.").formatted(Formatting.RED));
        }

        /** A safe place to stand near this point. */
        Vec3d ground(Vec3d at) {
            int x = (int) Math.floor(at.x), z = (int) Math.floor(at.z);
            BlockPos p = UnstableBuilds.standOn(w, x, z, (int) at.y + 12, (int) at.y - 16);
            if (p != null) return new Vec3d(x + 0.5, p.getY(), z + 0.5);
            w.getChunk(x >> 4, z >> 4);
            return new Vec3d(x + 0.5, w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5);
        }

        /** Give a player their fighter's kit. Their own things are saved and come back after the fight. */
        void equip(ServerPlayerEntity p, JsonObject fe) {
            StoryMode.saveInventory(p);
            p.getInventory().clear();
            String id = kit(fe, 0);
            Kits.Kit k = id == null ? null : Kits.get(id);
            if (k != null) { if (k.pack) UnstableKits.give(p, k); else for (ItemStack it : Kits.items(k)) Economy.give(p, it.copy()); }
            p.currentScreenHandler.sendContentUpdates();
            p.setHealth(p.getMaxHealth());
            p.getHungerManager().setFoodLevel(20);
            p.getHungerManager().setSaturationLevel(10);
            p.clearStatusEffects();
            p.setFireTicks(0);
        }

        /** Bots for every fighter of a group nobody plays (first = the side's starting group, where players can be). */
        void spawnGroup(int sd, JsonArray g, boolean first) {
            String team = s(side(f, sd), "color", "white");
            for (int fi = 0; fi < g.size(); fi++) {
                JsonObject fe = g.get(fi).getAsJsonObject();
                int n = Math.max(1, i(fe, "n", 1)) - (first ? takenBy(sd, fi) : 0);
                for (int c = 0; c < n; c++) {
                    BotEntity b = spawn(fe, spawnAt[sd], team, c);
                    if (b != null) bots.get(sd).add(b.getUuid());
                }
            }
            w.spawnParticles(ParticleTypes.REVERSE_PORTAL, spawnAt[sd].x, spawnAt[sd].y + 1, spawnAt[sd].z, 60, 3, 1, 3, 0.1);
        }

        BotEntity spawn(JsonObject fe, Vec3d near, String team, int c) {
            BotEntity bot = ModEntities.BOT.create(w, SpawnReason.EVENT);
            if (bot == null) return null;
            var r = w.getRandom();
            BlockPos at = null;
            for (int t = 0; t < 20 && at == null; t++) {
                double ang = r.nextDouble() * Math.PI * 2, d = 1 + r.nextDouble() * 5;
                at = UnstableBuilds.standOn(w, (int) Math.floor(near.x + Math.cos(ang) * d), (int) Math.floor(near.z + Math.sin(ang) * d), (int) near.y + 6, (int) near.y - 8);
            }
            if (at == null) at = BlockPos.ofFloored(near);
            bot.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, near.z < center.z ? 0 : 180, 0);
            String name = s(fe, "name", "Fighter");
            bot.setBotName(BotManager.get(name) == null ? name : BotManager.uniqueName(name));
            // bosses are one step harder than the rest
            int level = Math.min(3, diff + (fe.has("boss") ? 1 : 0));
            bot.applyDifficulty(BotDifficulty.values()[level], true);
            if (fe.has("hp")) {
                double scale = new double[]{0.75, 1, 1.25, 1.5}[diff];
                bot.getAttributeInstance(EntityAttributes.MAX_HEALTH).setBaseValue(i(fe, "hp", 20) * scale);
                bot.setHealth(bot.getMaxHealth());
            }
            bot.setSkin("auto");
            bot.setTeam(team);
            bot.mode = BotMode.FIGHT;
            String id = kit(fe, c);
            if (id != null && Kits.get(id).pack) { bot.kit = id; bot.equipGear(); }
            for (EquipmentSlot sl : EquipmentSlot.values()) bot.setEquipmentDropChance(sl, 0f);
            bot.addCommandTag(StoryMode.TAG);
            StoryMode.OURS.add(bot.getUuid());
            w.spawnEntity(bot);
            BotManager.onLoad(bot);
            return bot;
        }

        // ---- the fight

        /** The bot now, or null if it is not loaded right now. */
        BotEntity bot(UUID u) { return w.getEntity(u) instanceof BotEntity b ? b : null; }
        List<BotEntity> loaded(int sd) { List<BotEntity> l = new ArrayList<>(); for (UUID u : bots.get(sd)) { BotEntity b = bot(u); if (b != null && b.isAlive()) l.add(b); } return l; }

        int alive(int sd) {
            // a bot is out when it died; one that is only saved to its chunk for a moment still counts
            bots.get(sd).removeIf(u -> {
                BotEntity b = bot(u);
                if (b == null) return false;
                return !b.isAlive() || (b.isRemoved() && b.getRemovalReason() != null && b.getRemovalReason().shouldDestroy());
            });
            int n = bots.get(sd).size();
            for (ServerPlayerEntity p : players()) if (sideOf(p) == sd && !out.contains(p.getUuid())) n++;
            return n;
        }

        void tick() {
            if (!started) {
                if (++age > LOBBY_TIME) { all(Msg.bad("Nobody started the fight, so the lobby closed.")); SIMS.remove(this); }
                return;
            }
            if (endIn >= 0) { if (--endIn <= 0) end(); return; }
            age++;
            if (age % 10 != 0) return;
            if (players().isEmpty()) { end(); return; }
            int a = alive(0), b = alive(1);
            // a side that still has waves sends the next one
            for (int sd = 0; sd < 2; sd++) {
                List<JsonArray> gs = groups(side(f, sd));
                if ((sd == 0 ? a : b) == 0 && wave[sd] + 1 < gs.size()) {
                    wave[sd]++;
                    spawnGroup(sd, gs.get(wave[sd]), false);
                    for (ServerPlayerEntity p : players()) {
                        StoryMode.title(p, Text.literal("Wave " + (wave[sd] + 1)).formatted(Formatting.RED), Text.literal(s(side(f, sd), "name", "") + " sends more!").formatted(Formatting.GOLD));
                        Msg.sound(p, SoundEvents.EVENT_RAID_HORN.value(), 1f, 1.2f);
                    }
                    if (sd == 0) a = alive(0); else b = alive(1);
                }
            }
            JsonObject s0 = side(f, 0), s1 = side(f, 1);
            bar.setName(Text.literal(s(s0, "name", "") + " " + a).formatted(color(s0)).append(Text.literal("  vs  ").formatted(Formatting.GRAY))
                .append(Text.literal(b + " " + s(s1, "name", "")).formatted(color(s1)))
                .append(Text.literal(wave[1] > 0 || wave[0] > 0 ? "  · wave " + (Math.max(wave[0], wave[1]) + 1) : "").formatted(Formatting.GRAY)));
            bar.setPercent(a + b == 0 ? 0.5f : a / (float) (a + b));
            // bots that wander off are pulled back to the fight
            if (age % 100 == 0) for (int sd = 0; sd < 2; sd++) for (BotEntity bot : loaded(sd))
                if (bot.squaredDistanceTo(center) > 48 * 48) bot.requestTeleport(center.x + w.getRandom().nextInt(9) - 4, center.y + 1, center.z + w.getRandom().nextInt(9) - 4);
            if (age < 60) return; // give everyone a moment to arrive
            if (a == 0 || b == 0) finish(a == 0 && b == 0 ? -1 : a == 0 ? 1 : 0, false);
            else if (age > TIME_LIMIT) finish(-1, true);
        }

        void knockedOut(ServerPlayerEntity p) {
            p.setHealth(p.getMaxHealth());
            p.getHungerManager().setFoodLevel(20);
            p.clearStatusEffects();
            p.setFireTicks(0);
            p.fallDistance = 0;
            if (endIn >= 0) return;
            out.add(p.getUuid());
            modes.putIfAbsent(p.getUuid(), p.interactionManager.getGameMode());
            p.changeGameMode(GameMode.SPECTATOR);
            all(Msg.bad(p.getName().getString() + " was knocked out!"));
        }

        void finish(int win, boolean timeUp) {
            winner = win;
            endIn = 20 * 6;
            String wname = win < 0 ? null : s(side(f, win), "name", "");
            for (ServerPlayerEntity p : players()) {
                int sd = sideOf(p);
                boolean won = win >= 0 && sd == win;
                Text t = timeUp ? Text.literal("TIME UP").formatted(Formatting.GRAY, Formatting.BOLD)
                    : win < 0 ? Text.literal("DRAW").formatted(Formatting.GRAY, Formatting.BOLD)
                    : won ? Text.literal("VICTORY!").formatted(Formatting.GOLD, Formatting.BOLD) : Text.literal("DEFEAT").formatted(Formatting.RED, Formatting.BOLD);
                String sub = wname == null ? "Nobody won" : wname + " won";
                if (won) {
                    int got = Math.min(3, diff + 1), had = stars(p, s(f, "id", ""));
                    sub = starText(got) + "  " + wname + " won";
                    if (got > had) {
                        StoryMode.prog(p).stars.put(s(f, "id", ""), got);
                        Economy.add(p, 40L * (got - had), "won a simulator fight");
                        p.sendMessage(Msg.good("New best on " + title() + ": " + starText(got) + " (+" + 40 * (got - had) + " coins)"), false);
                    }
                    Msg.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.1f);
                } else Msg.sound(p, SoundEvents.ENTITY_WITHER_DEATH, 0.4f, 1.3f);
                StoryMode.title(p, t, Text.literal(sub).formatted(Formatting.YELLOW));
            }
            if (win >= 0) for (BotEntity b : loaded(win)) w.spawnParticles(ParticleTypes.TOTEM_OF_UNDYING, b.getX(), b.getY() + 1.2, b.getZ(), 10, 0.3, 0.6, 0.3, 0.3);
            for (int sd = 0; sd < 2; sd++) for (BotEntity b : loaded(sd)) { b.setTarget(null); b.mode = BotMode.FREEZE; } // the fight is over: everyone stops
            all(Text.literal("  ").append(StoryMode.button("[Play again]", "/simulate play " + s(f, "id", ""), Formatting.GREEN))
                .append(Text.literal("  ")).append(StoryMode.button("[All fights]", "/simulate", Formatting.AQUA)));
            StoryMode.save();
        }

        /** Clean up: bots go, everyone gets their own things back and goes back where they were. */
        void end() {
            if (over) return;
            over = true;
            SIMS.remove(this);
            for (Set<UUID> l : bots) for (UUID u : l) { BotEntity b = bot(u); StoryMode.OURS.remove(u); if (b != null && !b.isRemoved()) b.discard(); }
            if (bar != null) bar.clearPlayers();
            for (ServerPlayerEntity p : players()) restore(p, false);
            members.clear();
            StoryMode.save();
        }

        void restore(ServerPlayerEntity p, boolean disconnected) {
            GameMode m = modes.remove(p.getUuid());
            if (m != null) p.changeGameMode(m);
            if (oldTeam.containsKey(p.getUuid())) BotManager.setPlayerTeam(p.getUuid(), oldTeam.remove(p.getUuid()));
            fun.kuzeyarcade.fracture.smp.CombatTag.clear(p);
            float[] x = xp.remove(p.getUuid());
            if (x != null) { p.experienceLevel = (int) x[0]; p.experienceProgress = x[1]; p.totalExperience = (int) x[2]; p.setExperienceLevel(p.experienceLevel); }
            if (disconnected) return; // their items come back when they join again (StoryMode.restoreIfNeeded)
            p.setHealth(p.getMaxHealth());
            p.clearStatusEffects();
            p.setFireTicks(0);
            StoryMode.restoreInventory(p);
            StoryMode.prog(p).backTo = null;
            Data.Loc l = home.remove(p.getUuid());
            if (l != null) fun.kuzeyarcade.fracture.smp.Teleports.now(p, l, "where you were");
        }
    }

    static boolean kitsChecked;
    static void tick(MinecraftServer server) {
        if (!kitsChecked && server.getTicks() > 100) { kitsChecked = true; checkKits(); } // the Unstable kits load a moment after the server starts
        // fights and story chapters are safe places: being hit there must not count as "in combat"
        // (logging out in combat kills you and drops your things, and right after a fight those are your real things)
        if (server.getTicks() % 10 == 0) for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList())
            if (of(p) != null || StoryMode.of(p) != null) fun.kuzeyarcade.fracture.smp.CombatTag.clear(p);
        for (Sim s : new ArrayList<>(SIMS)) {
            try { s.tick(); } catch (Exception e) {
                FractureSMP.LOG.error("Simulator fight failed", e);
                s.all(Msg.bad("Something went wrong in the fight. Ending it."));
                s.end();
            }
        }
    }

    // ------------------------------------------------------------ commands

    static void register(CommandDispatcher<ServerCommandSource> d) {
        d.register(literal("simulate")
            .executes(c -> { list(c.getSource().getPlayerOrThrow()); return 1; })
            .then(literal("play").then(argument("id", StringArgumentType.word()).suggests((c, sb) -> { for (JsonObject f : FIGHTS) sb.suggest(s(f, "id", "")); return sb.buildFuture(); })
                .executes(c -> play(c.getSource().getPlayerOrThrow(), StringArgumentType.getString(c, "id")))))
            .then(literal("pick").then(argument("side", IntegerArgumentType.integer(1, 2)).then(argument("fighter", IntegerArgumentType.integer(1, 20)).executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                Sim s = of(p);
                if (s == null) { Msg.bad(c.getSource(), "You are not in a fight lobby. /simulate to pick a fight."); return 0; }
                s.pick(p, IntegerArgumentType.getInteger(c, "side") - 1, IntegerArgumentType.getInteger(c, "fighter") - 1);
                return 1;
            }))))
            .then(literal("difficulty").then(argument("level", StringArgumentType.word()).suggests((c, sb) -> { for (String x : DIFFS) sb.suggest(x); return sb.buildFuture(); }).executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                Sim s = of(p);
                if (s == null || s.started) { Msg.bad(c.getSource(), "You are not in a fight lobby."); return 0; }
                if (!s.host.equals(p.getUuid())) { Msg.bad(c.getSource(), "Only the host picks the difficulty."); return 0; }
                int k = Arrays.asList(DIFFS).indexOf(StringArgumentType.getString(c, "level").toLowerCase(Locale.ROOT));
                if (k < 0) { Msg.bad(c.getSource(), "Pick easy, normal, hard or insane."); return 0; }
                s.diff = k;
                s.show();
                return 1;
            })))
            .then(literal("start").executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                Sim s = of(p);
                if (s == null || s.started) { Msg.bad(c.getSource(), "You are not in a fight lobby."); return 0; }
                if (!s.host.equals(p.getUuid())) { Msg.bad(c.getSource(), "Only the host can start the fight."); return 0; }
                s.start();
                return 1;
            }))
            .then(literal("join").then(argument("player", StringArgumentType.word()).executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                ServerPlayerEntity o = c.getSource().getServer().getPlayerManager().getPlayer(StringArgumentType.getString(c, "player"));
                Sim s = o == null ? null : of(o);
                if (s == null) { Msg.bad(c.getSource(), "That player is not in a fight lobby."); return 0; }
                if (of(p) != null || StoryMode.of(p) != null) { Msg.bad(c.getSource(), "You are already in a fight or a story."); return 0; }
                s.join(p);
                return 1;
            })))
            .then(literal("leave").executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                Sim s = of(p);
                if (s == null) { Msg.bad(c.getSource(), "You are not in a fight."); return 0; }
                s.leave(p, false);
                p.sendMessage(Msg.ok("You left the fight."), false);
                return 1;
            }))
            .then(literal("lobby").executes(c -> {
                Sim s = of(c.getSource().getPlayerOrThrow());
                if (s == null || s.started) { Msg.bad(c.getSource(), "You are not in a fight lobby."); return 0; }
                s.show();
                return 1;
            })));
    }

    static int play(ServerPlayerEntity p, String id) {
        JsonObject f = fight(id);
        if (f == null) { p.sendMessage(Msg.bad("No fight called " + id + ". Type /simulate to see them all."), false); return 0; }
        Sim cur = of(p);
        if (cur != null && cur.endIn >= 0) cur.end(); // "Play again" right after a fight
        else if (cur != null) { p.sendMessage(Msg.bad("You are already in a fight. /simulate leave first."), false); return 0; }
        if (StoryMode.of(p) != null) { p.sendMessage(Msg.bad("Finish or quit your story chapter first."), false); return 0; }
        if (SIMS.size() >= MAX_SIMS) { p.sendMessage(Msg.bad("There are already " + MAX_SIMS + " fights going on. Try again in a few minutes."), false); return 0; }
        Sim s = new Sim(p.getEntityWorld().getServer(), f, p);
        SIMS.add(s);
        s.show();
        for (ServerPlayerEntity o : p.getEntityWorld().getServer().getPlayerManager().getPlayerList())
            if (o != p && of(o) == null && StoryMode.of(o) == null)
                o.sendMessage(Msg.info(p.getName().getString() + " opened the fight \"" + s(f, "title", "") + "\". ").copy()
                    .append(StoryMode.button("[Join]", "/simulate join " + p.getName().getString(), Formatting.GREEN)), false);
        return 1;
    }

    /** All the fights in chat, with your stars and a Play button. */
    static void list(ServerPlayerEntity p) {
        p.sendMessage(Text.literal("━━━━ ⚔ Fight Simulator ⚔ ━━━━").formatted(Formatting.GOLD, Formatting.BOLD), false);
        p.sendMessage(Text.literal("Replay the big Unstable fights. Pick who you are; friends can be the others, bots play the rest.").formatted(Formatting.GRAY), false);
        String arc = "";
        for (JsonObject f : FIGHTS) {
            if (!s(f, "arc", "").equals(arc)) { arc = s(f, "arc", ""); p.sendMessage(Text.literal(" " + arc).formatted(Formatting.DARK_PURPLE, Formatting.BOLD), false); }
            int st = stars(p, s(f, "id", ""));
            p.sendMessage(Text.literal("  " + starText(st) + " ").formatted(st > 0 ? Formatting.GOLD : Formatting.DARK_GRAY)
                .append(Text.literal(s(f, "title", "")).formatted(Formatting.WHITE))
                .append(Text.literal("  " + vs(f)).formatted(Formatting.DARK_GRAY)).append(Text.literal(" "))
                .append(StoryMode.button("[Play]", "/simulate play " + s(f, "id", ""), Formatting.GREEN)), false);
        }
    }

    /** For the Story tab of the menu. */
    static List<Map<String, Object>> menuData(ServerPlayerEntity p) {
        List<Map<String, Object>> l = new ArrayList<>();
        for (JsonObject f : FIGHTS) l.add(Map.of("id", s(f, "id", ""), "title", s(f, "title", ""), "arc", s(f, "arc", ""),
            "about", s(f, "about", ""), "vs", vs(f), "stars", stars(p, s(f, "id", ""))));
        return l;
    }
}

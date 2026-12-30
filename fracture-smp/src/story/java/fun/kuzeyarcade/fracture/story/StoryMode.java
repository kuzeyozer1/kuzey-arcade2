package fun.kuzeyarcade.fracture.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.FractureSMP;
import fun.kuzeyarcade.fracture.ModEntities;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.bot.BotDifficulty;
import fun.kuzeyarcade.fracture.bot.BotEntity;
import fun.kuzeyarcade.fracture.bot.BotManager;
import fun.kuzeyarcade.fracture.bot.BotMode;
import fun.kuzeyarcade.fracture.orbital.OrbitalManager;
import fun.kuzeyarcade.fracture.orbital.OrbitalSettings;
import fun.kuzeyarcade.fracture.orbital.OrbitalType;
import fun.kuzeyarcade.fracture.smp.Economy;
import fun.kuzeyarcade.fracture.smp.Kits;
import fun.kuzeyarcade.fracture.smp.UnstableKits;
import fun.kuzeyarcade.fracture.world.UnstableBuilds;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/**
 * Story mode: play the Unstable SMP storylines as chapters, alone or with friends.
 *
 * Chapters live in /fracture_story/chapters.json (only in the private server jar for now).
 * A chapter is a list of steps: talking, choices, fights, quests ("go there", "get this"),
 * orbital strikes and so on. It is started by one player (the leader); players near them join their party.
 */
public final class StoryMode {
    private StoryMode() {}

    static final String TAG = "fracture_story";
    static JsonObject BOOK;                        // chapters.json
    static final List<JsonObject> CHAPTERS = new ArrayList<>();
    static final Map<String, JsonObject> CHARACTERS = new LinkedHashMap<>();

    /** Called by FractureSMP only when this class is in the jar. */
    public static void init() {
        try (InputStream in = StoryMode.class.getResourceAsStream("/fracture_story/chapters.json")) {
            if (in == null) { FractureSMP.LOG.warn("Story mode: no chapters in the jar"); return; }
            BOOK = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) { FractureSMP.LOG.error("Story mode: could not read the chapters", e); return; }
        for (JsonElement e : BOOK.getAsJsonArray("characters")) CHARACTERS.put(e.getAsJsonObject().get("id").getAsString(), e.getAsJsonObject());
        for (JsonElement e : BOOK.getAsJsonArray("chapters")) CHAPTERS.add(e.getAsJsonObject());
        FractureSMP.LOG.info("Story mode: {} chapters, {} characters", CHAPTERS.size(), CHARACTERS.size());
        Simulator.init();

        CommandRegistrationCallback.EVENT.register((d, a, env) -> register(d));
        ServerLifecycleEvents.SERVER_STARTED.register(StoryMode::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> { for (Session x : new ArrayList<>(SESSIONS)) x.finish(false, null); save(); });
        ServerTickEvents.END_SERVER_TICK.register(StoryMode::tick);
        ServerEntityEvents.ENTITY_LOAD.register((e, w) -> { if (e.getCommandTags().contains(TAG) && !OURS.contains(e.getUuid())) e.discard(); });
        // in a story you never really die: you are knocked out (no items lost) and watch until the fight ends
        ServerLivingEntityEvents.ALLOW_DEATH.register((e, src, amount) -> {
            if (!(e instanceof ServerPlayerEntity p)) return true;
            if (Simulator.knockOut(p)) return false;
            Session s = of(p);
            if (s == null) return true;
            s.knockedOut(p);
            return false;
        });
        ServerPlayConnectionEvents.DISCONNECT.register((h, server) -> { Session s = of(h.player); if (s != null) s.leave(h.player, true); });
        net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AFTER_RESPAWN.register((old, p, alive) -> {
            Session s = of(p);
            if (s == null || s.retryTp) return;
            ServerPlayerEntity l = null;
            for (ServerPlayerEntity o : s.players()) if (o != p && o.isAlive()) { l = o; break; }
            Vec3d to = l != null ? l.getEntityPos() : s.fightPos != null ? s.fightPos : new Vec3d(s.ax, s.ay, s.az);
            p.teleport(s.w, to.x, to.y, to.z, Set.of(), s.ayaw, 0, false);
            if (s.bar != null) s.bar.addPlayer(p);
        });
        ServerPlayConnectionEvents.JOIN.register((h, sender, server) -> restoreIfNeeded(h.player));
    }

    // ------------------------------------------------------------ saved progress

    public static class Progress {
        public String character = "me";
        public List<String> done = new ArrayList<>();
        public Set<String> flags = new HashSet<>();
        public List<JsonElement> savedInv;     // the player's own inventory while they play as someone else
        public Map<String, Integer> stars = new HashMap<>(); // best stars in each simulator fight
        public fun.kuzeyarcade.fracture.Data.Loc backTo;      // where to send them back if they left the game mid-fight
    }
    public static class Saved { public Map<String, Progress> players = new HashMap<>(); public Map<String, int[]> arenas = new HashMap<>(); }
    static Saved DATA = new Saved();

    static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("fracture-smp").resolve("story.json"); }
    static void load(MinecraftServer server) {
        try { if (Files.exists(file())) DATA = Config.gson().fromJson(Files.readString(file()), Saved.class); } catch (Exception e) { FractureSMP.LOG.error("story.json", e); }
        if (DATA == null || DATA.players == null) DATA = new Saved();
    }
    static void save() {
        try { Files.createDirectories(file().getParent()); Files.writeString(file(), Config.gson().toJson(DATA)); } catch (Exception e) { FractureSMP.LOG.error("story.json", e); }
    }
    static Progress prog(ServerPlayerEntity p) { return DATA.players.computeIfAbsent(p.getUuidAsString(), k -> new Progress()); }

    static void saveInventory(ServerPlayerEntity p) {
        Progress pr = prog(p);
        if (pr.savedInv != null) return;
        List<JsonElement> inv = new ArrayList<>();
        for (int i = 0; i < p.getInventory().size(); i++) inv.add(Kits.enc(p.getInventory().getStack(i)));
        pr.savedInv = inv;
        save();
    }
    static void restoreInventory(ServerPlayerEntity p) {
        fun.kuzeyarcade.fracture.smp.CombatTag.clear(p); // the fight was not real: logging out now must not kill you
        Progress pr = prog(p);
        if (pr.savedInv == null) return;
        p.getInventory().clear();
        for (int i = 0; i < pr.savedInv.size() && i < p.getInventory().size(); i++) p.getInventory().setStack(i, Kits.dec(pr.savedInv.get(i)));
        p.currentScreenHandler.sendContentUpdates();
        pr.savedInv = null;
        save();
    }
    static void restoreIfNeeded(ServerPlayerEntity p) {
        if (of(p) != null || Simulator.of(p) != null) return;
        Progress pr = prog(p);
        if (pr.savedInv != null) { restoreInventory(p); p.sendMessage(Msg.ok("Story mode: your own items are back."), false); }
        if (pr.backTo != null) { fun.kuzeyarcade.fracture.Data.Loc l = pr.backTo; pr.backTo = null; save(); fun.kuzeyarcade.fracture.smp.Teleports.now(p, l, "where you were"); }
    }

    // ------------------------------------------------------------ helpers

    static JsonObject chapter(String id) { for (JsonObject c : CHAPTERS) if (c.get("id").getAsString().equals(id)) return c; return null; }
    static String s(JsonObject o, String k, String d) { return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : d; }
    static int i(JsonObject o, String k, int d) { return o.has(k) ? o.get(k).getAsInt() : d; }
    static List<String> list(JsonObject o, String k) {
        List<String> out = new ArrayList<>();
        if (o.has(k)) { if (o.get(k).isJsonArray()) for (JsonElement e : o.getAsJsonArray(k)) out.add(e.getAsString()); else out.add(o.get(k).getAsString()); }
        return out;
    }
    static String charName(String id, ServerPlayerEntity p) {
        JsonObject c = CHARACTERS.get(id);
        return c == null || id.equals("me") ? p.getName().getString() : s(c, "name", id);
    }
    static boolean unlocked(ServerPlayerEntity p, int idx) {
        if (Msg.isOp(p) || idx == 0) return true;
        return prog(p).done.contains(CHAPTERS.get(idx - 1).get("id").getAsString());
    }
    static String kitId(String name) {
        String id = UnstableKits.idOf(name);
        for (String t : new String[]{id, "u_" + id}) if (Kits.get(t) != null) return t;
        return null;
    }

    static final Set<UUID> OURS = new HashSet<>();
    static final List<Session> SESSIONS = new ArrayList<>();
    static Session of(ServerPlayerEntity p) { for (Session s : SESSIONS) if (s.members.contains(p.getUuid())) return s; return null; }

    /** Where a chapter (or fight) happens: its build, its world, or an open spot far out in the Overworld (number n). */
    record Spot(ServerWorld w, double x, double y, double z, float yaw) {}
    static Spot spot(MinecraftServer server, JsonObject ch, int n) {
        String at = s(ch, "at", "arena");
        double[] a = at.startsWith("build:") ? UnstableBuilds.arrival(at.substring(6)) : null;
        ServerWorld w = server.getOverworld();
        if (a != null) return new Spot(w, a[0], a[1], a[2], (float) a[3]);
        if (at.startsWith("world:")) { // played in the real Far Lands or Underworld
            var key = at.equals("world:underworld") ? fun.kuzeyarcade.fracture.world.Worlds.UNDERWORLD : fun.kuzeyarcade.fracture.world.Worlds.FARLANDS;
            double[] wa = fun.kuzeyarcade.fracture.world.Worlds.arrival(server, key);
            if (wa != null) return new Spot(server.getWorld(key), wa[0], wa[1], wa[2], (float) wa[3]);
        }
        // no build (or not built yet): an open spot far out in the Overworld, one per chapter
        if (DATA.arenas == null) DATA.arenas = new HashMap<>();
        int[] known = DATA.arenas.get(s(ch, "id", ""));
        if (known != null) { // found before: no need to look again (looking makes new land, which is slow)
            w.getChunk(known[0] >> 4, known[1] >> 4);
            return new Spot(w, known[0] + 0.5, w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, known[0], known[1]), known[1] + 0.5, 0);
        }
        int x0 = 40_000 + n * 600, z0 = 40_000, x = x0, z = z0;
        // look around for dry land (not ocean or river)
        search:
        for (int r = 0; r <= 1024; r += 128)
            for (int k = 0; k < (r == 0 ? 1 : 8); k++) {
                double ang = k * Math.PI / 4;
                int tx = x0 + (int) (Math.cos(ang) * r), tz = z0 + (int) (Math.sin(ang) * r);
                w.getChunk(tx >> 4, tz >> 4);
                int ty = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, tx, tz);
                BlockPos below = new BlockPos(tx, ty - 1, tz);
                if (!w.getBlockState(below).getFluidState().isEmpty() || ty < w.getSeaLevel()) continue;
                boolean dry = true; // the ground around the middle must be dry too
                for (int[] o : new int[][]{{12, 0}, {-12, 0}, {0, 12}, {0, -12}}) {
                    int oy = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, tx + o[0], tz + o[1]);
                    if (!w.getBlockState(new BlockPos(tx + o[0], oy - 1, tz + o[1])).getFluidState().isEmpty()) { dry = false; break; }
                }
                if (dry) { x = tx; z = tz; break search; }
            }
        DATA.arenas.put(s(ch, "id", ""), new int[]{x, z});
        save();
        return new Spot(w, x + 0.5, w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5, 0);
    }

    // ------------------------------------------------------------ one playing party

    static final class Session {
        final MinecraftServer server;
        final JsonObject ch;
        final JsonArray steps;
        final UUID leader;
        final LinkedHashSet<UUID> members = new LinkedHashSet<>();
        final Set<String> flags = new HashSet<>();
        final List<Entity> enemies = new ArrayList<>(), allies = new ArrayList<>();
        ServerWorld w;
        double ax, ay, az; float ayaw;        // the chapter's anchor point
        int pc = 0, checkpoint = 0, wait = 0, stepTicks = 0;
        boolean waiting;                       // the current step is not done yet
        JsonArray choiceOpts;
        ServerBossBar bar;
        int fightTotal;
        String me;                             // the leader's character name

        Session(MinecraftServer server, JsonObject ch, ServerPlayerEntity leader) {
            this.server = server; this.ch = ch; this.steps = ch.getAsJsonArray("steps"); this.leader = leader.getUuid();
            members.add(leader.getUuid());
            flags.addAll(prog(leader).flags);
            me = charName(prog(leader).character, leader);
            if (!prog(leader).character.equals("me")) {
                hero = me;
                stand = hero.equals("Eggchan") ? "Jaden_MAN" : "Eggchan";
            }
        }

        List<ServerPlayerEntity> players() {
            List<ServerPlayerEntity> out = new ArrayList<>();
            for (UUID u : members) { ServerPlayerEntity p = server.getPlayerManager().getPlayer(u); if (p != null) out.add(p); }
            return out;
        }
        /** The first player of the party who is still standing. */
        ServerPlayerEntity lead() {
            List<ServerPlayerEntity> ps = players();
            for (ServerPlayerEntity p : ps) if (!fallen.contains(p.getUuid())) return p;
            return ps.isEmpty() ? null : ps.get(0);
        }

        /** If you play as a hero (like Wemmbu), the story's own Wemmbu is played by a friend instead, so there are never two. */
        String hero, stand;
        String fill(String t) {
            if (hero != null) t = t.replaceAll("\\b" + java.util.regex.Pattern.quote(hero) + "\\b", stand);
            return t.replace("{me}", me).replace("{party}", String.valueOf(members.size()));
        }
        String npc(String name) { return hero != null && name.equalsIgnoreCase(hero) ? stand : name; }

        void all(Text t) { for (ServerPlayerEntity p : players()) p.sendMessage(t, false); }
        void bar(Text t) { for (ServerPlayerEntity p : players()) p.sendMessage(t, true); }

        // ---- place

        void place() {
            Spot sp = spot(server, ch, CHAPTERS.indexOf(ch));
            w = sp.w(); ax = sp.x(); ay = sp.y(); az = sp.z(); ayaw = sp.yaw();
        }

        Vec3d point(JsonObject st) {
            double x = ax + i(st, "dx", 0), z = az + i(st, "dz", 0);
            int y = (int) Math.floor(ay) + i(st, "dy", 0);
            BlockPos p = UnstableBuilds.standOn(w, (int) Math.floor(x), (int) Math.floor(z), y + 12, y - 16);
            if (p == null) { w.getChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4); return new Vec3d(x, w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z)), z); }
            return new Vec3d(x, p.getY(), z);
        }

        void tpAll(Vec3d to) {
            int k = 0;
            for (ServerPlayerEntity p : players()) {
                double ox = (k % 3) - 1, oz = (k / 3);
                p.teleport(w, to.x + ox, to.y, to.z + oz, Set.of(), ayaw, 0, false);
                p.fallDistance = 0;
                k++;
            }
            w.playSound(null, to.x, to.y, to.z, SoundEvents.ENTITY_ENDERMAN_TELEPORT, net.minecraft.sound.SoundCategory.PLAYERS, 0.8f, 1.2f);
        }

        // ---- start / end

        void start() {
            place();
            JsonObject chr = CHARACTERS.get(prog(lead()).character);
            for (ServerPlayerEntity p : players()) setUp(p);
            tpAll(new Vec3d(ax, ay, az));
            for (ServerPlayerEntity p : players()) {
                title(p, Text.literal("Chapter " + (CHAPTERS.indexOf(ch) + 1)).formatted(Formatting.GOLD), Text.literal(s(ch, "title", "")).formatted(Formatting.YELLOW));
                Msg.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 0.8f);
            }
            all(Text.literal("━━ " + s(ch, "arc", "") + " ━━").formatted(Formatting.DARK_PURPLE));
            all(Text.literal("You are " + me + (chr != null && !s(chr, "id", "me").equals("me") ? " (" + s(chr, "about", "") + ")" : "") + ". Party: " + players().size()
                + ". Type /story quit to stop.").formatted(Formatting.GRAY));
            wait = 50;
        }

        /** Gives the character's kit to someone who plays as a hero (their own items are kept safe). */
        void setUp(ServerPlayerEntity p) {
            home.putIfAbsent(p.getUuid(), fun.kuzeyarcade.fracture.Data.Loc.of(p));
            String cid = prog(p).character;
            JsonObject c = CHARACTERS.get(cid);
            if (c == null || cid.equals("me")) return;
            String chKit = null;
            JsonObject kits = c.has("chapterKits") ? c.getAsJsonObject("chapterKits") : null;
            if (kits != null && kits.has(s(ch, "id", ""))) chKit = kitId(kits.get(s(ch, "id", "")).getAsString());
            if (chKit == null) for (String k : list(c, "kits")) { chKit = kitId(k); if (chKit != null) break; }
            if (chKit == null) return;
            saveInventory(p);
            Kits.Kit k = Kits.get(chKit);
            p.getInventory().clear();
            if (k.pack) UnstableKits.give(p, k); else for (ItemStack it : Kits.items(k)) Economy.give(p, it.copy());
            // keep the top row of the inventory free for story items (quests give you things)
            for (int slot = 27; slot < 36; slot++) p.getInventory().setStack(slot, ItemStack.EMPTY);
            p.currentScreenHandler.sendContentUpdates();
            p.setHealth(p.getMaxHealth());
            p.getHungerManager().setFoodLevel(20);
        }

        void join(ServerPlayerEntity p) {
            if (!members.add(p.getUuid())) return;
            setUp(p);
            Vec3d at = lead() != null ? lead().getEntityPos() : new Vec3d(ax, ay, az);
            p.teleport(w, at.x, at.y, at.z, Set.of(), ayaw, 0, false);
            if (bar != null) bar.addPlayer(p);
            all(Msg.good(p.getName().getString() + " joined the story!"));
        }

        void leave(ServerPlayerEntity p, boolean quitting) {
            net.minecraft.world.GameMode m = modes.remove(p.getUuid());
            if (m != null) p.changeGameMode(m);
            fallen.remove(p.getUuid());
            members.remove(p.getUuid());
            if (bar != null) bar.removePlayer(p);
            if (!p.isDisconnected()) { restoreInventory(p); goHome(p); }
            if (members.isEmpty() || p.getUuid().equals(leader) && quitting && players().isEmpty()) finish(false, null);
        }

        void finish(boolean won, String ending) {
            SESSIONS.remove(this);
            wakeUp();
            clear(enemies); clear(allies);
            if (bar != null) { bar.clearPlayers(); bar = null; }
            for (ServerPlayerEntity p : players()) {
                if (won) {
                    Progress pr = prog(p);
                    if (!pr.done.contains(s(ch, "id", ""))) { pr.done.add(s(ch, "id", "")); Economy.add(p, i(ch, "coins", 150), "finished a story chapter"); }
                    pr.flags.addAll(flags);
                    title(p, Text.literal("Chapter complete!").formatted(Formatting.GREEN), Text.literal(ending == null ? s(ch, "title", "") : ending).formatted(Formatting.YELLOW));
                    Msg.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.2f);
                }
                restoreInventory(p);
                if (!won) goHome(p);
            }
            if (won) {
                server.execute(() -> { for (ServerPlayerEntity p : players()) goHome(p); }); // after the title shows
                int n = CHAPTERS.indexOf(ch);
                if (n + 1 < CHAPTERS.size()) all(Text.literal("▶ Next: Chapter " + (n + 2) + " - " + s(CHAPTERS.get(n + 1), "title", "") + "  ")
                    .formatted(Formatting.AQUA).append(button("[Play]", "/story play " + s(CHAPTERS.get(n + 1), "id", ""), Formatting.GREEN)));
                else all(Text.literal("You finished the whole story! Thanks for playing.").formatted(Formatting.GOLD));
            }
            save();
        }

        void clear(List<Entity> l) { for (Entity e : l) { OURS.remove(e.getUuid()); if (!e.isRemoved()) e.discard(); } l.clear(); }

        // ---- deaths

        boolean fighting, retryTp;
        Vec3d fightPos;
        final Set<UUID> fallen = new HashSet<>();
        final Map<UUID, net.minecraft.world.GameMode> modes = new HashMap<>();
        /** Where everyone was before the chapter: they go back there at the end. */
        final Map<UUID, fun.kuzeyarcade.fracture.Data.Loc> home = new HashMap<>();
        void goHome(ServerPlayerEntity p) {
            fun.kuzeyarcade.fracture.Data.Loc l = home.remove(p.getUuid());
            if (l != null && !p.isDisconnected()) fun.kuzeyarcade.fracture.smp.Teleports.now(p, l, "where you were");
        }
        void knockedOut(ServerPlayerEntity p) {
            p.setHealth(p.getMaxHealth());
            p.getHungerManager().setFoodLevel(20);
            p.clearStatusEffects();
            p.setFireTicks(0);
            p.fallDistance = 0;
            if (!fighting) { // not in a fight (a fall, lava...): just back to the group
                ServerPlayerEntity o = null;
                for (ServerPlayerEntity x : players()) if (x != p) { o = x; break; }
                Vec3d to = o != null ? o.getEntityPos() : new Vec3d(ax, ay, az);
                p.teleport(w, to.x, to.y, to.z, Set.of(), ayaw, 0, false);
                p.sendMessage(Msg.bad("You were knocked out! Back on your feet."), false);
                return;
            }
            fallen.add(p.getUuid());
            modes.putIfAbsent(p.getUuid(), p.interactionManager.getGameMode());
            p.changeGameMode(net.minecraft.world.GameMode.SPECTATOR);
            all(Msg.bad(p.getName().getString() + " was knocked out!"));
            boolean anyUp = false;
            for (ServerPlayerEntity x : players()) if (!fallen.contains(x.getUuid())) anyUp = true;
            if (!anyUp) { // everyone is down: try the fight again
                all(Msg.bad("Your party was knocked out! The fight starts again in a moment..."));
                clear(enemies);
                fighting = false; waiting = false;
                if (bar != null) { bar.clearPlayers(); bar = null; }
                pc = checkpoint; wait = 100; retryTp = true;
            }
        }
        /** Everyone who was knocked out stands up again. */
        void wakeUp() {
            for (ServerPlayerEntity p : players()) {
                net.minecraft.world.GameMode m = modes.remove(p.getUuid());
                if (m != null) p.changeGameMode(m);
            }
            fallen.clear(); modes.clear();
        }

        // ---- running the steps

        void tick() {
            if (players().isEmpty()) { finish(false, null); return; }
            if (wait > 0) { wait--; return; }
            if (waiting) { stepTicks++; if (!check()) return; waiting = false; pc++; }
            for (int guard = 0; guard < 50 && !waiting && wait == 0; guard++) {
                if (pc >= steps.size()) { finish(true, null); return; }
                run(steps.get(pc).getAsJsonObject());
                if (!SESSIONS.contains(this)) return;
                if (!waiting) pc++;
            }
        }

        int find(String label) {
            for (int k = 0; k < steps.size(); k++) { JsonObject o = steps.get(k).getAsJsonObject(); if (s(o, "t", "").equals("label") && s(o, "id", "").equals(label)) return k; }
            return -1;
        }
        void jump(String label) { int k = find(label); if (k >= 0) pc = k; }

        /** Runs one step. Sets waiting=true if the step has to wait for something. */
        void run(JsonObject st) {
            stepTicks = 0;
            switch (s(st, "t", "")) {
                case "say" -> {
                    String who = s(st, "who", "");
                    if (hero != null && who.equalsIgnoreCase(hero)) who = stand;
                    String text = fill(s(st, "text", ""));
                    Formatting col = Formatting.byName(s(st, "color", "white"));
                    MutableText line = who.isEmpty() ? Text.literal(text).formatted(Formatting.GRAY, Formatting.ITALIC)
                        : Text.literal(fill(who) + ": ").formatted(who.equals("{me}") ? Formatting.AQUA : col == null ? Formatting.YELLOW : col).append(Text.literal(text).formatted(Formatting.WHITE));
                    all(line);
                    wait = Math.max(30, Math.min(140, text.length() * 2));
                }
                case "title" -> { for (ServerPlayerEntity p : players()) title(p, Text.literal(fill(s(st, "text", ""))).formatted(Formatting.GOLD), Text.literal(fill(s(st, "sub", ""))).formatted(Formatting.YELLOW)); wait = 50; }
                case "wait" -> wait = i(st, "s", 2) * 20;
                case "label", "note" -> { }
                case "goto" -> { jump(s(st, "id", "")); }
                case "set" -> flags.add(s(st, "flag", ""));
                case "unset" -> flags.remove(s(st, "flag", ""));
                case "if" -> { boolean has = flags.contains(s(st, "flag", "")); if (has != st.has("not")) jump(s(st, "goto", "")); }
                case "checkpoint" -> checkpoint = pc;
                case "tp" -> { tpAll(point(st)); wait = 10; }
                case "give" -> {
                    Item it = Registries.ITEM.get(Identifier.of(s(st, "item", "minecraft:bread")));
                    for (ServerPlayerEntity p : players()) Economy.give(p, new ItemStack(it, i(st, "n", 1)));
                }
                case "heal" -> { for (ServerPlayerEntity p : players()) { p.setHealth(p.getMaxHealth()); p.getHungerManager().setFoodLevel(20); } }
                case "sound" -> { for (ServerPlayerEntity p : players()) Msg.sound(p, Registries.SOUND_EVENT.get(Identifier.of(s(st, "id", "minecraft:entity.lightning_bolt.thunder"))), 1f, 1f); }
                case "strike" -> {
                    Vec3d at = point(st);
                    OrbitalType type = OrbitalType.valueOf(s(st, "type", "ORBITAL").toUpperCase(Locale.ROOT));
                    OrbitalSettings set = new OrbitalSettings();
                    if (st.has("shot")) set.shot = s(st, "shot", "NUKE");
                    ServerPlayerEntity l = lead();
                    OrbitalManager.safeZone(at.x, at.z, 60, 40); // a story strike never breaks the builds
                    String err = OrbitalManager.fire(w, l, type, set, at, null, true);
                    if (err != null) FractureSMP.LOG.warn("Story strike: {}", err);
                }
                case "ally" -> {
                    for (int k = 0; k < i(st, "n", 1); k++) {
                        BotEntity b = spawn(st, lead() != null ? lead().getEntityPos() : new Vec3d(ax, ay, az), "story_" + leader.toString().substring(0, 6), BotMode.FOLLOW);
                        if (b != null) { b.follow = leader; b.owner = leader; allies.add(b); }
                    }
                    if (!st.has("quiet")) all(Text.literal("+ " + fill(npc(s(st, "name", "Ally"))) + " joins you").formatted(Formatting.GREEN));
                }
                case "dismiss" -> clear(allies);
                case "fight" -> {
                    checkpoint = st.has("noCheckpoint") ? checkpoint : pc;
                    int party = Math.max(1, players().size());
                    wakeUp();
                    if (retryTp && fightPos != null) { tpAll(fightPos); for (ServerPlayerEntity p : players()) { p.setHealth(p.getMaxHealth()); setUp(p); } retryTp = false; }
                    Vec3d c = retryTp || fightPos == null || !st.has("again") ? (lead() != null ? lead().getEntityPos() : new Vec3d(ax, ay, az)) : fightPos;
                    fightPos = c;
                    String team = s(st, "team", "red");
                    for (JsonElement e : st.getAsJsonArray("enemies")) {
                        JsonObject en = e.getAsJsonObject();
                        int n = i(en, "n", 1);
                        if (!en.has("boss")) n = n + (party - 1) * n / 2;
                        for (int k = 0; k < n; k++) {
                            BotEntity b = spawn(en, c, team, BotMode.FIGHT);
                            if (b == null) continue;
                            if (en.has("hp")) { b.getAttributeInstance(EntityAttributes.MAX_HEALTH).setBaseValue(i(en, "hp", 20) * (1 + 0.5 * (party - 1))); b.setHealth(b.getMaxHealth()); }
                            enemies.add(b);
                        }
                    }
                    fightTotal = enemies.size();
                    bar = new ServerBossBar(Text.literal(fill(s(st, "name", "Fight"))), BossBar.Color.RED, BossBar.Style.NOTCHED_10);
                    for (ServerPlayerEntity p : players()) bar.addPlayer(p);
                    fighting = true; fallen.clear();
                    if (st.has("say")) all(Text.literal("⚔ " + fill(s(st, "say", ""))).formatted(Formatting.RED));
                    waiting = true;
                }
                case "reach", "collect", "choice", "kill" -> {
                    if (s(st, "t", "").equals("choice")) {
                        choiceOpts = st.getAsJsonArray("opts");
                        all(Text.literal("❓ " + fill(s(st, "q", "What do you do?"))).formatted(Formatting.GOLD, Formatting.BOLD));
                        int k = 1;
                        for (JsonElement e : choiceOpts) {
                            all(Text.literal("   ").append(button("[" + k + "] " + fill(s(e.getAsJsonObject(), "text", "")), "/story choose " + k, Formatting.AQUA)));
                            k++;
                        }
                        all(Text.literal("   (click one, or type /story choose <number>)").formatted(Formatting.DARK_GRAY));
                        for (ServerPlayerEntity p : players()) Msg.sound(p, SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), 0.8f, 1.4f);
                    } else if (st.has("hint")) all(Text.literal("➤ " + fill(s(st, "hint", ""))).formatted(Formatting.GREEN));
                    waiting = true;
                }
                case "end" -> finish(true, st.has("text") ? fill(s(st, "text", "")) : null);
                default -> FractureSMP.LOG.warn("Story: unknown step {}", s(st, "t", "?"));
            }
        }

        /** Is the waiting step finished? */
        boolean check() {
            JsonObject st = steps.get(pc).getAsJsonObject();
            switch (s(st, "t", "")) {
                case "fight" -> {
                    enemies.removeIf(e -> e.isRemoved() || !e.isAlive());
                    if (bar != null) { bar.setPercent(fightTotal == 0 ? 0 : enemies.size() / (float) fightTotal); bar.setName(Text.literal(fill(s(st, "name", "Fight")) + " - " + enemies.size() + " left")); }
                    // enemies that got lost far away walk back (or are pulled back) to the fight
                    if (stepTicks % 100 == 0 && lead() != null) for (Entity e : enemies) if (e.squaredDistanceTo(lead()) > 64 * 64) e.requestTeleport(lead().getX() + 8, lead().getY(), lead().getZ() + 8);
                    if (!enemies.isEmpty()) return false;
                    fighting = false;
                    if (bar != null) { bar.clearPlayers(); bar = null; }
                    Vec3d back = lead() != null && !fallen.contains(lead().getUuid()) ? lead().getEntityPos() : fightPos;
                    for (ServerPlayerEntity p : players()) if (fallen.contains(p.getUuid()) && back != null) p.teleport(w, back.x, back.y, back.z, Set.of(), p.getYaw(), 0, false);
                    wakeUp();
                    all(Text.literal("✔ " + fill(s(st, "win", "You won the fight!"))).formatted(Formatting.GREEN));
                    for (ServerPlayerEntity p : players()) Msg.sound(p, SoundEvents.ENTITY_PLAYER_LEVELUP, 0.8f, 1f);
                    wait = 30;
                    return true;
                }
                case "reach" -> {
                    Vec3d to = point(st);
                    double r = i(st, "r", 4);
                    for (ServerPlayerEntity p : players()) {
                        double d = Math.sqrt(p.squaredDistanceTo(to.x, p.getY(), to.z));
                        if (d <= r) { all(Text.literal("✔ " + p.getName().getString() + " made it.").formatted(Formatting.GREEN)); return true; }
                        if (stepTicks % 10 == 0) p.sendMessage(Text.literal("➤ " + fill(s(st, "hint", "Go to the marker")) + "  (" + (int) d + " blocks)").formatted(Formatting.GREEN), true);
                    }
                    if (stepTicks % 5 == 0) w.spawnParticles(ParticleTypes.END_ROD, to.x, to.y + 1 + (stepTicks % 40) / 4.0, to.z, 3, 0.2, 0.3, 0.2, 0.01);
                    if (stepTicks > 20 * 600 && players().size() > 0) { tpAll(to); return true; } // 10 minutes: help them along
                    return false;
                }
                case "collect" -> {
                    Item it = Registries.ITEM.get(Identifier.of(s(st, "item", "minecraft:dirt")));
                    int need = i(st, "n", 1);
                    for (ServerPlayerEntity p : players()) {
                        int have = p.getInventory().count(it);
                        if (stepTicks % 20 == 0) p.sendMessage(Text.literal("➤ " + fill(s(st, "hint", "Find it")) + "  (" + Math.min(have, need) + "/" + need + ")").formatted(Formatting.GREEN), true);
                        if (have >= need) { all(Text.literal("✔ Got it!").formatted(Formatting.GREEN)); return true; }
                    }
                    return false;
                }
                case "choice" -> { return false; } // /story choose moves on
                case "kill" -> { return true; }
                default -> { return true; }
            }
        }

        void choose(ServerPlayerEntity p, int n) {
            if (!waiting || choiceOpts == null || n < 1 || n > choiceOpts.size()) { p.sendMessage(Msg.bad("There is nothing to choose right now."), false); return; }
            JsonObject o = choiceOpts.get(n - 1).getAsJsonObject();
            choiceOpts = null;
            all(Text.literal(p.getName().getString() + " chose: " + fill(s(o, "text", ""))).formatted(Formatting.GOLD));
            for (String f : list(o, "set")) flags.add(f);
            waiting = false;
            if (o.has("goto")) { jump(s(o, "goto", "")); pc++; } // the label itself is skipped
            else pc++;
            wait = 10;
        }

        BotEntity spawn(JsonObject en, Vec3d near, String team, BotMode mode) {
            BotEntity bot = ModEntities.BOT.create(w, SpawnReason.EVENT);
            if (bot == null) return null;
            Random r = w.getRandom();
            BlockPos at = null;
            double min = mode == BotMode.FOLLOW ? 2 : i(en, "near", 9), max = mode == BotMode.FOLLOW ? 4 : i(en, "far", 16);
            for (int t = 0; t < 20 && at == null; t++) {
                double ang = r.nextDouble() * Math.PI * 2, d = min + r.nextDouble() * (max - min);
                int x = (int) Math.floor(near.x + Math.cos(ang) * d), z = (int) Math.floor(near.z + Math.sin(ang) * d);
                at = UnstableBuilds.standOn(w, x, z, (int) near.y + 6, (int) near.y - 8);
            }
            if (at == null) at = BlockPos.ofFloored(near);
            bot.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, r.nextFloat() * 360f, 0);
            String raw = s(en, "name", "Soldier"), name = npc(raw);
            List<String> kits = list(en, "kit");
            if (!name.equals(raw)) kits = List.of(stand.equals("Eggchan") ? "eggchan" : "Jaden_MAN");
            bot.setBotName(BotManager.get(name) == null ? name : BotManager.uniqueName(name));
            BotDifficulty d;
            try { d = BotDifficulty.valueOf(s(en, "diff", "NORMAL").toUpperCase(Locale.ROOT)); } catch (Exception e) { d = BotDifficulty.NORMAL; }
            bot.applyDifficulty(d, true);
            bot.setSkin(s(en, "skin", "auto"));
            bot.setTeam(team);
            bot.mode = mode;
            for (String k : kits) { String id = kitId(k); if (id != null && Kits.get(id).pack) { bot.kit = id; bot.equipGear(); break; } }
            for (EquipmentSlot sl : EquipmentSlot.values()) bot.setEquipmentDropChance(sl, 0f);
            bot.addCommandTag(TAG);
            OURS.add(bot.getUuid());
            w.spawnEntity(bot);
            BotManager.onLoad(bot);
            return bot;
        }
    }

    static void title(ServerPlayerEntity p, Text t, Text sub) {
        p.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 50, 15));
        p.networkHandler.sendPacket(new SubtitleS2CPacket(sub));
        p.networkHandler.sendPacket(new TitleS2CPacket(t));
    }

    static MutableText button(String label, String cmd, Formatting color) {
        return Text.literal(label).styled(st -> st.withColor(color).withUnderline(true)
            .withClickEvent(new ClickEvent.RunCommand(cmd)).withHoverEvent(new HoverEvent.ShowText(Text.literal(cmd))));
    }

    static void tick(MinecraftServer server) {
        for (Session s : new ArrayList<>(SESSIONS)) {
            try { s.tick(); } catch (Exception e) { FractureSMP.LOG.error("Story step failed", e); s.all(Msg.bad("Something went wrong in the story. Ending the chapter.")); s.finish(false, null); }
        }
    }

    // ------------------------------------------------------------ commands

    static void register(CommandDispatcher<ServerCommandSource> d) {
        d.register(literal("story")
            .executes(c -> { menu(c.getSource().getPlayerOrThrow()); return 1; })
            .then(literal("chapters").executes(c -> { menu(c.getSource().getPlayerOrThrow()); return 1; }))
            .then(literal("characters").executes(c -> { characters(c.getSource().getPlayerOrThrow()); return 1; }))
            .then(literal("character").then(argument("id", StringArgumentType.word()).suggests((c, sb) -> { CHARACTERS.keySet().forEach(sb::suggest); return sb.buildFuture(); })
                .executes(c -> {
                    ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                    String id = StringArgumentType.getString(c, "id").toLowerCase(Locale.ROOT);
                    if (!CHARACTERS.containsKey(id)) { Msg.bad(c.getSource(), "No character called " + id + ". Try /story characters"); return 0; }
                    if (of(p) != null) { Msg.bad(c.getSource(), "Finish or quit this chapter first."); return 0; }
                    prog(p).character = id; save();
                    Msg.good(c.getSource(), "You will play as " + charName(id, p) + ".");
                    return 1;
                })))
            .then(literal("play").then(argument("id", StringArgumentType.word()).suggests((c, sb) -> { for (JsonObject ch : CHAPTERS) sb.suggest(s(ch, "id", "")); return sb.buildFuture(); })
                .executes(c -> play(c.getSource().getPlayerOrThrow(), StringArgumentType.getString(c, "id")))))
            .then(literal("choose").then(argument("n", IntegerArgumentType.integer(1, 9)).executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                Session s = of(p);
                if (s == null) { Msg.bad(c.getSource(), "You are not in a story."); return 0; }
                s.choose(p, IntegerArgumentType.getInteger(c, "n"));
                return 1;
            })))
            .then(literal("join").then(argument("player", StringArgumentType.word()).executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                ServerPlayerEntity other = c.getSource().getServer().getPlayerManager().getPlayer(StringArgumentType.getString(c, "player"));
                Session s = other == null ? null : of(other);
                if (s == null) { Msg.bad(c.getSource(), "That player is not playing a story."); return 0; }
                if (of(p) != null || Simulator.of(p) != null) { Msg.bad(c.getSource(), "You are already in a story or a fight."); return 0; }
                s.join(p); return 1;
            })))
            .then(literal("quit").executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                Session s = of(p);
                if (s == null) { Msg.bad(c.getSource(), "You are not in a story."); return 0; }
                s.all(Msg.ok(p.getName().getString() + " left the story."));
                s.leave(p, true);
                return 1;
            }))
            .then(literal("reset").executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                if (of(p) != null) { Msg.bad(c.getSource(), "Quit the chapter first."); return 0; }
                Progress pr = prog(p); pr.done.clear(); pr.flags.clear(); save();
                Msg.good(c.getSource(), "Your story progress was reset."); return 1;
            })));
    }

    static int play(ServerPlayerEntity p, String id) {
        JsonObject ch = chapter(id);
        if (ch == null) { p.sendMessage(Msg.bad("No chapter called " + id), false); return 0; }
        if (of(p) != null) { p.sendMessage(Msg.bad("You are already in a story. /story quit to stop."), false); return 0; }
        if (Simulator.of(p) != null) { p.sendMessage(Msg.bad("You are in a simulator fight. /simulate leave first."), false); return 0; }
        if (!unlocked(p, CHAPTERS.indexOf(ch))) { p.sendMessage(Msg.bad("Finish the chapter before this one first."), false); return 0; }
        Session s = new Session(p.getEntityWorld().getServer(), ch, p);
        // friends standing near you come along
        for (ServerPlayerEntity o : p.getEntityWorld().getServer().getPlayerManager().getPlayerList())
            if (o != p && of(o) == null && Simulator.of(o) == null && o.getEntityWorld() == p.getEntityWorld() && o.squaredDistanceTo(p) < 24 * 24 && !o.isSpectator()) s.members.add(o.getUuid());
        SESSIONS.add(s);
        s.start();
        // tell everyone else they can join
        for (ServerPlayerEntity o : p.getEntityWorld().getServer().getPlayerManager().getPlayerList())
            if (of(o) == null) o.sendMessage(Msg.info(p.getName().getString() + " started story chapter \"" + s(ch, "title", "") + "\". ").copy()
                .append(button("[Join]", "/story join " + p.getName().getString(), Formatting.GREEN)), false);
        return 1;
    }

    static void menu(ServerPlayerEntity p) {
        Progress pr = prog(p);
        p.sendMessage(Text.literal("━━━━ ✦ Unstable Story ✦ ━━━━").formatted(Formatting.GOLD, Formatting.BOLD), false);
        p.sendMessage(Text.literal("You play as: ").formatted(Formatting.GRAY).append(Text.literal(charName(pr.character, p)).formatted(Formatting.AQUA))
            .append(Text.literal("  ")).append(button("[Change]", "/story characters", Formatting.YELLOW)), false);
        for (int k = 0; k < CHAPTERS.size(); k++) {
            JsonObject ch = CHAPTERS.get(k);
            boolean done = pr.done.contains(s(ch, "id", "")), open = unlocked(p, k);
            MutableText line = Text.literal((done ? " ✔ " : open ? " ▶ " : " 🔒 ") + (k + 1) + ". " + s(ch, "title", "")).formatted(done ? Formatting.GREEN : open ? Formatting.WHITE : Formatting.DARK_GRAY)
                .append(Text.literal("  " + s(ch, "arc", "")).formatted(Formatting.DARK_GRAY));
            if (open) line.append(Text.literal(" ")).append(button(done ? "[Replay]" : "[Play]", "/story play " + s(ch, "id", ""), Formatting.GREEN));
            p.sendMessage(line, false);
        }
        p.sendMessage(Text.literal("Friends near you join when you press Play. Others can click Join.").formatted(Formatting.DARK_GRAY), false);
    }

    static void characters(ServerPlayerEntity p) {
        p.sendMessage(Text.literal("━━ Who do you want to be? ━━").formatted(Formatting.GOLD, Formatting.BOLD), false);
        for (JsonObject c : CHARACTERS.values()) {
            String id = s(c, "id", "");
            p.sendMessage(Text.literal(" ").append(button("[" + charName(id, p) + "]", "/story character " + id, Formatting.AQUA))
                .append(Text.literal("  " + s(c, "about", "")).formatted(Formatting.GRAY)), false);
        }
        p.sendMessage(Text.literal("Playing as a hero gives you their gear for the chapter. Your own items come back after.").formatted(Formatting.DARK_GRAY), false);
    }

    /** For the menu (Story tab). */
    public static Map<String, Object> menuData(ServerPlayerEntity p) {
        Map<String, Object> m = new LinkedHashMap<>();
        Progress pr = prog(p);
        m.put("character", pr.character);
        m.put("characterName", charName(pr.character, p));
        List<Map<String, Object>> chars = new ArrayList<>();
        for (JsonObject c : CHARACTERS.values()) chars.add(Map.of("id", s(c, "id", ""), "name", charName(s(c, "id", ""), p), "about", s(c, "about", "")));
        m.put("characters", chars);
        List<Map<String, Object>> chs = new ArrayList<>();
        for (int k = 0; k < CHAPTERS.size(); k++) {
            JsonObject ch = CHAPTERS.get(k);
            chs.add(Map.of("id", s(ch, "id", ""), "title", s(ch, "title", ""), "arc", s(ch, "arc", ""), "about", s(ch, "about", ""),
                "done", pr.done.contains(s(ch, "id", "")), "open", unlocked(p, k)));
        }
        m.put("chapters", chs);
        m.put("playing", of(p) != null);
        m.put("fights", Simulator.menuData(p));
        m.put("inFight", Simulator.of(p) != null);
        return m;
    }
}

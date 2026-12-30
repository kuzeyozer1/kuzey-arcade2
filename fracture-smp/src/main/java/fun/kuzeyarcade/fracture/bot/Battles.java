package fun.kuzeyarcade.fracture.bot;

import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.ModEntities;
import fun.kuzeyarcade.fracture.Msg;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.util.*;

/**
 * Army battles: /bot battle 20 sword archer spawns two armies (Red and Blue) in front of you that fight each other.
 * A boss bar counts who is left; when one army is gone the other wins. Battle bots leave players alone unless hit,
 * all keep thinking (the lag stopper doesn't pause them) and vanish when the battle ends.
 */
public final class Battles {
    private Battles() {}

    public static final List<String> CLASSES = List.of("sword", "archer", "mace", "spear", "axe", "knight", "elytra", "mixed");

    static final class Battle {
        final String id;
        final ServerWorld world;
        final Vec3d center;
        final ServerBossBar bar = new ServerBossBar(Text.literal("Battle"), BossBar.Color.PURPLE, BossBar.Style.NOTCHED_10);
        final int perSide;
        int endIn = -1, age;
        String winner;
        Battle(String id, ServerWorld world, Vec3d center, int perSide) { this.id = id; this.world = world; this.center = center; this.perSide = perSide; }
    }

    static Battle current;
    /** How the last battle ended, for the menu ("Red won with 5 left"). */
    static String lastResult = "";

    public static boolean active(String id) { return current != null && current.id.equals(id); }
    public static boolean running() { return current != null; }

    /** Start a battle in front of the player. Returns a message for them. */
    public static String start(ServerPlayerEntity by, int perSide, String red, String blue, BotDifficulty d) {
        if (current != null) return "A battle is already going on. /bot battle stop ends it.";
        perSide = Math.max(1, Math.min(perSide, Config.I.battleMaxPerSide));
        ServerWorld w = (ServerWorld) by.getEntityWorld();
        Vec3d look = by.getRotationVec(1f).multiply(1, 0, 1);
        if (look.lengthSquared() < 1e-4) look = new Vec3d(0, 0, 1);
        Vec3d f = look.normalize(), r = new Vec3d(-f.z, 0, f.x);
        Vec3d center = by.getEntityPos().add(f.multiply(16));
        Battle b = new Battle("b" + System.currentTimeMillis(), w, center, perSide);
        current = b;
        spawnArmy(b, "red", red, d, center.subtract(f.multiply(9)), f, r);
        spawnArmy(b, "blue", blue, d, center.add(f.multiply(9)), f.negate(), r.negate());
        w.playSound(null, center.x, center.y, center.z, SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.HOSTILE, 4f, 1f);
        for (ServerPlayerEntity p : nearby(b)) {
            p.networkHandler.sendPacket(new TitleS2CPacket(Text.literal("⚔ BATTLE!").formatted(Formatting.GOLD, Formatting.BOLD)));
            p.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal(perSide + " " + red + " ").formatted(Formatting.RED)
                .append(Text.literal("vs ").formatted(Formatting.GRAY)).append(Text.literal(perSide + " " + blue).formatted(Formatting.AQUA))));
        }
        return "Battle started: " + perSide + " " + red + " (red) vs " + perSide + " " + blue + " (blue). /bot battle stop to end it.";
    }

    static void spawnArmy(Battle b, String team, String cls, BotDifficulty d, Vec3d front, Vec3d facing, Vec3d right) {
        int perRow = Math.min(10, b.perSide);
        float yaw = (float) (Math.toDegrees(Math.atan2(-facing.x, facing.z)));
        Random rnd = new Random();
        for (int i = 0; i < b.perSide; i++) {
            int row = i / perRow, col = i % perRow;
            double side = (col - (perRow - 1) / 2.0) * 1.8;
            Vec3d at = front.add(right.multiply(side)).subtract(facing.multiply(row * 2.0));
            int x = (int) Math.floor(at.x), z = (int) Math.floor(at.z);
            int y = b.world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
            BotEntity bot = ModEntities.BOT.create(b.world, SpawnReason.MOB_SUMMONED);
            if (bot == null) continue;
            bot.refreshPositionAndAngles(x + 0.5, y, z + 0.5, yaw, 0);
            bot.setHeadYaw(yaw);
            bot.setBotName(BotManager.uniqueName(team.equals("red") ? "Red" : "Blue"));
            bot.applyDifficulty(d, true);
            String c = cls.equals("mixed") ? pickMixed(rnd) : cls;
            gear(bot, c, d);
            bot.setSkin(team.equals("red") ? "fracture_crimson" : "fracture_neon");
            bot.setTeam(team);
            bot.battle = b.id;
            bot.gapples = Math.min(bot.gapples, 1);
            bot.mode = BotMode.FIGHT;
            b.world.spawnEntity(bot);
            BotManager.onLoad(bot);
        }
        b.world.spawnParticles(ParticleTypes.REVERSE_PORTAL, front.x, front.y + 1, front.z, 80, 4, 1, 4, 0.1);
    }

    static String pickMixed(Random r) {
        int n = r.nextInt(10);
        return n < 4 ? "sword" : n < 6 ? "archer" : n < 8 ? "spear" : n < 9 ? "mace" : "elytra";
    }

    /** Weapon and armour for a class (stronger metal for harder bots). */
    static void gear(BotEntity bot, String cls, BotDifficulty d) {
        String metal = switch (d) { case EASY -> "iron"; case NORMAL -> "iron"; case HARD -> "diamond"; case INSANE -> "netherite"; };
        bot.kit = "";
        bot.style = cls.equals("elytra") ? BotStyle.ELYTRA_MACE : BotStyle.AUTO;
        switch (cls) {
            case "elytra" -> { bot.weapon = metal + "_sword"; bot.armor = metal; }
            case "archer" -> { bot.weapon = "bow"; bot.armor = d == BotDifficulty.INSANE ? "diamond" : "chain"; }
            case "mace" -> { bot.weapon = "mace"; bot.armor = metal; }
            case "spear" -> { bot.weapon = metal + "_spear"; bot.armor = d == BotDifficulty.EASY ? "chain" : "iron"; }
            case "axe" -> { bot.weapon = metal + "_axe"; bot.armor = metal; }
            case "knight" -> { bot.weapon = metal + "_sword"; bot.armor = d == BotDifficulty.EASY ? "iron" : d == BotDifficulty.INSANE ? "netherite" : "diamond"; }
            default -> { bot.weapon = metal + "_sword"; bot.armor = d == BotDifficulty.EASY ? "leather" : "iron"; }
        }
        bot.equipGear();
    }

    /** The closest living bot on the other side. */
    static LivingEntity nearestEnemy(BotEntity me, ServerWorld w) {
        BotEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (BotEntity o : BotManager.all()) {
            if (o == me || o.isRemoved() || !o.isAlive() || !o.battle.equals(me.battle) || o.team().equals(me.team()) || o.getEntityWorld() != w) continue;
            double d = me.squaredDistanceTo(o);
            if (d < bestD) { bestD = d; best = o; }
        }
        return best;
    }

    static int alive(Battle b, String team) {
        int n = 0;
        for (BotEntity o : BotManager.all()) if (!o.isRemoved() && o.isAlive() && o.battle.equals(b.id) && o.team().equals(team)) n++;
        return n;
    }

    static List<ServerPlayerEntity> nearby(Battle b) {
        List<ServerPlayerEntity> l = new ArrayList<>();
        for (ServerPlayerEntity p : b.world.getPlayers()) if (p.squaredDistanceTo(b.center) < 128 * 128) l.add(p);
        return l;
    }

    public static void tick(MinecraftServer server) {
        Battle b = current;
        if (b == null) return;
        b.age++;
        if (b.endIn >= 0) {
            if (--b.endIn <= 0) stop(server);
            return;
        }
        if (b.age % 10 != 0) return;
        int red = alive(b, "red"), blue = alive(b, "blue");
        b.bar.setName(Text.literal("⚔ Red " + red).formatted(Formatting.RED).append(Text.literal("  vs  ").formatted(Formatting.GRAY))
            .append(Text.literal("Blue " + blue).formatted(Formatting.AQUA)));
        b.bar.setPercent(red + blue == 0 ? 0.5f : red / (float) (red + blue));
        Set<ServerPlayerEntity> want = new HashSet<>(nearby(b));
        for (ServerPlayerEntity p : new ArrayList<>(b.bar.getPlayers())) if (!want.contains(p)) b.bar.removePlayer(p);
        for (ServerPlayerEntity p : want) b.bar.addPlayer(p);
        boolean timeUp = b.age > 20 * 60 * 6;
        if ((red == 0 || blue == 0) && b.age > 40 || timeUp) {
            b.winner = red == blue ? "nobody" : red > blue ? "red" : "blue";
            Text title = b.winner.equals("nobody") ? Text.literal("DRAW").formatted(Formatting.GRAY, Formatting.BOLD)
                : Text.literal(b.winner.toUpperCase() + " WINS!").formatted(b.winner.equals("red") ? Formatting.RED : Formatting.AQUA, Formatting.BOLD);
            for (ServerPlayerEntity p : want) {
                p.networkHandler.sendPacket(new TitleS2CPacket(title));
                p.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal((Math.max(red, blue)) + " bots left standing").formatted(Formatting.GRAY)));
                Msg.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            }
            for (BotEntity o : BotManager.all()) if (o.battle.equals(b.id) && o.isAlive())
                b.world.spawnParticles(ParticleTypes.TOTEM_OF_UNDYING, o.getX(), o.getY() + 1.2, o.getZ(), 12, 0.3, 0.6, 0.3, 0.3);
            lastResult = b.winner.equals("nobody") ? "Draw" : (b.winner.equals("red") ? "Red" : "Blue") + " won with " + Math.max(red, blue) + " left";
            fun.kuzeyarcade.fracture.FractureSMP.LOG.info("Bot battle over: {} (after {}s)", lastResult, b.age / 20);
            b.endIn = 20 * 8; // the winners cheer for 8 seconds, then everyone goes
        }
    }

    public static int stop(MinecraftServer server) {
        Battle b = current;
        if (b == null) return 0;
        current = null;
        b.bar.clearPlayers();
        int n = 0;
        for (BotEntity o : new ArrayList<>(BotManager.all())) if (o.battle.equals(b.id)) { o.discard(); n++; }
        return n;
    }

    /** For the menu: is a battle on, and the score. */
    public static Map<String, Object> info() {
        Map<String, Object> m = new LinkedHashMap<>();
        Battle b = current;
        m.put("on", b != null);
        if (b != null) { m.put("red", alive(b, "red")); m.put("blue", alive(b, "blue")); }
        m.put("max", Config.I.battleMaxPerSide);
        m.put("last", lastResult);
        return m;
    }
}

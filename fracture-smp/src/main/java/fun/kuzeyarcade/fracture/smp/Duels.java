package fun.kuzeyarcade.fracture.smp;

import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.bot.BotDifficulty;
import fun.kuzeyarcade.fracture.bot.BotEntity;
import fun.kuzeyarcade.fracture.bot.BotManager;
import fun.kuzeyarcade.fracture.bot.BotMode;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

import java.util.*;

/** /bot duel: a 1v1 against a bot with a countdown. */
public final class Duels {
    private Duels() {}
    record Duel(ServerPlayerEntity p, BotEntity b, int[] countdown) {}
    static final List<Duel> DUELS = new ArrayList<>();

    public static String start(ServerPlayerEntity p, BotDifficulty d, String weapon) {
        for (Duel du : DUELS) if (du.p == p) return "You are already in a duel.";
        Vec3d look = p.getRotationVec(1f);
        Vec3d at = p.getEntityPos().add(look.x * 7, 0, look.z * 7);
        BotEntity b;
        try {
            b = BotManager.summon(p.getEntityWorld(), at, p.getYaw() + 180, BotManager.uniqueName("Duel"), d, null);
        } catch (Exception e) { return e.getMessage(); }
        if (weapon != null) { b.weapon = weapon; b.equipGear(); }
        b.mode = BotMode.FREEZE;
        b.attackTarget = p.getUuid();
        p.setHealth(p.getMaxHealth());
        DUELS.add(new Duel(p, b, new int[]{60}));
        return null;
    }

    public static void tick(MinecraftServer server) {
        Iterator<Duel> it = DUELS.iterator();
        while (it.hasNext()) {
            Duel d = it.next();
            int[] c = d.countdown;
            if (c[0] > 0) {
                if (c[0] % 20 == 0) {
                    d.p.networkHandler.sendPacket(new TitleS2CPacket(Text.literal(String.valueOf(c[0] / 20)).formatted(Formatting.YELLOW, Formatting.BOLD)));
                    Msg.sound(d.p, SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), 1f, 1f);
                }
                if (--c[0] == 0) {
                    d.p.networkHandler.sendPacket(new TitleS2CPacket(Text.literal("FIGHT!").formatted(Formatting.RED, Formatting.BOLD)));
                    d.b.mode = BotMode.ATTACK;
                    d.b.setTarget(d.p);
                }
                continue;
            }
            if (!d.b.isAlive() || d.b.isRemoved()) {
                Economy.progress(d.p, "duel", 1);
                Economy.add(d.p, 30, "duel won");
                Msg.toast(d.p, "♛ Duel won!", "You beat " + d.b.botName + " (" + d.b.difficulty.name().toLowerCase() + ")", "minecraft:golden_sword");
                Data.I.stats(d.p.getUuid(), d.p.getName().getString()).eventsWon++;
                it.remove();
            } else if (!d.p.isAlive() || d.p.isRemoved()) {
                d.p.sendMessage(Msg.bad(d.b.botName + " won the duel. Try again with /bot duel!"), false);
                d.b.discard();
                it.remove();
            }
        }
    }
}

package fun.kuzeyarcade.fracturepaper;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.util.*;

/**
 * Op tools: World Edit (//set, //copy, //paste, //undo...), staff tools (mute, temp-ban, freeze, vanish,
 * staff mode) and a grief log with rollback. Everything is for ops only.
 */
public final class Tools implements Listener {

    static int maxBlocks() { return FracturePlugin.get().getConfig().getInt("world-edit.max-blocks", 200000); }

    // ================================================================ World Edit

    static NamespacedKey wandKey() { return new NamespacedKey(FracturePlugin.get(), "wand"); }

    static ItemStack wand() {
        ItemStack it = Gui.icon(Material.WOODEN_AXE, "<light_purple><b>Fracture Wand", "Left-click a block: corner 1", "Right-click a block: corner 2", "Then try //set stone");
        var meta = it.getItemMeta();
        meta.getPersistentDataContainer().set(wandKey(), PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(meta);
        return it;
    }

    static boolean isWand(ItemStack it) {
        return it != null && it.getType() == Material.WOODEN_AXE && it.hasItemMeta()
            && it.getItemMeta().getPersistentDataContainer().has(wandKey(), PersistentDataType.BYTE);
    }

    /** One block's state (with chest contents and sign text) so undo can put it back. */
    record Snap(Location at, BlockState state) {}
    /** A copied block, relative to where the player stood. */
    record Clip(int dx, int dy, int dz, BlockState state) {}

    static final class Sel {
        Location a, b;
        final Deque<List<Snap>> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
        List<Clip> clip = List.of();
    }
    static final Map<UUID, Sel> SEL = new HashMap<>();
    static Sel sel(Player p) { return SEL.computeIfAbsent(p.getUniqueId(), k -> new Sel()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void wandClick(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null || !isWand(e.getItem())) return;
        Player p = e.getPlayer();
        if (!p.isOp()) return;
        boolean left = e.getAction() == Action.LEFT_CLICK_BLOCK;
        if (!left && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        e.setCancelled(true);
        Location l = e.getClickedBlock().getLocation();
        Sel s = sel(p);
        if (left) s.a = l; else s.b = l;
        T.msg(p, "Corner " + (left ? 1 : 2) + " set to <white>" + l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ() + "</white>" + sizeText(s));
    }

    @EventHandler(ignoreCancelled = true)
    public void wandBreak(BlockBreakEvent e) { if (e.getPlayer().isOp() && isWand(e.getPlayer().getInventory().getItemInMainHand())) e.setCancelled(true); }

    static String sizeText(Sel s) {
        if (s.a == null || s.b == null || s.a.getWorld() != s.b.getWorld()) return "";
        return " <gray>(" + volume(s) + " blocks)";
    }

    static long volume(Sel s) {
        return (long) (Math.abs(s.a.getBlockX() - s.b.getBlockX()) + 1) * (Math.abs(s.a.getBlockY() - s.b.getBlockY()) + 1) * (Math.abs(s.a.getBlockZ() - s.b.getBlockZ()) + 1);
    }

    static String needSel(Player p) {
        Sel s = sel(p);
        if (s.a == null || s.b == null) return "Pick two corners first: //wand, then left- and right-click blocks.";
        if (s.a.getWorld() != s.b.getWorld() || s.a.getWorld() != p.getWorld()) return "Both corners must be in this world.";
        if (volume(s) > maxBlocks()) return "That's " + volume(s) + " blocks. The limit is " + maxBlocks() + ".";
        return null;
    }

    /** Every block in the selection, as long as the test says it should change. */
    static List<Block> blocks(Player p, java.util.function.Predicate<Block> keep) {
        Sel s = sel(p);
        World w = p.getWorld();
        int x1 = Math.min(s.a.getBlockX(), s.b.getBlockX()), x2 = Math.max(s.a.getBlockX(), s.b.getBlockX());
        int y1 = Math.max(w.getMinHeight(), Math.min(s.a.getBlockY(), s.b.getBlockY())), y2 = Math.min(w.getMaxHeight() - 1, Math.max(s.a.getBlockY(), s.b.getBlockY()));
        int z1 = Math.min(s.a.getBlockZ(), s.b.getBlockZ()), z2 = Math.max(s.a.getBlockZ(), s.b.getBlockZ());
        List<Block> out = new ArrayList<>();
        for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) {
            Block b = w.getBlockAt(x, y, z);
            boolean edgeX = x == x1 || x == x2, edgeY = y == y1 || y == y2, edgeZ = z == z1 || z == z2;
            if (keep.test(b) && (shape == null || shape.test(edgeX, edgeY, edgeZ))) out.add(b);
        }
        return out;
    }
    interface Shape { boolean test(boolean ex, boolean ey, boolean ez); }
    static Shape shape;

    /** Change blocks, remembering them for //undo. Chests are emptied first so nothing spills out. */
    static int apply(Player p, List<Block> list, java.util.function.Function<Block, BlockData> to) {
        List<Snap> snaps = new ArrayList<>(list.size());
        int n = 0;
        for (Block b : list) {
            BlockData d = to.apply(b);
            if (d == null || b.getBlockData().equals(d)) continue;
            snaps.add(new Snap(b.getLocation(), b.getState()));
            put(b, d, null);
            n++;
        }
        if (!snaps.isEmpty()) { Sel s = sel(p); s.undo.push(snaps); while (s.undo.size() > 15) s.undo.removeLast(); s.redo.clear(); }
        return n;
    }

    static void put(Block b, BlockData d, BlockState full) {
        if (b.getState(false) instanceof Container c) c.getInventory().clear();
        if (full != null) { BlockState st = full.copy(b.getLocation()); st.update(true, false); }
        else b.setBlockData(d, false);
    }

    static List<Snap> swap(List<Snap> snaps) {
        List<Snap> back = new ArrayList<>(snaps.size());
        for (int i = snaps.size() - 1; i >= 0; i--) {
            Snap s = snaps.get(i);
            Block b = s.at().getBlock();
            back.add(new Snap(s.at(), b.getState()));
            put(b, s.state().getBlockData(), s.state());
        }
        Collections.reverse(back);
        return back;
    }

    static BlockData parse(CommandSender s, String id) {
        try {
            BlockData d = Bukkit.createBlockData(id.toLowerCase(Locale.ROOT));
            if (!d.getMaterial().isBlock()) throw new IllegalArgumentException();
            return d;
        } catch (Exception e) { T.bad(s, "\"" + id + "\" isn't a block. Try stone, glass or oak_planks."); return null; }
    }

    static boolean worldEdit(Player p, String c, String[] a) {
        if (!p.isOp()) return Commands.deny(p);
        if (!FracturePlugin.get().getConfig().getBoolean("world-edit.enabled", true)) { T.bad(p, "World Edit is turned off in config.yml."); return true; }
        Sel s = sel(p);
        String err;
        switch (c) {
            case "/wand" -> { p.getInventory().addItem(wand()); T.good(p, "Here's the wand. Left-click = corner 1, right-click = corner 2."); return true; }
            case "/pos1", "/pos2" -> {
                Location l = p.getLocation().getBlock().getLocation();
                if (c.equals("/pos1")) s.a = l; else s.b = l;
                T.msg(p, "Corner " + c.charAt(4) + " set where you stand" + sizeText(s));
                return true;
            }
            case "/desel" -> { s.a = s.b = null; T.msg(p, "Selection cleared."); return true; }
            case "/size" -> { if ((err = needSel(p)) != null) T.bad(p, err); else T.msg(p, "Selection: " + volume(s) + " blocks."); return true; }
            case "/set", "/walls", "/outline" -> {
                if (a.length < 1) { T.msg(p, c + " <block>"); return true; }
                if ((err = needSel(p)) != null) { T.bad(p, err); return true; }
                BlockData d = parse(p, a[0]);
                if (d == null) return true;
                shape = switch (c) { case "/walls" -> (ex, ey, ez) -> ex || ez; case "/outline" -> (ex, ey, ez) -> ex || ey || ez; default -> null; };
                int n = apply(p, blocks(p, b -> true), b -> d);
                shape = null;
                T.good(p, "Changed " + n + " blocks. //undo to take it back.");
            }
            case "/replace" -> {
                if (a.length < 2) { T.msg(p, "//replace <from> <to>"); return true; }
                if ((err = needSel(p)) != null) { T.bad(p, err); return true; }
                BlockData from = parse(p, a[0]), to = parse(p, a[1]);
                if (from == null || to == null) return true;
                int n = apply(p, blocks(p, b -> b.getType() == from.getMaterial()), b -> to);
                T.good(p, "Replaced " + n + " blocks.");
            }
            case "/sphere", "/hsphere" -> {
                if (a.length < 2) { T.msg(p, c + " <block> <radius 1-40>"); return true; }
                BlockData d = parse(p, a[0]);
                int r = (int) Math.max(1, Math.min(40, Commands.num(a[1], 5)));
                if (d == null) return true;
                boolean hollow = c.equals("/hsphere");
                Location o = p.getLocation().getBlock().getLocation();
                List<Block> list = new ArrayList<>();
                World w = p.getWorld();
                for (int x = -r; x <= r; x++) for (int y = -r; y <= r; y++) for (int z = -r; z <= r; z++) {
                    double dist = Math.sqrt(x * x + y * y + z * z);
                    int yy = o.getBlockY() + y;
                    if (dist > r + 0.5 || (hollow && dist < r - 0.5) || yy < w.getMinHeight() || yy >= w.getMaxHeight()) continue;
                    list.add(w.getBlockAt(o.getBlockX() + x, yy, o.getBlockZ() + z));
                }
                int n = apply(p, list, b -> d);
                T.good(p, "Made a " + (hollow ? "hollow " : "") + "ball of " + n + " blocks.");
            }
            case "/copy", "/cut" -> {
                if ((err = needSel(p)) != null) { T.bad(p, err); return true; }
                Location o = p.getLocation().getBlock().getLocation();
                List<Clip> clip = new ArrayList<>();
                for (Block b : blocks(p, b -> true))
                    clip.add(new Clip(b.getX() - o.getBlockX(), b.getY() - o.getBlockY(), b.getZ() - o.getBlockZ(), b.getState()));
                s.clip = clip;
                if (c.equals("/cut")) apply(p, blocks(p, b -> true), b -> Material.AIR.createBlockData());
                T.good(p, (c.equals("/cut") ? "Cut " : "Copied ") + clip.size() + " blocks. Stand somewhere and type //paste.");
            }
            case "/paste" -> {
                if (s.clip.isEmpty()) { T.bad(p, "Copy something first with //copy."); return true; }
                boolean skipAir = a.length > 0 && a[0].equalsIgnoreCase("-a");
                Location o = p.getLocation().getBlock().getLocation();
                World w = p.getWorld();
                List<Snap> snaps = new ArrayList<>();
                for (Clip cl : s.clip) {
                    if (skipAir && cl.state().getType().isAir()) continue;
                    int y = o.getBlockY() + cl.dy();
                    if (y < w.getMinHeight() || y >= w.getMaxHeight()) continue;
                    Block b = w.getBlockAt(o.getBlockX() + cl.dx(), y, o.getBlockZ() + cl.dz());
                    snaps.add(new Snap(b.getLocation(), b.getState()));
                    put(b, cl.state().getBlockData(), cl.state());
                }
                s.undo.push(snaps); while (s.undo.size() > 15) s.undo.removeLast(); s.redo.clear();
                T.good(p, "Pasted " + snaps.size() + " blocks.");
            }
            case "/rotate" -> {
                if (s.clip.isEmpty()) { T.bad(p, "Copy something first with //copy."); return true; }
                List<Clip> rot = new ArrayList<>();
                for (Clip cl : s.clip) {
                    BlockState st = cl.state().copy();
                    BlockData d = st.getBlockData();
                    d.rotate(org.bukkit.block.structure.StructureRotation.CLOCKWISE_90);
                    st.setBlockData(d);
                    rot.add(new Clip(-cl.dz(), cl.dy(), cl.dx(), st));
                }
                s.clip = rot;
                T.good(p, "Turned the copy a quarter turn to the right.");
            }
            case "/undo", "/redo" -> {
                boolean undo = c.equals("/undo");
                Deque<List<Snap>> from = undo ? s.undo : s.redo, to = undo ? s.redo : s.undo;
                if (from.isEmpty()) { T.bad(p, "Nothing to " + (undo ? "undo" : "redo") + "."); return true; }
                List<Snap> back = swap(from.pop());
                to.push(back);
                T.good(p, (undo ? "Undid " : "Redid ") + back.size() + " blocks.");
            }
            default -> { return false; }
        }
        return true;
    }

    // ================================================================ staff tools

    static long parseTime(String s) {
        if (s == null || s.length() < 2) return -1;
        long n;
        try { n = Long.parseLong(s.substring(0, s.length() - 1)); } catch (Exception e) { return -1; }
        if (n <= 0) return -1;
        return switch (Character.toLowerCase(s.charAt(s.length() - 1))) {
            case 's' -> n * 1000L; case 'm' -> n * 60_000L; case 'h' -> n * 3_600_000L; case 'd' -> n * 86_400_000L; case 'w' -> n * 604_800_000L;
            default -> -1;
        };
    }

    static boolean muted(Player p) {
        Long until = Store.I.mutes.get(p.getUniqueId().toString());
        if (until == null) return false;
        if (until != 0 && until < System.currentTimeMillis()) { Store.I.mutes.remove(p.getUniqueId().toString()); return false; }
        return true;
    }

    static final Map<UUID, Location> FROZEN = new HashMap<>();
    static boolean frozen(Player p) { return FROZEN.containsKey(p.getUniqueId()); }

    static boolean vanished(Player p) { return Store.I.vanished.contains(p.getUniqueId().toString()); }

    /** Hide vanished ops from everyone who isn't an op, and show everyone else. */
    static void refresh() {
        for (Player viewer : Bukkit.getOnlinePlayers()) for (Player t : Bukkit.getOnlinePlayers()) {
            if (t == viewer) continue;
            if (vanished(t) && !viewer.isOp()) viewer.hidePlayer(FracturePlugin.get(), t);
            else viewer.showPlayer(FracturePlugin.get(), t);
        }
    }

    static void setVanish(Player p, boolean on) {
        if (on) Store.I.vanished.add(p.getUniqueId().toString()); else Store.I.vanished.remove(p.getUniqueId().toString());
        refresh();
        T.good(p, on ? "You're invisible to players who aren't ops." : "Everyone can see you again.");
    }

    static void setStaff(Player p, boolean on) {
        String id = p.getUniqueId().toString();
        if (on) {
            Store.I.staffMode.put(id, new Store.StaffState(p.getGameMode().name(), Store.loc(p.getLocation())));
            Store.I.vanished.add(id);
            p.setGameMode(GameMode.SPECTATOR);
            refresh();
            T.good(p, "Staff mode on: vanished and flying through walls. /staff again to go back.");
        } else {
            Store.StaffState st = Store.I.staffMode.remove(id);
            Store.I.vanished.remove(id);
            refresh();
            if (st != null) {
                try { p.setGameMode(GameMode.valueOf(st.mode)); } catch (Exception e) { p.setGameMode(GameMode.SURVIVAL); }
                Location back = Store.loc(st.back);
                if (back != null) p.teleport(back);
            }
            T.good(p, "Staff mode off. You're back where you started.");
        }
    }

    static boolean staff(CommandSender s, String c, String[] a) {
        if (!s.isOp()) return Commands.deny(s);
        String by = s.getName();
        switch (c) {
            case "mute" -> {
                if (a.length < 1) { T.msg(s, "/mute <player> [10m|2h|7d] [reason]"); return true; }
                Player t = Bukkit.getPlayerExact(a[0]);
                if (t == null) { T.bad(s, a[0] + " isn't online."); return true; }
                if (t.isOp()) { T.bad(s, "You can't mute an op."); return true; }
                long ms = a.length > 1 ? parseTime(a[1]) : -1;
                int reasonFrom = ms > 0 ? 2 : 1;
                String reason = a.length > reasonFrom ? String.join(" ", Arrays.copyOfRange(a, reasonFrom, a.length)) : "";
                Store.I.mutes.put(t.getUniqueId().toString(), ms > 0 ? System.currentTimeMillis() + ms : 0L);
                T.bad(t, "You were muted" + (ms > 0 ? " for " + T.time(ms) : "") + (reason.isEmpty() ? "." : ": " + T.esc(reason)));
                T.good(s, "Muted " + t.getName() + (ms > 0 ? " for " + T.time(ms) : " until /unmute") + ".");
            }
            case "unmute" -> {
                if (a.length < 1) { T.msg(s, "/unmute <player>"); return true; }
                Player t = Bukkit.getPlayerExact(a[0]);
                String id = t != null ? t.getUniqueId().toString() : Store.I.uuidByName(a[0]);
                if (id == null || Store.I.mutes.remove(id) == null) { T.bad(s, a[0] + " isn't muted."); return true; }
                if (t != null) T.good(t, "You can chat again.");
                T.good(s, "Unmuted " + a[0] + ".");
            }
            case "tempban" -> {
                if (a.length < 2) { T.msg(s, "/tempban <player> <30m|1d|7d> [reason]"); return true; }
                long ms = parseTime(a[1]);
                if (ms <= 0) { T.bad(s, "Time looks like 30m, 2h, 1d or 1w."); return true; }
                OfflinePlayer t = Bukkit.getPlayerExact(a[0]);
                if (t == null) t = Bukkit.getOfflinePlayerIfCached(a[0]);
                if (t == null) { T.bad(s, "Nobody called " + a[0] + " has played here."); return true; }
                if (t.isOp()) { T.bad(s, "You can't ban an op."); return true; }
                String reason = a.length > 2 ? String.join(" ", Arrays.copyOfRange(a, 2, a.length)) : "Banned by staff";
                t.ban(reason, Duration.ofMillis(ms), by);
                if (t.getPlayer() != null) t.getPlayer().kick(T.c("<red>Banned for " + T.time(ms) + "</red>\n<gray>" + T.esc(reason)));
                T.good(s, "Banned " + a[0] + " for " + T.time(ms) + ".");
            }
            case "freeze" -> {
                if (a.length < 1) { T.msg(s, "/freeze <player>"); return true; }
                Player t = Bukkit.getPlayerExact(a[0]);
                if (t == null) { T.bad(s, a[0] + " isn't online."); return true; }
                if (t.isOp()) { T.bad(s, "You can't freeze an op."); return true; }
                if (FROZEN.remove(t.getUniqueId()) != null) { T.good(t, "You can move again."); T.good(s, t.getName() + " can move again."); }
                else { FROZEN.put(t.getUniqueId(), t.getLocation()); T.title(t, "<aqua>Frozen", "<gray>A staff member wants to talk to you"); T.good(s, "Froze " + t.getName() + ". /freeze again to let them go."); }
            }
            case "vanish" -> {
                if (!(s instanceof Player p)) return true;
                boolean on = a.length > 0 ? a[0].equalsIgnoreCase("on") : !vanished(p);
                setVanish(p, on);
            }
            case "staff" -> {
                if (!(s instanceof Player p)) { T.msg(s, staffList()); return true; }
                if (a.length > 0 && a[0].equalsIgnoreCase("list")) { T.msg(p, staffList()); return true; }
                setStaff(p, !Store.I.staffMode.containsKey(p.getUniqueId().toString()));
            }
            default -> { return false; }
        }
        Store.save();
        return true;
    }

    static String staffList() {
        List<String> l = new ArrayList<>();
        for (Player o : Bukkit.getOnlinePlayers()) if (o.isOp()) l.add(o.getName() + (vanished(o) ? " (vanished)" : ""));
        return "Staff online: " + (l.isEmpty() ? "none" : String.join(", ", l));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void chat(io.papermc.paper.event.player.AsyncChatEvent e) {
        if (muted(e.getPlayer())) { e.setCancelled(true); T.bad(e.getPlayer(), "You're muted."); }
    }

    static final Set<String> TALK = Set.of("msg", "tell", "w", "whisper", "me", "say", "r", "reply", "teammsg", "tm", "cc", "minecraft:msg", "minecraft:tell", "minecraft:me", "minecraft:say", "minecraft:w");

    @EventHandler(priority = EventPriority.LOWEST)
    public void talkCommand(PlayerCommandPreprocessEvent e) {
        String root = e.getMessage().substring(1).split(" ", 2)[0].toLowerCase(Locale.ROOT);
        if (TALK.contains(root) && muted(e.getPlayer())) { e.setCancelled(true); T.bad(e.getPlayer(), "You're muted."); }
    }

    @EventHandler(ignoreCancelled = true)
    public void move(PlayerMoveEvent e) {
        Location f = FROZEN.get(e.getPlayer().getUniqueId());
        if (f == null) return;
        Location to = e.getTo();
        if (to.getX() != e.getFrom().getX() || to.getY() > e.getFrom().getY() || to.getZ() != e.getFrom().getZ()) {
            Location back = f.clone(); back.setYaw(to.getYaw()); back.setPitch(to.getPitch());
            e.setTo(back);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void frozenInteract(PlayerInteractEvent e) { if (frozen(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST)
    public void frozenBreak(BlockBreakEvent e) { if (frozen(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST)
    public void frozenPlace(BlockPlaceEvent e) { if (frozen(e.getPlayer())) e.setCancelled(true); }

    @EventHandler
    public void join(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (vanished(p) && !p.isOp()) { Store.I.vanished.remove(p.getUniqueId().toString()); Store.I.staffMode.remove(p.getUniqueId().toString()); }
        if (vanished(p)) { e.joinMessage(null); T.msg(p, "You're still vanished. /vanish to show yourself."); }
        refresh();
    }

    @EventHandler
    public void quit(PlayerQuitEvent e) {
        if (vanished(e.getPlayer())) e.quitMessage(null);
        SEL.remove(e.getPlayer().getUniqueId());
    }

    // ================================================================ grief log

    record Entry(long time, String who, String name, String world, int x, int y, int z, boolean placed, String block) {}
    static final Deque<Entry> LOG = new ArrayDeque<>();
    static final List<String> PENDING = new ArrayList<>();
    static final SimpleDateFormat FMT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    static void log(Player p, Block b, boolean placed, BlockData d) {
        if (!FracturePlugin.get().getConfig().getBoolean("grief-log.enabled", true)) return;
        Entry en = new Entry(System.currentTimeMillis(), p.getUniqueId().toString(), p.getName(), b.getWorld().getName(), b.getX(), b.getY(), b.getZ(), placed, d.getAsString());
        LOG.addLast(en);
        while (LOG.size() > FracturePlugin.get().getConfig().getInt("grief-log.memory", 100000)) LOG.removeFirst();
        PENDING.add(FMT.format(new Date(en.time())) + " " + en.name() + (placed ? " placed " : " broke ") + en.block() + " at " + en.world() + " " + en.x() + " " + en.y() + " " + en.z());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void broke(BlockBreakEvent e) { log(e.getPlayer(), e.getBlock(), false, e.getBlock().getBlockData()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void placed(BlockPlaceEvent e) { log(e.getPlayer(), e.getBlockPlaced(), true, e.getBlockPlaced().getBlockData()); }

    static void flush() {
        if (PENDING.isEmpty()) return;
        try {
            var f = FracturePlugin.get().getDataFolder().toPath().resolve("grief-log.txt");
            Files.createDirectories(f.getParent());
            Files.write(f, PENDING, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            PENDING.clear();
        } catch (IOException ex) { FracturePlugin.get().getLogger().warning("Couldn't write grief-log.txt: " + ex.getMessage()); }
    }

    static String line(Entry en) {
        long ago = System.currentTimeMillis() - en.time();
        return "<white>" + T.esc(en.name()) + (en.placed() ? " <green>placed " : " <red>broke ") + "<gray>" + en.block().replace("minecraft:", "").split("\\[")[0]
            + " <dark_gray>at " + en.x() + " " + en.y() + " " + en.z() + ", " + T.time(Math.max(1000, ago)) + " ago";
    }

    static void show(Player p, List<Entry> list, String what) {
        if (list.isEmpty()) { T.msg(p, "Nobody changed " + what + " since the server started."); return; }
        T.msg(p, list.size() + " changes " + what + " (newest first):");
        for (int i = 0; i < Math.min(10, list.size()); i++) p.sendMessage(T.c("  " + line(list.get(i))));
    }

    static boolean grief(Player p, String[] a) {
        if (!p.isOp()) return Commands.deny(p);
        String sub = a.length > 0 ? a[0].toLowerCase(Locale.ROOT) : "here";
        List<Entry> all = new ArrayList<>(LOG);
        Collections.reverse(all);
        switch (sub) {
            case "here" -> {
                Block b = p.getTargetBlockExact(8);
                if (b == null) { T.bad(p, "Look at a block (up to 8 blocks away)."); return true; }
                List<Entry> l = new ArrayList<>();
                for (Entry en : all) if (en.x() == b.getX() && en.y() == b.getY() && en.z() == b.getZ() && en.world().equals(b.getWorld().getName())) l.add(en);
                show(p, l, "this block");
            }
            case "near" -> {
                int r = a.length > 1 ? (int) Math.max(1, Math.min(64, Commands.num(a[1], 10))) : 10;
                Location o = p.getLocation();
                List<Entry> l = new ArrayList<>();
                for (Entry en : all) if (en.world().equals(o.getWorld().getName()) && Math.abs(en.x() - o.getBlockX()) <= r && Math.abs(en.y() - o.getBlockY()) <= r && Math.abs(en.z() - o.getBlockZ()) <= r) l.add(en);
                show(p, l, "within " + r + " blocks");
            }
            case "player" -> {
                if (a.length < 2) { T.msg(p, "/grief player <name>"); return true; }
                List<Entry> l = new ArrayList<>();
                for (Entry en : all) if (en.name().equalsIgnoreCase(a[1])) l.add(en);
                show(p, l, "by " + a[1]);
            }
            case "rollback" -> {
                if (a.length < 3) { T.msg(p, "/grief rollback <name> <minutes> [radius]"); return true; }
                long since = System.currentTimeMillis() - Math.max(1, Commands.num(a[2], 10)) * 60_000L;
                int r = a.length > 3 ? (int) Math.max(1, Commands.num(a[3], 100)) : 100;
                Location o = p.getLocation();
                int n = 0;
                for (Entry en : all) {
                    if (en.time() < since || !en.name().equalsIgnoreCase(a[1]) || !en.world().equals(o.getWorld().getName())) continue;
                    if (Math.abs(en.x() - o.getBlockX()) > r || Math.abs(en.z() - o.getBlockZ()) > r) continue;
                    Block b = o.getWorld().getBlockAt(en.x(), en.y(), en.z());
                    BlockData d = Bukkit.createBlockData(en.block());
                    if (en.placed()) { if (b.getType() == d.getMaterial()) { put(b, Material.AIR.createBlockData(), null); n++; } }
                    else if (b.getType().isAir() || b.isReplaceable()) { b.setBlockData(d, false); n++; }
                }
                T.good(p, "Rolled back " + n + " blocks changed by " + a[1] + ".");
            }
            default -> T.msg(p, "/grief here | near [radius] | player <name> | rollback <name> <minutes> [radius]");
        }
        return true;
    }

    // ================================================================ menu

    public static void menu(Player p) {
        if (!p.isOp()) return;
        Gui g = new Gui(6, "<dark_gray>Staff Tools");
        boolean v = vanished(p), sm = Store.I.staffMode.containsKey(p.getUniqueId().toString());
        g.set(1, Gui.icon(v ? Material.ENDER_EYE : Material.ENDER_PEARL, "<light_purple><b>Vanish " + Menu.onOff(v), "Players who aren't ops can't see you.", "", "<green>Click to switch"), c -> { setVanish(c.p(), !vanished(c.p())); Store.save(); menu(c.p()); });
        g.set(2, Gui.icon(Material.SPYGLASS, "<aqua><b>Staff mode " + Menu.onOff(sm), "Vanish + fly through walls.", "Turning it off takes you back.", "", "<green>Click to switch"), c -> { setStaff(c.p(), !Store.I.staffMode.containsKey(c.p().getUniqueId().toString())); Store.save(); c.p().closeInventory(); });
        Sel s = sel(p);
        g.set(4, Gui.icon(Material.WOODEN_AXE, "<light_purple><b>World Edit wand", s.a == null || s.b == null ? "No corners picked yet." : "Selection: " + volume(s) + " blocks", "Then type //set, //walls, //replace,", "//sphere, //copy and //paste.", "", "<green>Click to get the wand"), c -> { worldEdit(c.p(), "/wand", new String[0]); c.p().closeInventory(); });
        g.set(5, Gui.icon(Material.CLOCK, "<yellow><b>Undo", s.undo.size() + " changes you can undo.", "", "<green>Click to undo the last one"), c -> { worldEdit(c.p(), "/undo", new String[0]); menu(c.p()); });
        g.set(6, Gui.icon(Material.REPEATER, "<yellow><b>Redo", s.redo.size() + " changes you can redo.", "", "<green>Click to redo"), c -> { worldEdit(c.p(), "/redo", new String[0]); menu(c.p()); });
        g.set(7, Gui.icon(Material.BOOK, "<gold><b>Who changed this block?", "Look at a block, then click.", "Shift-click: changes near you.", "", "<green>Click"), c -> { c.p().closeInventory(); grief(c.p(), new String[]{c.shift() ? "near" : "here"}); });

        g.set(13, Gui.icon(Material.PLAYER_HEAD, "<white><b>Players", "Left-click: mute 10m / unmute", "Right-click: freeze / thaw", "Shift-click: ban for 1 day"));
        int slot = 18;
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (slot >= 45) break;
            if (o == p) continue;
            boolean m = muted(o), f = frozen(o);
            List<String> lore = new ArrayList<>();
            if (o.isOp()) lore.add("<gold>Op" + (vanished(o) ? " (vanished)" : ""));
            else { lore.add("Muted: " + Menu.onOff(m)); lore.add("Frozen: " + Menu.onOff(f)); lore.add(""); lore.add("<yellow>Left: " + (m ? "unmute" : "mute 10m")); lore.add("<yellow>Right: " + (f ? "thaw" : "freeze")); lore.add("<red>Shift: ban 1 day"); }
            ItemStack head = Gui.icon(Material.PLAYER_HEAD, 1, "<white>" + o.getName(), lore);
            if (head.getItemMeta() instanceof org.bukkit.inventory.meta.SkullMeta sk) { sk.setOwningPlayer(o); head.setItemMeta(sk); }
            String name = o.getName();
            g.set(slot++, head, o.isOp() ? null : c -> {
                if (c.shift()) { staff(c.p(), "tempban", new String[]{name, "1d"}); c.p().closeInventory(); return; }
                Player t = Bukkit.getPlayerExact(name);
                if (t == null) { menu(c.p()); return; }
                if (c.right()) staff(c.p(), "freeze", new String[]{name});
                else if (muted(t)) staff(c.p(), "unmute", new String[]{name});
                else staff(c.p(), "mute", new String[]{name, "10m"});
                menu(c.p());
            });
        }
        Menu.back(g, 49);
        g.fill(Material.GRAY_STAINED_GLASS_PANE);
        g.show(p);
    }
}

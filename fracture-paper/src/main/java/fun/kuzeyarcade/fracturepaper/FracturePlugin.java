package fun.kuzeyarcade.fracturepaper;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/** Fracture SMP for Paper: SMP modes, powers and server plugins with chest menus. No client mod needed. */
public final class FracturePlugin extends JavaPlugin {
    private static FracturePlugin INSTANCE;
    public static FracturePlugin get() { return INSTANCE; }

    static final String[] COMMANDS = {"fracture", "mode", "preset", "plugin", "kit", "shop", "daily", "quests", "coins", "pay", "bounty", "ability", "powers",
        "withdraw", "revive", "trust", "untrust", "claim", "unclaim", "clan", "cc", "ah", "crate", "forge", "legendary", "journal", "ec", "sit",
        "sethome", "home", "delhome", "homes", "spawn", "setspawn", "tpa", "tpaccept", "tpdeny", "manhunt", "fgive",
        "mute", "unmute", "tempban", "freeze", "vanish", "staff", "grief",
        "/wand", "/pos1", "/pos2", "/desel", "/size", "/set", "/walls", "/outline", "/replace", "/sphere", "/hsphere", "/copy", "/cut", "/paste", "/rotate", "/undo", "/redo"};

    @Override
    public void onEnable() {
        INSTANCE = this;
        saveDefaultConfig();
        Cfg.load(getConfig());
        Items.init();
        Store.load();
        Kits.load();
        Recipes.register();

        var pm = Bukkit.getPluginManager();
        pm.registerEvents(new Gui.Events(), this);
        pm.registerEvents(new Core(), this);
        pm.registerEvents(new Claims(), this);
        pm.registerEvents(new Legendary(), this);
        pm.registerEvents(new Gameplay(), this);
        pm.registerEvents(new Recipes(), this);
        pm.registerEvents(new Tools(), this);

        Commands cmds = new Commands();
        for (String c : COMMANDS) {
            PluginCommand pc = getCommand(c);
            if (pc == null) { getLogger().warning("Command missing from plugin.yml: " + c); continue; }
            pc.setExecutor(cmds);
            pc.setTabCompleter(cmds);
        }

        var sch = Bukkit.getScheduler();
        sch.runTaskTimer(this, Modes::tick, 20, 20);
        sch.runTaskTimer(this, () -> { Legendary.scan(); Gameplay.eggScan(); }, 40, 40);
        sch.runTaskTimer(this, Auction::expire, 1200, 1200);
        sch.runTaskTimer(this, Store::save, 6000, 6000);
        sch.runTaskTimer(this, Tools::flush, 200, 200);

        for (var p : Bukkit.getOnlinePlayers()) { Modes.setup(p); Clans.refresh(p); }
        Tools.refresh();
        getLogger().info("Fracture SMP ready: " + Modes.Mode.values().length + " modes, " + Plugins.Plugin.values().length + " plugins, "
            + Kits.KITS.size() + " kits, " + Recipes.DEFS.size() + " recipes. Active modes: " + Store.I.modes);
    }

    @Override
    public void onDisable() { Tools.flush(); Store.save(); }
}

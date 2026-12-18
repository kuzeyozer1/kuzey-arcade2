package fun.kuzeyarcade.fracturepaper;

import org.bukkit.plugin.java.JavaPlugin;

public final class FracturePlugin extends JavaPlugin {
    private static FracturePlugin INSTANCE;
    public static FracturePlugin get() { return INSTANCE; }

    @Override public void onEnable() {
        INSTANCE = this;
        saveDefaultConfig();
        Cfg.load(getConfig());
        Items.init();
        Store.load();
    }

    @Override public void onDisable() { Store.save(); }
}

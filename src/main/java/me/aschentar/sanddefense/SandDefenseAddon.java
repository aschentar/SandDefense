package me.aschentar.sanddefense;

import com.projectkorra.projectkorra.ability.CoreAbility;
import org.bukkit.plugin.java.JavaPlugin;

public final class SandDefenseAddon extends JavaPlugin {

    private static SandDefenseAddon instance;

    @Override
    public void onEnable() {
        instance = this;

        SandConfig.defineSharedDefaults();
        CoreAbility.registerPluginAbilities(this, "me.aschentar.sanddefense.abilities");
        getServer().getPluginManager().registerEvents(new SandDefenseListener(), this);

        getLogger().info("SandDefense addon has been enabled.");
    }

    @Override
    public void onDisable() {
        getLogger().info("SandDefense addon has been disabled.");
        instance = null;
    }

    public static SandDefenseAddon getInstance() {
        return instance;
    }

    public static String getAddonVersion() {
        return instance != null ? instance.getPluginMeta().getVersion() : "unknown";
    }
}

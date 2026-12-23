package me.aschentar.sanddefense;

import com.projectkorra.projectkorra.configuration.ConfigManager;
import org.bukkit.Color;

import java.util.HashMap;
import java.util.Map;

public final class SandConfig {

    private static final String SHARED_NAME = "SandDefense";
    private static final Map<String, Object> DEFAULTS = new HashMap<>();

    private final String root;

    public SandConfig(String name) {
        this.root = "ExtraAbilities." + name + ".";
    }

    public static void defineSharedDefaults() {
        SandConfig shared = new SandConfig(SHARED_NAME);
        shared.define("DustColor.Red", 218);
        shared.define("DustColor.Green", 197);
        shared.define("DustColor.Blue", 139);
        shared.save();
    }

    public static Color dustColor() {
        return new SandConfig(SHARED_NAME).getColor("DustColor");
    }

    public void define(String key, Object value) {
        String path = this.root + key;
        DEFAULTS.put(path, value);
        ConfigManager.defaultConfig.get().addDefault(path, value);
    }

    public void save() {
        ConfigManager.defaultConfig.save();
    }

    public long getLong(String key) {
        String path = this.root + key;
        long fallback = DEFAULTS.get(path) instanceof Number number ? number.longValue() : 0L;
        return ConfigManager.defaultConfig.get().getLong(path, fallback);
    }

    public int getInt(String key) {
        String path = this.root + key;
        int fallback = DEFAULTS.get(path) instanceof Number number ? number.intValue() : 0;
        return ConfigManager.defaultConfig.get().getInt(path, fallback);
    }

    public double getDouble(String key) {
        String path = this.root + key;
        double fallback = DEFAULTS.get(path) instanceof Number number ? number.doubleValue() : 0.0;
        return ConfigManager.defaultConfig.get().getDouble(path, fallback);
    }

    public boolean getBoolean(String key) {
        String path = this.root + key;
        boolean fallback = DEFAULTS.get(path) instanceof Boolean flag && flag;
        return ConfigManager.defaultConfig.get().getBoolean(path, fallback);
    }

    public Color getColor(String key) {
        return Color.fromRGB(
                channel(getInt(key + ".Red")),
                channel(getInt(key + ".Green")),
                channel(getInt(key + ".Blue"))
        );
    }

    private static int channel(int value) {
        return Math.max(0, Math.min(255, value));
    }
}

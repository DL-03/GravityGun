package me.dl.GravityGun;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bstats.bukkit.Metrics;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemorySection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class GravityGun extends JavaPlugin {
    private static GravityGun instance;
    public static Manager manager;
    public static LanguageManager langManager;
    public static CommandsManager commandsManager;
    public static UpdateChecker updateChecker;
    public static GravityGunSettings gravityGunSettings;
    public static GravityGunDialogManager dialogManager;

    public static Metrics metrics;

    public int bStats_pluginId = 32241;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        updateMissingConfigDefaults();

        metrics = new Metrics(this, bStats_pluginId);

        langManager = new LanguageManager(this);

        updateChecker = new UpdateChecker(this, "DL-03/GravityGun");
        updateChecker.checkForUpdates();

        gravityGunSettings = new GravityGunSettings(this);
        dialogManager = new GravityGunDialogManager(this, gravityGunSettings);
        commandsManager = new CommandsManager(this);
        manager = new Manager();

        reload();

        Bukkit.getConsoleSender().sendMessage(langManager.getMessage(Bukkit.getConsoleSender(), "message.gg.enabled", "[GG] Enabled GravityGun v<version>", Placeholder.parsed("version", getDescription().getVersion())));
    }

    @Override
    public void onDisable() {
        metrics.shutdown();

        if (manager != null) {
            manager.releaseAll();
        }
        Bukkit.getConsoleSender().sendMessage(langManager.getMessage(Bukkit.getConsoleSender(), "message.gg.disabled", "[GG] Disabled GravityGun v<version>", Placeholder.parsed("version", getDescription().getVersion())));
    }

    public void reload() {
        reloadConfig();
        updateMissingConfigDefaults();
        langManager.reload();
        manager.reload();
    }

    /**
     * Copies every setting from the bundled default configuration that is
     * missing in the user's config file, then persists the result. Existing
     * values are never overwritten, so users keep their custom settings.
     */
    public void updateMissingConfigDefaults() {
        InputStream defaultsStream = getResource("config.yml");
        if (defaultsStream == null) return;
        YamlConfiguration defaults = YamlConfiguration.loadConfiguration(new InputStreamReader(defaultsStream, StandardCharsets.UTF_8));
        YamlConfiguration config = YamlConfiguration.loadConfiguration(new File(getDataFolder(), "config.yml"));
        boolean changed = false;
        if (config.getString("mechanics.hold.rotation.mode") == null
                && (config.contains("mechanics.hold.rotation.enabled")
                || config.contains("mechanics.hold.rotation.camera-lock"))) {
            boolean enabled = config.getBoolean("mechanics.hold.rotation.enabled", true);
            boolean cameraLock = config.getBoolean("mechanics.hold.rotation.camera-lock", false);
            config.set("mechanics.hold.rotation.mode", !enabled ? "DISABLED"
                    : cameraLock ? "LOCKED" : "FREE_LOOK");
            changed = true;
        }
        changed |= mergeMissingDefaults(defaults, config, "");
        if (changed) {
            try {
                ((YamlConfiguration) config).save(new File(getDataFolder(), "config.yml"));
            } catch (java.io.IOException exception) {
                getLogger().warning("Could not save config.yml defaults: " + exception.getMessage());
            }
            reloadConfig();
            Bukkit.getConsoleSender().sendMessage(org.bukkit.ChatColor.GOLD
                    + "[GG] Added missing default configuration options to config.yml");
        }
    }

    private boolean mergeMissingDefaults(ConfigurationSection defaults, MemorySection config, String path) {
        boolean changed = false;
        for (String key : defaults.getKeys(false)) {
            String fullPath = path.isEmpty() ? key : path + "." + key;
            Object defaultValue = defaults.get(key);
            if (defaultValue instanceof ConfigurationSection defaultSection) {
                if (config.getConfigurationSection(fullPath) == null) {
                    config.createSection(fullPath);
                    changed = true;
                }
                changed |= mergeMissingDefaults(defaultSection, config, fullPath);
            } else if (config.get(fullPath) == null) {
                config.set(fullPath, defaultValue);
                changed = true;
            }
        }
        return changed;
    }

    public static GravityGun getInstance() { return instance; }

}

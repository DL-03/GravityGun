package me.dl.GravityGun;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.NamespacedKey;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.io.StringReader;

public final class GravityGunSettings {
    public enum RotationMode {
        LOCKED,
        FREE_LOOK,
        DISABLED;

        public static RotationMode safeValueOf(String value, RotationMode fallback) {
            if (value == null) return fallback;
            try {
                return valueOf(value.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                return fallback;
            }
        }
    }

    public static final double RANGE_MIN = 1.0;
    public static final double RANGE_MAX = 64.0;
    public static final double PULL_FORCE_MIN = 0.0;
    public static final double PULL_FORCE_MAX = 5.0;
    public static final double HOLD_DISTANCE_MAX = 32.0;
    public static final double LAUNCH_POWER_MAX = 10.0;
    public static final double MOMENTUM_MAX = 4.0;

    private final GravityGun plugin;
    private final NamespacedKey settingsKey;
    private final NamespacedKey settingsVersionKey;

    public GravityGunSettings(GravityGun plugin) {
        this.plugin = plugin;
        this.settingsKey = new NamespacedKey(plugin, "settings");
        this.settingsVersionKey = new NamespacedKey(plugin, "settings-version");
    }

    public record Values(
            double grabRange,
            double grabCooldown,
            double pullRange,
            double pullForce,
            double holdMin,
            double holdMax,
            double holdStep,
            double holdMaxTime,
            int holdInterpolation,
            RotationMode rotationMode,
            double rotationSensitivity,
            int rotationLockInterval,
            boolean rotationGizmoEnabled,
            boolean displayItems,
            double launchPower,
            boolean momentumEnabled,
            double momentumMultiplier,
            double momentumMaxSpeed,
            boolean effects,
            boolean allowEntities,
            boolean allowPlayers,
            Manager.ListMode entityListMode,
            List<EntityType> entityTypes,
            boolean allowBlocks,
            Manager.ListMode blockListMode,
            List<Material> blockTypes
    ) {}

    public Values read(ItemStack item) {
        var config = plugin.getConfig();
        YamlConfiguration overrides = YamlConfiguration.loadConfiguration(
                new java.io.StringReader(""));
        if (item != null && item.hasItemMeta()) {
            String raw = item.getItemMeta().getPersistentDataContainer()
                    .get(settingsKey, PersistentDataType.STRING);
            if (raw != null) overrides = YamlConfiguration.loadConfiguration(new StringReader(raw));
        }

        double grabRange = clamp(overrides.getDouble("grab-range", config.getDouble("mechanics.grab.range", 8.0)), RANGE_MIN, RANGE_MAX);
        double grabCooldown = clamp(overrides.getDouble("grab-cooldown", config.getDouble("mechanics.grab.cooldown", 0.3)), 0.0, 10.0);
        double pullRange = clamp(overrides.getDouble("pull-range", config.getDouble("mechanics.pull.range", 25.0)), 1.0, RANGE_MAX);
        double pullForce = clamp(overrides.getDouble("pull-force", config.getDouble("mechanics.pull.force", 0.6)), PULL_FORCE_MIN, PULL_FORCE_MAX);
        double holdMin = clamp(overrides.getDouble("hold-min", config.getDouble("mechanics.hold.distance.min", 1.0)), 0.5, HOLD_DISTANCE_MAX);
        double holdMax = clamp(overrides.getDouble("hold-max", config.getDouble("mechanics.hold.distance.max", 8.0)), holdMin, HOLD_DISTANCE_MAX);
        double holdStep = clamp(overrides.getDouble("hold-step", config.getDouble("mechanics.hold.distance.step", 1.0)), 0.1, 5.0);
        double holdMaxTime = clamp(overrides.getDouble("hold-max-time", config.getDouble("mechanics.hold.max-time", 0.0)), 0.0, 3600.0);
        int holdInterpolation = (int) clamp(overrides.getDouble("hold-interpolation", config.getInt("mechanics.hold.display-interpolation-duration", 2)), 0.0, 59.0);
        RotationMode configuredRotationMode = RotationMode.safeValueOf(
                config.getString("mechanics.hold.rotation.mode"), RotationMode.LOCKED);
        RotationMode rotationMode = configuredRotationMode;
        if (overrides.contains("rotation-mode")) {
            rotationMode = RotationMode.safeValueOf(overrides.getString("rotation-mode"), configuredRotationMode);
        } else if (overrides.contains("rotation-enabled") || overrides.contains("rotation-camera-lock")) {
            boolean enabled = overrides.getBoolean("rotation-enabled",
                    configuredRotationMode != RotationMode.DISABLED);
            boolean cameraLock = overrides.getBoolean("rotation-camera-lock",
                    configuredRotationMode == RotationMode.LOCKED);
            rotationMode = !enabled ? RotationMode.DISABLED
                    : cameraLock ? RotationMode.LOCKED : RotationMode.FREE_LOOK;
        }
        double rotationSensitivity = clamp(overrides.getDouble("rotation-sensitivity",
                config.getDouble("mechanics.hold.rotation.sensitivity", 1.0)), 0.1, 2.0);
        int rotationLockInterval = (int) clamp(overrides.getDouble("rotation-camera-lock-interval",
                config.getInt("mechanics.hold.rotation.camera-lock-interval", 1)), 1.0, 5.0);
        boolean rotationGizmoEnabled = overrides.getBoolean("rotation-gizmo",
                config.getBoolean("mechanics.hold.rotation.gizmo.enabled", true));
        boolean displayItems = overrides.getBoolean("display-items", config.getBoolean("mechanics.hold.display-items.enabled", true));
        double launchPower = clamp(overrides.getDouble("launch-power", config.getDouble("mechanics.launch.power", 2.0)), 0.0, LAUNCH_POWER_MAX);
        boolean momentumEnabled = overrides.getBoolean("momentum-enabled", config.getBoolean("mechanics.release.momentum.enabled", true));
        double momentumMultiplier = clamp(overrides.getDouble("momentum-multiplier", config.getDouble("mechanics.release.momentum.multiplier", 1.0)), 0.0, 3.0);
        double momentumMaxSpeed = clamp(overrides.getDouble("momentum-max-speed", config.getDouble("mechanics.release.momentum.max-speed", 1.5)), 0.0, MOMENTUM_MAX);
        boolean effects = overrides.getBoolean("effects", config.getBoolean("effects.enabled", true));

        boolean allowEntities = overrides.getBoolean("allow-entities", config.getBoolean("limits.entities.allow-grab", true));
        boolean allowPlayers = overrides.getBoolean("allow-players", config.getBoolean("limits.entities.allow-grab-players", true));
        Manager.ListMode entityMode = Manager.ListMode.safeValueOf(overrides.getString("entity-list-mode",
                config.getString("limits.entities.list-mode", "BLACKLIST")));
        List<EntityType> entityTypes = parseEntityTypes(overrides.contains("entity-list")
                ? overrides.getStringList("entity-list")
                : config.getStringList("limits.entities.list"));

        boolean allowBlocks = overrides.getBoolean("allow-blocks", config.getBoolean("limits.blocks.allow-grab", true));
        Manager.ListMode blockMode = Manager.ListMode.safeValueOf(overrides.getString("block-list-mode",
                config.getString("limits.blocks.list-mode", "BLACKLIST")));
        List<Material> blockTypes = parseBlockTypes(overrides.contains("block-list")
                ? overrides.getStringList("block-list")
                : config.getStringList("limits.blocks.list"));

        return new Values(grabRange, grabCooldown, pullRange, pullForce, holdMin, holdMax, holdStep,
                holdMaxTime, holdInterpolation, rotationMode, rotationSensitivity, rotationLockInterval,
                rotationGizmoEnabled, displayItems, launchPower, momentumEnabled,
                momentumMultiplier, momentumMaxSpeed, effects, allowEntities, allowPlayers,
                entityMode, entityTypes, allowBlocks, blockMode, blockTypes);
    }

    public YamlConfiguration readOverrides(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return new YamlConfiguration();
        String raw = item.getItemMeta().getPersistentDataContainer()
                .get(settingsKey, PersistentDataType.STRING);
        return raw == null ? new YamlConfiguration()
                : YamlConfiguration.loadConfiguration(new StringReader(raw));
    }

    public void write(ItemStack item, YamlConfiguration overrides) {
        if (item == null) return;
        item.editMeta(meta -> {
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            if (overrides == null || overrides.getKeys(false).isEmpty()) {
                pdc.remove(settingsKey);
                pdc.remove(settingsVersionKey);
            } else {
                pdc.set(settingsVersionKey, PersistentDataType.INTEGER, 1);
                pdc.set(settingsKey, PersistentDataType.STRING, overrides.saveToString());
            }
        });
    }

    private static List<EntityType> parseEntityTypes(List<String> names) {
        List<EntityType> types = new ArrayList<>();
        for (String name : names) {
            try {
                types.add(EntityType.valueOf(name.trim().toUpperCase(Locale.ROOT)));
            } catch (Exception ignored) {
            }
        }
        return types;
    }

    private static List<Material> parseBlockTypes(List<String> names) {
        List<Material> types = new ArrayList<>();
        for (String name : names) {
            try {
                types.add(Material.valueOf(name.trim().toUpperCase(Locale.ROOT)));
            } catch (Exception ignored) {
            }
        }
        return types;
    }

    public static double clamp(double value, double min, double max) {
        if (!Double.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }
}

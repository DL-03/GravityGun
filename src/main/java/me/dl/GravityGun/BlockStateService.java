package me.dl.GravityGun;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import io.papermc.paper.block.TileStateInventoryHolder;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.Banner;
import org.bukkit.block.Beacon;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Campfire;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.block.DecoratedPot;
import org.bukkit.block.Jukebox;
import org.bukkit.block.Lectern;
import org.bukkit.block.Sign;
import org.bukkit.block.Skull;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;
import org.bukkit.block.TileState;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

final class BlockStateService {
    private final GravityGun plugin;
    private final Consumer<String> debug;
    private final Function<BlockState, ItemStack> displayItemFactory;

    BlockStateService(GravityGun plugin, Consumer<String> debug,
                      Function<BlockState, ItemStack> displayItemFactory) {
        this.plugin = plugin;
        this.debug = debug;
        this.displayItemFactory = displayItemFactory;
    }

    String serializeInventory(Block block) {
        BlockState state = block.getState();
        if (!(state instanceof TileStateInventoryHolder inventoryHolder)) return null;

        YamlConfiguration config = new YamlConfiguration();
        config.set("inventory", Arrays.asList(blockInventory(state, inventoryHolder).getContents()));
        return config.saveToString();
    }

    boolean clearInventory(Block block, String inventoryData) {
        try {
            BlockState state = block.getState();
            if (!(state instanceof TileStateInventoryHolder inventoryHolder)) return true;

            Inventory inventory = blockInventory(state, inventoryHolder);
            inventory.clear();
            if (state instanceof org.bukkit.block.Chest) return true;
            if (state.update(true, false)) return true;

            plugin.getLogger().warning("Unable to clear " + block.getType()
                    + " inventory before capturing it at " + block.getLocation());
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Unable to clear " + block.getType() + " inventory at "
                    + block.getLocation() + ": " + exception.getMessage());
        }
        restoreInventoryImmediately(block, inventoryData);
        return false;
    }

    boolean restoreInventoryImmediately(Block block, String inventoryData) {
        if (inventoryData == null) return true;
        try {
            YamlConfiguration config = new YamlConfiguration();
            config.loadFromString(inventoryData);
            List<?> contents = config.getList("inventory");
            if (contents == null) return true;

            BlockState state = block.getState();
            if (!(state instanceof TileStateInventoryHolder inventoryHolder)) {
                plugin.getLogger().warning("Unable to restore captured inventory at " + block.getLocation()
                        + ": block is no longer an inventory holder");
                return false;
            }
            Inventory inventory = blockInventory(state, inventoryHolder);
            ItemStack[] capturedContents = contents.toArray(new ItemStack[0]);
            if (capturedContents.length != inventory.getSize()) {
                plugin.getLogger().warning("Unable to restore captured block inventory at " + block.getLocation()
                        + ": captured size " + capturedContents.length + " does not match block inventory size "
                        + inventory.getSize());
                return false;
            }
            inventory.setContents(capturedContents);
            if (state instanceof org.bukkit.block.Chest) return true;
            if (state.update(true, false)) return true;

            plugin.getLogger().warning("Unable to restore captured inventory at " + block.getLocation()
                    + ": block state changed before it could be updated");
        } catch (InvalidConfigurationException | RuntimeException exception) {
            plugin.getLogger().warning("Unable to restore a captured block inventory: " + exception.getMessage());
        }
        return false;
    }

    private Inventory blockInventory(BlockState state, TileStateInventoryHolder inventoryHolder) {
        return state instanceof org.bukkit.block.Chest chest
                ? chest.getBlockInventory() : inventoryHolder.getSnapshotInventory();
    }

    String serializeExtraData(BlockState state) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            if (state instanceof Sign sign) {
                serializeSignSide(yaml, "sign.front", sign.getSide(Side.FRONT));
                serializeSignSide(yaml, "sign.back", sign.getSide(Side.BACK));
                yaml.set("sign.waxed", sign.isWaxed());
                yaml.set("sign.editable", sign.isEditable());
            }
            if (state instanceof Banner banner) {
                yaml.set("banner.patterns", banner.getPatterns().stream()
                        .map(pattern -> pattern.getColor().name() + ":"
                                + Registry.BANNER_PATTERN.getKey(pattern.getPattern()))
                        .toList());
            }
            if (state instanceof Skull skull) {
                PlayerProfile profile = skull.getPlayerProfile();
                if (profile != null) {
                    yaml.set("skull.name", profile.getName());
                    yaml.set("skull.id", profile.getId() != null ? profile.getId().toString() : null);
                    List<Map<String, Object>> properties = new ArrayList<>();
                    for (ProfileProperty property : profile.getProperties()) {
                        Map<String, Object> map = new LinkedHashMap<>();
                        map.put("name", property.getName());
                        map.put("value", property.getValue());
                        if (property.getSignature() != null) map.put("signature", property.getSignature());
                        properties.add(map);
                    }
                    yaml.set("skull.properties", properties);
                }
            }
            if (state instanceof DecoratedPot pot) {
                yaml.set("pot.sherds", pot.getSherds().entrySet().stream()
                        .map(entry -> entry.getKey().name() + ":" + entry.getValue().name())
                        .toList());
            }
            if (state instanceof Jukebox jukebox && jukebox.hasRecord()) {
                yaml.set("jukebox.record", jukebox.getRecord());
            }
            if (state instanceof Lectern lectern) {
                yaml.set("lectern.page", lectern.getPage());
            }
            if (state instanceof Campfire campfire) {
                List<Map<String, Object>> slots = new ArrayList<>();
                for (int index = 0; index < campfire.getSize(); index++) {
                    Map<String, Object> slot = new LinkedHashMap<>();
                    slot.put("item", campfire.getItem(index));
                    slot.put("cookTime", campfire.getCookTime(index));
                    slot.put("cookTotal", campfire.getCookTimeTotal(index));
                    slot.put("disabled", campfire.isCookingDisabled(index));
                    slots.add(slot);
                }
                yaml.set("campfire.slots", slots);
            }
            if (state instanceof CreatureSpawner spawner) {
                if (spawner.getSpawnedType() != null) {
                    yaml.set("spawner.type", spawner.getSpawnedType().name());
                }
                yaml.set("spawner.delay", spawner.getDelay());
                yaml.set("spawner.minDelay", spawner.getMinSpawnDelay());
                yaml.set("spawner.maxDelay", spawner.getMaxSpawnDelay());
                yaml.set("spawner.spawnCount", spawner.getSpawnCount());
                yaml.set("spawner.maxNearby", spawner.getMaxNearbyEntities());
                yaml.set("spawner.playerRange", spawner.getRequiredPlayerRange());
                yaml.set("spawner.spawnRange", spawner.getSpawnRange());
            }
            if (state instanceof Beacon beacon) {
                var primary = beacon.getPrimaryEffect();
                var secondary = beacon.getSecondaryEffect();
                if (primary != null) yaml.set("beacon.primary", primary.getType().getKey().toString());
                if (secondary != null) yaml.set("beacon.secondary", secondary.getType().getKey().toString());
            }
            if (state instanceof org.bukkit.Nameable nameable && nameable.customName() != null) {
                yaml.set("customName", GsonComponentSerializer.gson().serialize(nameable.customName()));
            }

            ItemStack displayItem = displayItemFactory.apply(state);
            if (displayItem != null) yaml.set("displayItem", displayItem);
            return yaml.saveToString();
        } catch (Exception exception) {
            plugin.getLogger().warning("Unable to capture block entity data for " + state.getType()
                    + ": " + exception.getMessage());
            return null;
        }
    }

    private void serializeSignSide(YamlConfiguration yaml, String path, SignSide side) {
        yaml.set(path + ".lines", side.lines().stream()
                .map(GsonComponentSerializer.gson()::serialize)
                .toList());
        yaml.set(path + ".glowing", side.isGlowingText());
        if (side.getColor() != null) yaml.set(path + ".color", side.getColor().name());
    }

    void restoreExtraData(Block block, String extraData) {
        if (extraData == null) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            try {
                YamlConfiguration yaml = new YamlConfiguration();
                yaml.loadFromString(extraData);
                BlockState state = block.getState();
                boolean changed = false;

                if (state instanceof Sign sign) {
                    restoreSignSide(yaml, "sign.front", sign.getSide(Side.FRONT));
                    restoreSignSide(yaml, "sign.back", sign.getSide(Side.BACK));
                    if (yaml.contains("sign.waxed")) sign.setWaxed(yaml.getBoolean("sign.waxed"));
                    if (yaml.contains("sign.editable")) sign.setEditable(yaml.getBoolean("sign.editable"));
                    changed = true;
                }
                if (state instanceof Banner banner) {
                    List<Pattern> patterns = new ArrayList<>();
                    for (String entry : yaml.getStringList("banner.patterns")) {
                        int split = entry.indexOf(':');
                        if (split <= 0) continue;
                        try {
                            DyeColor color = DyeColor.valueOf(entry.substring(0, split));
                            NamespacedKey key = NamespacedKey.fromString(entry.substring(split + 1));
                            PatternType type = key == null ? null : Registry.BANNER_PATTERN.get(key);
                            if (type != null) patterns.add(new Pattern(color, type));
                        } catch (IllegalArgumentException exception) {
                            debug.accept("Skipping unknown banner pattern " + entry);
                        }
                    }
                    banner.setPatterns(patterns);
                    changed = true;
                }
                if (state instanceof Skull skull) {
                    String name = yaml.getString("skull.name");
                    String id = yaml.getString("skull.id");
                    UUID uuid = null;
                    if (id != null) {
                        try {
                            uuid = UUID.fromString(id);
                        } catch (IllegalArgumentException exception) {
                            debug.accept("Skipping invalid skull profile id " + id);
                        }
                    }
                    if (uuid != null || name != null) {
                        PlayerProfile profile = uuid != null
                                ? Bukkit.createProfile(uuid, name)
                                : Bukkit.createProfile(name);
                        for (Map<?, ?> map : yaml.getMapList("skull.properties")) {
                            Object propertyName = map.get("name");
                            Object value = map.get("value");
                            Object signature = map.get("signature");
                            if (propertyName != null && value != null) {
                                profile.setProperty(new ProfileProperty(propertyName.toString(), value.toString(),
                                        signature != null ? signature.toString() : null));
                            }
                        }
                        skull.setPlayerProfile(profile);
                        changed = true;
                    }
                }
                if (state instanceof DecoratedPot pot) {
                    for (String entry : yaml.getStringList("pot.sherds")) {
                        int split = entry.indexOf(':');
                        if (split <= 0) continue;
                        try {
                            DecoratedPot.Side side = DecoratedPot.Side.valueOf(entry.substring(0, split));
                            Material material = Material.matchMaterial(entry.substring(split + 1));
                            if (material != null) pot.setSherd(side, material);
                        } catch (IllegalArgumentException exception) {
                            debug.accept("Skipping unknown pot sherd " + entry);
                        }
                    }
                    changed = true;
                }
                if (state instanceof Jukebox jukebox) {
                    ItemStack record = yaml.getItemStack("jukebox.record");
                    if (record != null) jukebox.setRecord(record);
                    changed = true;
                }
                if (state instanceof Lectern lectern && yaml.contains("lectern.page")) {
                    lectern.setPage(yaml.getInt("lectern.page", 0));
                    changed = true;
                }
                if (state instanceof Campfire campfire) {
                    List<Map<?, ?>> slots = yaml.getMapList("campfire.slots");
                    for (int index = 0; index < Math.min(slots.size(), campfire.getSize()); index++) {
                        Map<?, ?> slot = slots.get(index);
                        Object item = slot.get("item");
                        if (item instanceof ItemStack stack) campfire.setItem(index, stack);
                        Object cookTime = slot.get("cookTime");
                        if (cookTime instanceof Number number) campfire.setCookTime(index, number.intValue());
                        Object cookTotal = slot.get("cookTotal");
                        if (cookTotal instanceof Number number) campfire.setCookTimeTotal(index, number.intValue());
                        Object disabled = slot.get("disabled");
                        if (Boolean.TRUE.equals(disabled)) campfire.stopCooking(index);
                        else if (Boolean.FALSE.equals(disabled)) campfire.startCooking(index);
                    }
                    changed = true;
                }
                if (state instanceof CreatureSpawner spawner) {
                    String typeName = yaml.getString("spawner.type");
                    if (typeName != null) {
                        try {
                            spawner.setSpawnedType(EntityType.valueOf(typeName));
                        } catch (IllegalArgumentException exception) {
                            debug.accept("Skipping unknown spawner type " + typeName);
                        }
                    }
                    spawner.setDelay(yaml.getInt("spawner.delay", spawner.getDelay()));
                    spawner.setMinSpawnDelay(yaml.getInt("spawner.minDelay", spawner.getMinSpawnDelay()));
                    spawner.setMaxSpawnDelay(yaml.getInt("spawner.maxDelay", spawner.getMaxSpawnDelay()));
                    spawner.setSpawnCount(yaml.getInt("spawner.spawnCount", spawner.getSpawnCount()));
                    spawner.setMaxNearbyEntities(yaml.getInt("spawner.maxNearby", spawner.getMaxNearbyEntities()));
                    spawner.setRequiredPlayerRange(yaml.getInt("spawner.playerRange", spawner.getRequiredPlayerRange()));
                    spawner.setSpawnRange(yaml.getInt("spawner.spawnRange", spawner.getSpawnRange()));
                    changed = true;
                }
                if (state instanceof Beacon beacon) {
                    String primary = yaml.getString("beacon.primary");
                    String secondary = yaml.getString("beacon.secondary");
                    if (primary != null) {
                        NamespacedKey key = NamespacedKey.fromString(primary);
                        if (key != null) beacon.setPrimaryEffect(Registry.EFFECT.get(key));
                    }
                    if (secondary != null) {
                        NamespacedKey key = NamespacedKey.fromString(secondary);
                        if (key != null) beacon.setSecondaryEffect(Registry.EFFECT.get(key));
                    }
                    changed = true;
                }
                if (state instanceof org.bukkit.Nameable nameable && yaml.contains("customName")) {
                    String customName = yaml.getString("customName");
                    if (customName != null) {
                        nameable.customName(GsonComponentSerializer.gson().deserialize(customName));
                        changed = true;
                    }
                }

                if (changed) state.update(true, false);
            } catch (Exception exception) {
                plugin.getLogger().warning("Unable to restore block entity data for " + block.getType()
                        + " at " + block.getLocation() + ": " + exception.getMessage());
            }
        });
    }

    private void restoreSignSide(YamlConfiguration yaml, String path, SignSide side) {
        List<String> lines = yaml.getStringList(path + ".lines");
        for (int index = 0; index < Math.min(4, lines.size()); index++) {
            try {
                side.line(index, GsonComponentSerializer.gson().deserialize(lines.get(index)));
            } catch (Exception exception) {
                debug.accept("Skipping invalid sign line at " + path + "." + index);
            }
        }
        if (yaml.contains(path + ".glowing")) side.setGlowingText(yaml.getBoolean(path + ".glowing"));
        if (yaml.contains(path + ".color")) {
            try {
                side.setColor(DyeColor.valueOf(yaml.getString(path + ".color", "BLACK")));
            } catch (IllegalArgumentException exception) {
                debug.accept("Skipping invalid sign color at " + path);
            }
        }
    }

    void restoreInventory(Block block, String inventoryData) {
        if (inventoryData == null) return;
        Bukkit.getScheduler().runTask(plugin, () -> restoreInventoryImmediately(block, inventoryData));
    }
}

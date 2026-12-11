package me.dl.GravityGun;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import io.papermc.paper.entity.TeleportFlag;
import io.papermc.paper.event.player.PlayerArmSwingEvent;
import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.bukkit.*;
import org.bukkit.block.Banner;
import org.bukkit.block.Beacon;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Campfire;
import org.bukkit.block.Conduit;
import org.bukkit.block.CopperGolemStatue;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.block.DecoratedPot;
import org.bukkit.block.EnderChest;
import org.bukkit.block.Jukebox;
import org.bukkit.block.Lectern;
import org.bukkit.block.ShulkerBox;
import org.bukkit.block.Sign;
import org.bukkit.block.Skull;
import org.bukkit.block.TileState;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Rotatable;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Chest;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.entity.ItemDisplay.ItemDisplayTransform;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BannerMeta;
import org.bukkit.inventory.meta.BlockDataMeta;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class Manager implements Listener {
    private static final int DISPLAY_TELEPORT_DURATION = 2;
    private static final Material[] ROTATION_GIZMO_BLOCKS = {
            Material.RED_CONCRETE,
            Material.LIME_CONCRETE,
            Material.BLUE_CONCRETE
    };
    private static final int ROTATION_GIZMO_SEGMENTS = 16;
    private static final double ATTACHMENT_SEARCH_RADIUS = 2.0;
    private static final double ATTACHMENT_ALIGNMENT_THRESHOLD = 0.25;
    private static final double ATTACHMENT_FACE_CENTER_TOLERANCE = 0.25;
    private static final double ATTACHMENT_OUTLINE_OVERHANG = 0.03;
    private static final int ATTACHMENT_MAX_PREVIEWS = 8;
    private static final BlockFace[] ATTACHMENT_FACES = {
            BlockFace.DOWN, BlockFace.UP, BlockFace.NORTH,
            BlockFace.SOUTH, BlockFace.WEST, BlockFace.EAST
    };
    private static final Set<String> FALLING_VISUAL_TEST_BLOCK_NAMES = Set.of(
            "BELL", "BEACON", "BEEHIVE", "BEE_NEST", "CAMPFIRE",
            "CHISELED_BOOKSHELF", "CONDUIT", "CRAFTER", "DECORATED_POT",
            "ENCHANTING_TABLE", "JUKEBOX", "LECTERN", "SOUL_CAMPFIRE",
            "SPAWNER", "VAULT");
    private final Material MATERIAL = Material.CROSSBOW;
    private final MiniMessage mm = MiniMessage.miniMessage();
    private final GravityGun plugin;
    private final LanguageManager lang;
    private final BlockStateService blockStateService;

    // Параметры механики
    private String configName;
    private double range, pull_range, pull_force, launch_power;
    private double hold_distance_min, hold_distance_max, hold_distance_step;
    private double grab_cooldown, hold_max_time;
    private int hold_display_interpolation_duration;
    private double momentum_multiplier, momentum_max_speed;
    private boolean momentum_enabled, effects_enabled, display_items_enabled;
    private boolean block_attachment_enabled, chest_attachment_enabled;
    private boolean debug_enabled;

    public enum ListMode { BLACKLIST, WHITELIST, DISABLED;
        public static ListMode safeValueOf(String name) {
            try { return valueOf(name == null ? "" : name.toUpperCase(java.util.Locale.ROOT)); } catch (Exception e) { return DISABLED; }
        }
    }

    private ListMode list_entities_mode, list_blocks_mode;
    private List<EntityType> list_entity_types;
    private List<Material> list_block_types;
    private boolean allow_grab_player, allow_grab_entities, allow_grab_blocks;

    // Ключи данных
    private final NamespacedKey keyGravityGun = new NamespacedKey(GravityGun.getInstance(), "GravityGun");
    private final NamespacedKey keyGravityGunLore = new NamespacedKey(GravityGun.getInstance(), "gravity_gun_lore");
    private final NamespacedKey keyGG_is_holding = new NamespacedKey(GravityGun.getInstance(), "GG_is_holding");
    private final NamespacedKey keyGG_vx = new NamespacedKey(GravityGun.getInstance(), "GG_vx");
    private final NamespacedKey keyGG_vy = new NamespacedKey(GravityGun.getInstance(), "GG_vy");
    private final NamespacedKey keyGG_vz = new NamespacedKey(GravityGun.getInstance(), "GG_vz");
    private final NamespacedKey keyIsBlock = new NamespacedKey(GravityGun.getInstance(), "isBlock");
    private final NamespacedKey keyBlockType = new NamespacedKey(GravityGun.getInstance(), "blockType");
    private final NamespacedKey keyBlockData = new NamespacedKey(GravityGun.getInstance(), "blockData");
    private final NamespacedKey keyInventoryData = new NamespacedKey(GravityGun.getInstance(), "inventoryData");
    private final NamespacedKey keyBlockExtraData = new NamespacedKey(GravityGun.getInstance(), "blockExtraData");
    private final NamespacedKey keyUseItemDisplay = new NamespacedKey(GravityGun.getInstance(), "useItemDisplay");
    private final NamespacedKey keyBlockGroup = new NamespacedKey(GravityGun.getInstance(), "blockGroup");
    private final NamespacedKey keyBlockPart = new NamespacedKey(GravityGun.getInstance(), "blockPart");

    private final Map<Player, Entity> playerEntityMap = new HashMap<>();
    private final Map<Player, Location> playerEntityLocationMap = new HashMap<>();
    private final Map<Player, HeldMotionSample> heldMotionSamples = new HashMap<>();
    private final Map<Player, HeldBlockGroup> heldBlockGroups = new HashMap<>();
    private final Map<Player, HeldDisplayCapture> heldDisplayCaptures = new HashMap<>();
    private final Map<Player, AbstractArrow.PickupStatus> heldArrowPickupStatuses = new HashMap<>();
    private final Map<UUID, PendingArrowPickupRestore> pendingArrowPickupRestores = new HashMap<>();
    private final Map<UUID, Location> trackedImpactLocations = new HashMap<>();
    private final Map<UUID, Boolean> originalGravity = new HashMap<>();
    private final Map<UUID, Boolean> originalCollectable = new HashMap<>();
    private final Map<Player, Long> playerLastGrabTime = new HashMap<>();
    private final Map<Player, Long> playerLastMissSound = new HashMap<>();
    private final Map<Player, Long> playerGrabTime = new HashMap<>();
    private final Set<Player> actionBarPlayers = new HashSet<>();
    private final Map<UUID, Long> invulnerableEntities = new HashMap<>();
    private final FallingBlockService fallingBlockService;

    private static final BlockFace[] HORIZONTAL_FACES = {
            BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST
    };

    private static final BukkitScheduler scheduler = Bukkit.getScheduler();
    int taskId;

    private float task_i = 0.0F;
    private float task_i_sound_amb = 0.0F;
    private long currentTick;

    private static final class HeldMotionSample {
        private final World world;
        private final Vector playerPosition;
        private final Vector lookDirection;
        private final double holdDistance;
        private final Vector momentum;

        private HeldMotionSample(World world, Vector playerPosition, Vector lookDirection,
                                 double holdDistance, Vector momentum) {
            this.world = world;
            this.playerPosition = playerPosition;
            this.lookDirection = lookDirection;
            this.holdDistance = holdDistance;
            this.momentum = momentum;
        }

    }

    private static final class PendingArrowPickupRestore {
        private final AbstractArrow.PickupStatus pickupStatus;
        private BukkitTask task;

        private PendingArrowPickupRestore(AbstractArrow.PickupStatus pickupStatus) {
            this.pickupStatus = pickupStatus;
        }
    }

    private record ChestMergeCandidate(Block chestBlock, Block targetBlock, BlockFace side,
                                       double distanceSquared) {}
    private record BlockAttachmentCandidate(Block targetBlock, BlockFace face, Block anchorBlock,
                                            BlockPart contactPart, double distanceSquared) {}

    private static final class HeldBlockGroup {
        private final List<BlockPart> parts;
        private final List<Display> displays;
        private final List<Integer> displayParts;
        private final List<BlockDisplay> rotationGizmoDisplays = new ArrayList<>();
        private final float initialPlayerYaw;
        private final Vector rootVisualOffset;
        private final Quaternionf gestureRotation = new Quaternionf();
        private boolean gestureRotationUsed;
        private boolean sneakRotationActive;
        private GravityGunSettings.RotationMode rotationModeGesture = GravityGunSettings.RotationMode.DISABLED;
        private double rotationSensitivityGesture = 1.0;
        private int cameraLockIntervalGesture = 1;
        private boolean rotationGizmoGesture;
        private float normalYawAnchor;
        private float cameraBaselineYaw;
        private float cameraBaselinePitch;

        private HeldBlockGroup(List<BlockPart> parts, List<Display> displays,
                               List<Integer> displayParts, float initialPlayerYaw,
                               Vector rootVisualOffset) {
            this.parts = parts;
            this.displays = displays;
            this.displayParts = displayParts;
            this.initialPlayerYaw = initialPlayerYaw;
            this.rootVisualOffset = rootVisualOffset == null ? new Vector() : rootVisualOffset.clone();
            this.normalYawAnchor = initialPlayerYaw;
        }
    }

    private static final class HeldDisplayCapture {
        private final Entity source;
        private final ItemDisplay display;
        private final EntitySnapshot snapshot;
        private final boolean gravity;
        private final boolean invisible;
        private final boolean noPhysics;
        private final int ticksLived;
        private final Vector velocity;
        private final ItemStack itemStack;
        private final boolean projectile;
        private final int pickupDelay;
        private final boolean itemWillAge;
        private final boolean itemUnlimitedLifetime;
        private final boolean itemCanPlayerPickup;
        private final boolean itemCanMobPickup;
        private final UUID itemOwner;
        private final UUID itemThrower;
        private final int itemHealth;
        private final Firework firework;
        private final int fireworkLife;
        private final int fireworkTicksFlown;
        private final int fireworkTicksToDetonate;

        private HeldDisplayCapture(Entity source, ItemDisplay display, EntitySnapshot snapshot,
                                   boolean gravity, boolean invisible,
                                   boolean noPhysics, int ticksLived, Vector velocity,
                                   boolean projectile,
                                   ItemStack itemStack, int pickupDelay, boolean itemWillAge, boolean itemUnlimitedLifetime,
                                   boolean itemCanPlayerPickup, boolean itemCanMobPickup, UUID itemOwner,
                                   UUID itemThrower, int itemHealth, Firework firework, int fireworkLife,
                                   int fireworkTicksFlown, int fireworkTicksToDetonate) {
            this.source = source;
            this.display = display;
            this.snapshot = snapshot;
            this.gravity = gravity;
            this.invisible = invisible;
            this.noPhysics = noPhysics;
            this.ticksLived = ticksLived;
            this.velocity = velocity;
            this.itemStack = itemStack;
            this.projectile = projectile;
            this.pickupDelay = pickupDelay;
            this.itemWillAge = itemWillAge;
            this.itemUnlimitedLifetime = itemUnlimitedLifetime;
            this.itemCanPlayerPickup = itemCanPlayerPickup;
            this.itemCanMobPickup = itemCanMobPickup;
            this.itemOwner = itemOwner;
            this.itemThrower = itemThrower;
            this.itemHealth = itemHealth;
            this.firework = firework;
            this.fireworkLife = fireworkLife;
            this.fireworkTicksFlown = fireworkTicksFlown;
            this.fireworkTicksToDetonate = fireworkTicksToDetonate;
        }
    }

    public static <K, V> K getKeyByValue(Map<K, V> map, V value) {
        for (Map.Entry<K, V> entry : map.entrySet()) {
            if (Objects.equals(entry.getValue(), value)) {
                return entry.getKey();
            }
        }
        return null;
    }

    public Manager() {
        this.plugin = GravityGun.getInstance();
        this.plugin.getServer().getPluginManager().registerEvents(this, this.plugin);
        this.lang = GravityGun.langManager;
        this.blockStateService = new BlockStateService(plugin, this::debug, this::createDisplayItem);
        this.fallingBlockService = new FallingBlockService(plugin, blockStateService,
                this::createFallingVisual, this::trackImpact,
                trackedImpactLocations::remove, this::spawnBlockImpact);
        reload();
        startTickTask();
    }

    public void reload() {
        var config = GravityGun.getInstance().getConfig();

        if (config.contains("item.name")) {
            String legacyName = config.getString("item.name", "");
            if (!config.contains("item.gravity-gun.name")) {
                config.set("item.gravity-gun.name", legacyName.replace("Gravity Gun", "").trim());
            }
            config.set("item.name", null);
            config.setComments("item.gravity-gun.name", Collections.singletonList("If empty, it will use the default name from the language file"));
            plugin.saveConfig();
        }

        this.configName = config.getString("item.gravity-gun.name", "");

        this.range = clamp(config.getDouble("mechanics.grab.range", 8.0), 1.0, 64.0);
        this.grab_cooldown = clamp(config.getDouble("mechanics.grab.cooldown", 0.3), 0.0, 10.0);
        this.pull_range = clamp(config.getDouble("mechanics.pull.range", 25.0), 1.0, 64.0);
        this.pull_force = clamp(config.getDouble("mechanics.pull.force", 0.6), 0.0, 5.0);
        this.launch_power = clamp(config.getDouble("mechanics.launch.power", 2.0), 0.0, 10.0);
        this.hold_distance_min = clamp(config.getDouble("mechanics.hold.distance.min", 1.0), 0.5, 32.0);
        this.hold_distance_max = clamp(config.getDouble("mechanics.hold.distance.max", 8.0),
                this.hold_distance_min, 32.0);
        this.hold_distance_step = clamp(config.getDouble("mechanics.hold.distance.step", 1.0), 0.1, 5.0);
        this.hold_max_time = clamp(config.getDouble("mechanics.hold.max-time", 0.0), 0.0, 3600.0);
        this.hold_display_interpolation_duration = Math.max(0,
                Math.min(59, config.getInt("mechanics.hold.display-interpolation-duration", DISPLAY_TELEPORT_DURATION)));
        this.momentum_enabled = config.getBoolean("mechanics.release.momentum.enabled", true);
        this.momentum_multiplier = clamp(config.getDouble("mechanics.release.momentum.multiplier", 1.0), 0.0, 3.0);
        this.momentum_max_speed = clamp(config.getDouble("mechanics.release.momentum.max-speed", 1.5), 0.0, 4.0);
        this.display_items_enabled = config.getBoolean("mechanics.hold.display-items.enabled", true);
        this.block_attachment_enabled = config.getBoolean("mechanics.attachments.blocks.enabled", true);
        this.chest_attachment_enabled = config.getBoolean("mechanics.attachments.chests.enabled", true);
        this.effects_enabled = config.getBoolean("effects.enabled", true);
        this.debug_enabled = config.getBoolean("debug", false);

        this.allow_grab_entities = config.getBoolean("limits.entities.allow-grab", true);
        this.allow_grab_player = config.getBoolean("limits.entities.allow-grab-players", true);
        this.list_entities_mode = ListMode.safeValueOf(config.getString("limits.entities.list-mode", "BLACKLIST"));
        this.list_entity_types = config.getStringList("limits.entities.list").stream().map(s -> {
            try { return EntityType.valueOf(s); } catch (Exception e) { return null; }
        }).filter(Objects::nonNull).toList();

        this.allow_grab_blocks = config.getBoolean("limits.blocks.allow-grab", true);
        this.list_blocks_mode = ListMode.safeValueOf(config.getString("limits.blocks.list-mode", "BLACKLIST"));
        this.list_block_types = config.getStringList("limits.blocks.list").stream().map(s -> {
            try { return Material.valueOf(s); } catch (Exception e) { return null; }
        }).filter(Objects::nonNull).toList();

        for (Map.Entry<Player, HeldBlockGroup> entry : heldBlockGroups.entrySet()) {
            HeldBlockGroup group = entry.getValue();
            if (group.sneakRotationActive) {
                endSneakRotation(entry.getKey(), group, entry.getKey().getLocation().getYaw());
            }
        }
        updateHotbarItems();
    }

    private static double clamp(double value, double min, double max) {
        if (!Double.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }

    private GravityGunSettings.Values gunValues(Player player) {
        if (player == null) return GravityGun.gravityGunSettings.read(null);
        return GravityGun.gravityGunSettings.read(player.getInventory().getItemInMainHand());
    }

    private void debug(String message) {
        if (debug_enabled) plugin.getLogger().info("[debug] " + message);
    }

    private Vector clampVector(Vector vector, double maxLength) {
        if (!Double.isFinite(vector.getX()) || !Double.isFinite(vector.getY()) || !Double.isFinite(vector.getZ())) {
            return new Vector();
        }

        double lengthSquared = vector.lengthSquared();
        if (maxLength <= 0.0) return new Vector();
        if (lengthSquared > maxLength * maxLength) {
            return vector.multiply(maxLength / Math.sqrt(lengthSquared));
        }
        return vector;
    }

    private double holdDistance(Player player) {
        Location offset = playerEntityLocationMap.get(player);
        return offset == null ? 0.0 : offset.toVector().length();
    }

    private void initializeHeldMotion(Player player, double distance) {
        heldMotionSamples.put(player, new HeldMotionSample(
                player.getWorld(),
                player.getLocation().toVector(),
                player.getEyeLocation().getDirection().normalize(),
                distance,
                new Vector()
        ));
    }

    private void spawnEntityEffect(Entity entity, Particle particle, int count, double spread, double extra) {
        if (entity == null || !entity.isValid()) return;
        boolean enabled = effects_enabled;
        for (Map.Entry<Player, Entity> held : playerEntityMap.entrySet()) {
            if (held.getValue() != null && held.getValue().equals(entity)) {
                enabled = gunValues(held.getKey()).effects();
                break;
            }
        }
        if (!enabled) return;
        Location location = entity.getLocation().add(0, entity.getHeight() / 2.0, 0);
        location.getWorld().spawnParticle(particle, location, count, spread, spread, spread, extra);
    }

    private void trackImpact(Entity entity) {
        if (effects_enabled && entity != null && entity.isValid()) {
            trackedImpactLocations.put(entity.getUniqueId(), entity.getLocation().clone());
        }
    }

    private void updateTrackedImpacts() {
        if (!effects_enabled) {
            trackedImpactLocations.clear();
            return;
        }

        Iterator<Map.Entry<UUID, Location>> iterator = trackedImpactLocations.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Location> entry = iterator.next();
            Entity entity = Bukkit.getEntity(entry.getKey());
            if (entity == null || !entity.isValid()) {
                iterator.remove();
                continue;
            }

            Location previous = entry.getValue();
            Location current = entity.getLocation();
            if (previous.getWorld() != current.getWorld()) {
                entry.setValue(current.clone());
                continue;
            }

            Vector movement = current.toVector().subtract(previous.toVector());
            entry.setValue(current.clone());
            double distance = movement.length();
            if (distance < 0.05) {
                if (entity.getVelocity().lengthSquared() < 0.0025) iterator.remove();
                continue;
            }
            if (distance > 8.0) continue;

            RayTraceResult hit = current.getWorld().rayTraceBlocks(
                    previous, movement.clone().normalize(), distance,
                    FluidCollisionMode.NEVER, true
            );
            if (hit != null && hit.getHitBlock() != null) {
                spawnBlockImpact(hit.getHitPosition().toLocation(current.getWorld()), hit.getHitBlock());
                iterator.remove();
            } else if (entity.getVelocity().lengthSquared() < 0.0025) {
                iterator.remove();
            }
        }
    }





    private void spawnBlockImpact(Location location, Block block) {
        if (!effects_enabled || location == null || block == null) return;
        if (block.getType().isAir() || block.isReplaceable()) {
            block = block.getRelative(0, -1, 0);
        }
        location.getWorld().spawnParticle(Particle.BLOCK, location, 18, 0.15, 0.15, 0.15,
                block.getBlockData());
        location.getWorld().spawnParticle(Particle.CLOUD, location, 4, 0.1, 0.1, 0.1, 0.01);
    }

    private Vector sampleHeldMotion(Player player, double distance) {
        GravityGunSettings.Values gun = gunValues(player);
        if (!gun.momentumEnabled()) return new Vector();

        Vector position = player.getLocation().toVector();
        Vector direction = player.getEyeLocation().getDirection().normalize();
        HeldMotionSample previous = heldMotionSamples.get(player);
        if (previous == null || previous.world != player.getWorld()) {
            initializeHeldMotion(player, distance);
            return new Vector();
        }

        Vector playerDelta = position.clone().subtract(previous.playerPosition);
        if (playerDelta.lengthSquared() > 16.0) {
            initializeHeldMotion(player, distance);
            return new Vector();
        }

        Vector movement = player.getVelocity().clone();
        if (movement.lengthSquared() < 1.0E-4) {
            movement = playerDelta;
        }
        Vector cameraMovement = direction.clone().subtract(previous.lookDirection).multiply(previous.holdDistance);
        Vector currentMomentum = clampVector(movement.add(cameraMovement), gun.momentumMaxSpeed());
        Vector smoothedMomentum = clampVector(previous.momentum.clone().multiply(0.35)
                .add(currentMomentum.multiply(0.65)), gun.momentumMaxSpeed());

        heldMotionSamples.put(player, new HeldMotionSample(
                player.getWorld(), position, direction, distance, smoothedMomentum.clone()
        ));
        return clampVector(smoothedMomentum.multiply(gun.momentumMultiplier()), gun.momentumMaxSpeed());
    }

    /**
     * Обновляет имена предметов во всех инвентарях согласно текущей локализации
     */
    private void updateHotbarItems() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            updateHotbarItems(player);
        }
    }

    private void updateHotbarItems(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            updateGravityGun(item, player);
        }
    }

    public void updateGravityGun(ItemStack item, Player player) {
        if (isGravityGun(item)) {
            List<Component> managedLore = createGravityGunLore(item, player);
            String managedLoreText = String.join("\n", managedLore.stream()
                    .map(PlainTextComponentSerializer.plainText()::serialize)
                    .toList());
            item.editMeta(meta -> {
                if (configName != "") {
                    meta.displayName(mm.deserialize(configName));
                } else {
                    // Если в конфиге пусто, берем из локализации игрока
                    meta.displayName(lang.getMessage(player, "item.gravity-gun.name", "<gold>Gravity Gun"));
                }

                var pdc = meta.getPersistentDataContainer();
                List<Component> lore = new ArrayList<>(meta.lore() == null ? List.of() : meta.lore());
                String previousManagedLore = pdc.get(keyGravityGunLore, PersistentDataType.STRING);
                if (previousManagedLore != null) {
                    List<String> previousLines = List.of(previousManagedLore.split("\n", -1));
                    lore.removeIf(line -> previousLines.contains(
                            PlainTextComponentSerializer.plainText().serialize(line)));
                }
                lore.addAll(managedLore);
                meta.lore(lore);
                pdc.set(keyGravityGunLore, PersistentDataType.STRING, managedLoreText);
            });
        }
    }

    private List<Component> createGravityGunLore(ItemStack item, Player player) {
        GravityGunSettings.Values values = GravityGun.gravityGunSettings.read(item);
        List<Component> lore = new ArrayList<>();
        lore.add(lang.getMessage(player, "lore.header", "<gold>This gun's settings <dark_gray>(/gg edit)</dark_gray>"));
        lore.add(lang.getMessage(player, "lore.grab", "<gray>Grab: <white><range> blocks <gray>| cooldown <white><cooldown>s",
                Placeholder.unparsed("range", formatSetting(values.grabRange())),
                Placeholder.unparsed("cooldown", formatSetting(values.grabCooldown()))));
        lore.add(lang.getMessage(player, "lore.pull", "<gray>Pull: <white><range> blocks <gray>| force <white><force>",
                Placeholder.unparsed("range", formatSetting(values.pullRange())),
                Placeholder.unparsed("force", formatSetting(values.pullForce()))));
        lore.add(lang.getMessage(player, "lore.hold-distance", "<gray>Hold distance: <white><min>–<max> blocks <gray>| step <white><step>",
                Placeholder.unparsed("min", formatSetting(values.holdMin())),
                Placeholder.unparsed("max", formatSetting(values.holdMax())),
                Placeholder.unparsed("step", formatSetting(values.holdStep()))));
        String holdTime = values.holdMaxTime() == 0
                ? PlainTextComponentSerializer.plainText().serialize(lang.getMessage(player, "lore.unlimited", "unlimited"))
                : formatSetting(values.holdMaxTime()) + "s";
        lore.add(lang.getMessage(player, "lore.hold-time", "<gray>Max hold time: <white><time>",
                Placeholder.unparsed("time", holdTime)));
        String rotationMode = switch (values.rotationMode()) {
            case LOCKED -> PlainTextComponentSerializer.plainText().serialize(
                    lang.getMessage(player, "dialog.rotation.mode.locked", "Camera Lock"));
            case FREE_LOOK -> PlainTextComponentSerializer.plainText().serialize(
                    lang.getMessage(player, "dialog.rotation.mode.free-look", "Free Look"));
            case DISABLED -> PlainTextComponentSerializer.plainText().serialize(
                    lang.getMessage(player, "dialog.rotation.mode.disabled", "Disabled"));
        };
        lore.add(lang.getMessage(player, "lore.rotation", "<gray>Block rotation (Shift): <white><mode>",
                Placeholder.unparsed("mode", rotationMode)));
        lore.add(lang.getMessage(player, "lore.rotation-sensitivity",
                "<gray>Rotation sensitivity: <white><sensitivity>×",
                Placeholder.unparsed("sensitivity", formatSetting(values.rotationSensitivity()))));
        lore.add(lang.getMessage(player, "lore.rotation-gizmo", "<gray>Axis rings: <white><enabled>",
                Placeholder.unparsed("enabled", settingEnabled(player, values.rotationGizmoEnabled()))));
        if (values.rotationMode() == GravityGunSettings.RotationMode.LOCKED) {
            lore.add(lang.getMessage(player, "lore.rotation-lock-interval",
                    "<gray>Camera correction interval: <white><ticks> ticks",
                    Placeholder.unparsed("ticks", Integer.toString(values.rotationLockInterval()))));
        }
        lore.add(lang.getMessage(player, "lore.launch-momentum",
                "<gray>Launch: <white><power> <gray>| momentum <white><enabled> <gray>(×<multiplier>, max <speed>)",
                Placeholder.unparsed("power", formatSetting(values.launchPower())),
                Placeholder.unparsed("enabled", settingEnabled(player, values.momentumEnabled())),
                Placeholder.unparsed("multiplier", formatSetting(values.momentumMultiplier())),
                Placeholder.unparsed("speed", formatSetting(values.momentumMaxSpeed()))));
        lore.add(lang.getMessage(player, "lore.visual-effects",
                "<gray>Effects: <white><effects> <gray>| item displays: <white><items>",
                Placeholder.unparsed("effects", settingEnabled(player, values.effects())),
                Placeholder.unparsed("items", settingEnabled(player, values.displayItems()))));
        lore.add(lang.getMessage(player, "lore.entity-limits",
                "<gray>Entities: <white><entities> <gray>| players: <white><players> <gray>| <list>",
                Placeholder.unparsed("entities", settingEnabled(player, values.allowEntities())),
                Placeholder.unparsed("players", settingEnabled(player, values.allowPlayers())),
                Placeholder.unparsed("list", listSummary(player, values.entityListMode(),
                        values.entityTypes().stream().map(Enum::name).toList()))));
        lore.add(lang.getMessage(player, "lore.block-limits",
                "<gray>Blocks: <white><blocks> <gray>| <list>",
                Placeholder.unparsed("blocks", settingEnabled(player, values.allowBlocks())),
                Placeholder.unparsed("list", listSummary(player, values.blockListMode(),
                        values.blockTypes().stream().map(Enum::name).toList()))));
        return lore;
    }

    private String settingEnabled(Player player, boolean value) {
        return PlainTextComponentSerializer.plainText().serialize(lang.getMessage(player,
                value ? "lore.enabled" : "lore.disabled", value ? "on" : "off"));
    }

    private static String formatSetting(double value) {
        return String.format(Locale.ROOT, "%.2f", value).replaceAll("\\.?0+$", "");
    }

    private String listSummary(Player player, ListMode mode, List<String> values) {
        String key = switch (mode) {
            case DISABLED -> "lore.list.disabled";
            case BLACKLIST -> "lore.list.blacklist";
            case WHITELIST -> "lore.list.whitelist";
        };
        String label = PlainTextComponentSerializer.plainText().serialize(lang.getMessage(player, key,
                switch (mode) {
                    case DISABLED -> "list off";
                    case BLACKLIST -> "blacklist";
                    case WHITELIST -> "whitelist";
                }));
        if (mode == ListMode.DISABLED || values.isEmpty()) return label;
        String joined = String.join(", ", values);
        if (joined.length() > 90) joined = joined.substring(0, 87) + "...";
        return label + ": " + joined;
    }

    public void refreshGravityGun(ItemStack item, Player player) {
        updateGravityGun(item, player);
    }

    /**
     * Создает предмет Грави-пушки для конкретного игрока
     */
    public ItemStack makeGravityGun(Player player) {
        ItemStack itemStack = new ItemStack(MATERIAL, 1);
        itemStack.editMeta(im -> {
            if (im instanceof CrossbowMeta cm) {
                CustomModelDataComponent cmd = cm.getCustomModelDataComponent();
                cmd.setStrings(List.of("gravity-gun"));
                cm.setCustomModelDataComponent(cmd);
            }
            im.getPersistentDataContainer().set(this.keyGravityGun, PersistentDataType.BOOLEAN, true);
        });
        updateGravityGun(itemStack, player);
        return itemStack;
    }

    public void giveTool(Player player) {
        player.getInventory().addItem(makeGravityGun(player));
    }

    public boolean isGravityGun(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(keyGravityGun, PersistentDataType.BOOLEAN);
    }

    private void startTickTask() {
        taskId = scheduler.runTaskTimer(GravityGun.getInstance(), () -> {
            currentTick++;
            task_i = (task_i >= 5.0F) ? 0.0F : task_i + 1.0F;
            task_i_sound_amb = (task_i_sound_amb >= 20.0F) ? 0.0F : task_i_sound_amb + 1.0F;

            fallingBlockService.updateVisuals();
            updateTrackedImpacts();
            List<Player> toRelease = new ArrayList<>();

            playerEntityMap.forEach((player, entity) -> {
                if (entity == null || !entity.isValid()) {
                    toRelease.add(player);
                    return;
                }
                GravityGunSettings.Values gun = gunValues(player);

                Location offset = this.playerEntityLocationMap.get(player);
                Location eye = player.getEyeLocation();

                if (offset == null) {
                    toRelease.add(player);
                    return;
                }
                double radius = offset.length();
                sampleHeldMotion(player, radius);
                double yawRad = Math.toRadians(90.0 + eye.getYaw());
                double pitchRad = -Math.toRadians(eye.getPitch());
                double ox = radius * Math.cos(yawRad) * Math.cos(pitchRad);
                double oy = radius * Math.sin(pitchRad);
                double oz = radius * Math.sin(yawRad) * Math.cos(pitchRad);
                Location targetLoc = heldTargetLocation(player, entity, offset);

                targetLoc = findSafeTarget(entity, targetLoc);
                if (targetLoc == null) return;

                if (targetLoc.distance(entity.getLocation()) > 2.0) {
                    invulnerableEntities.put(entity.getUniqueId(), System.currentTimeMillis() + 1000);
                }

                // Проверка на максимальную дистанцию удержания
                double currentDist = player.getLocation().distance(entity.getLocation());

                if (entity instanceof Player targetPlayer) {
                    // 1. Увеличиваем буфер дистанции для игроков (например, до +12 блоков),
                    // так как они движутся по инерции и могут слегка отставать от луча пушки
                    if (currentDist > gun.holdMax() * 2) {
                        release(player);
                        return; // Выходим из итерации, так как игрока отпустило
                    }

                    // 2. Рассчитываем вектор до целевой точки
                    Vector velocity = targetLoc.toVector().subtract(targetPlayer.getLocation().toVector());
                    double distanceSq = velocity.lengthSquared();

                    // Если расстояние совсем критическое (например, застрял в стене или жесткий лаг)
                    if (distanceSq > 33.0) { // > 3  блоков
                        // Принудительно притягиваем телепортом, чтобы не потерять
                        targetPlayer.teleportAsync(targetLoc,
                                org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN,
                                TeleportFlag.Relative.VELOCITY_ROTATION
                        );
                    } else {
                        // Ограничиваем максимальную силу рывка, чтобы игрока не уносило "в космос"
                        // Множитель 1.25 дает хороший баланс между скоростью отклика и стабильностью
                        if (distanceSq > 1.0) {
                            velocity.normalize().multiply(1.25);
                        }

                        // Применяем плавную скорость
                        targetPlayer.setVelocity(velocity);
                    }
                } else {
                    // Логика для обычных мобов/блоков (остается без изменений)
                    if (currentDist > gun.holdMax() + 5.0) {
                        toRelease.add(player);
                        return;
                    }
                    if (heldBlockGroups.containsKey(player)) {
                        // The group moves every visual part, including the root display, itself.
                        updateHeldBlockGroup(player, targetLoc);
                    } else if (heldDisplayCaptures.containsKey(player)) {
                        updateHeldDisplayCapture(player, targetLoc);
                    } else {
                        entity.teleportAsync(targetLoc);
                    }
                }

                if (task_i == 0.0F && !heldDisplayCaptures.containsKey(player)) {
                    PersistentDataContainer pdc = entity.getPersistentDataContainer();
                    entity.setVelocity(new Vector(ox - pdc.getOrDefault(keyGG_vx, PersistentDataType.FLOAT, (float)ox),
                            oy - pdc.getOrDefault(keyGG_vy, PersistentDataType.FLOAT, (float)oy),
                            oz - pdc.getOrDefault(keyGG_vz, PersistentDataType.FLOAT, (float)oz)));
                    pdc.set(keyGG_vx, PersistentDataType.FLOAT, (float)ox);
                    pdc.set(keyGG_vy, PersistentDataType.FLOAT, (float)oy);
                    pdc.set(keyGG_vz, PersistentDataType.FLOAT, (float)oz);
                    spawnEntityEffect(entity, Particle.END_ROD, 2, 0.08, 0.0);
                }

                if (gun.holdMaxTime() > 0 && (System.currentTimeMillis() - playerGrabTime.get(player)) > gun.holdMaxTime() * 1000) {
                    toRelease.add(player);
                }

                if (task_i_sound_amb == 0) player.getWorld().playSound(player, Sound.BLOCK_BEACON_AMBIENT, 0.5f, 1.5f);

            });

            for (Player p : toRelease) {
                release(p);
            }
            updateActionBars();
        }, 1L, 1L).getTaskId();
    }

    private void updateActionBars() {
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            Component status = getActionBarStatus(player, now);
            if (status == null) {
                if (actionBarPlayers.remove(player)) player.sendActionBar(Component.empty());
                continue;
            }
            player.sendActionBar(status);
            actionBarPlayers.add(player);
        }
    }

    private Component getActionBarStatus(Player player, long now) {
        if (!isGravityGun(player.getInventory().getItemInMainHand())) return null;

        GravityGunSettings.Values gun = gunValues(player);
        Long grabbedAt = playerGrabTime.get(player);
        if (gun.holdMaxTime() > 0 && playerEntityMap.containsKey(player) && grabbedAt != null) {
            double remaining = gun.holdMaxTime() - (now - grabbedAt) / 1000.0;
            if (remaining > 0) {
                return GravityGun.langManager.getMessage(player, "message.actionbar.hold-time",
                        "<gold>Object release in: <white><time>s",
                        Placeholder.unparsed("time", String.format(Locale.ROOT, "%.1f", remaining)));
            }
        }
        if (playerEntityMap.containsKey(player)) return null;

        long cooldownMillis = Math.round(gun.grabCooldown() * 1000);
        long lastGrab = playerLastGrabTime.getOrDefault(player, 0L);
        long remainingMillis = cooldownMillis - (now - lastGrab);
        if (remainingMillis <= 0) return null;

        return GravityGun.langManager.getMessage(player, "message.actionbar.cooldown",
                "<gold>Gravity Gun cooldown: <white><time>s",
                Placeholder.unparsed("time", String.format(Locale.ROOT, "%.1f", remainingMillis / 1000.0)));
    }

    private Location findSafeTarget(Entity entity, Location target) {
        if (entity == null || target == null || entity.getWorld() != target.getWorld()) return null;

        Location current = entity.getLocation();
        if (canEntityTeleportSafely(entity, target)) return target;

        Vector movement = target.toVector().subtract(current.toVector());
        int steps = Math.max(1, (int) Math.ceil(movement.length() / 0.2));
        for (int step = steps - 1; step >= 0; step--) {
            double fraction = (double) step / steps;
            Location candidate = current.clone().add(movement.clone().multiply(fraction));
            candidate.setYaw(target.getYaw());
            candidate.setPitch(target.getPitch());
            if (canEntityTeleportSafely(entity, candidate)) return candidate;
        }
        return null;
    }

    private Location heldTargetLocation(Player player, Entity entity, Location offset) {
        Location eye = player.getEyeLocation();
        double radius = offset.length();
        double yawRad = Math.toRadians(90.0 + eye.getYaw());
        double pitchRad = -Math.toRadians(eye.getPitch());
        double x = radius * Math.cos(yawRad) * Math.cos(pitchRad);
        double y = radius * Math.sin(pitchRad);
        double z = radius * Math.sin(yawRad) * Math.cos(pitchRad);
        float yaw = entity instanceof Player targetPlayer ? targetPlayer.getEyeLocation().getYaw() : eye.getYaw();
        float pitch = entity instanceof Player targetPlayer ? targetPlayer.getEyeLocation().getPitch() : 0.0F;
        Location target = new Location(player.getWorld(), eye.getX() + x, eye.getY() + y, eye.getZ() + z, yaw, pitch);
        if (entity instanceof Display && heldBlockGroups.containsKey(player)) {
            target.setYaw(0.0F);
            target.setPitch(0.0F);
        }
        return target;
    }

    private void teleportHeldEntityToWorld(Player player, Entity entity, Location target) {
        HeldBlockGroup blockGroup = heldBlockGroups.get(player);
        if (entity instanceof Display && blockGroup != null) {
            Quaternionf rotation = heldBlockRotation(blockGroup, player);
            Vector visualOffset = transformVector(rotation, blockGroup.rootVisualOffset);
            for (int index = 0; index < blockGroup.displays.size(); index++) {
                BlockPart part = blockGroup.parts.get(blockGroup.displayParts.get(index));
                Display display = blockGroup.displays.get(index);
                BlockData data = Bukkit.createBlockData(part.blockData);
                applyDisplayTransform(display, part, data, rotation, itemDisplayBaseRotation(part, data));
                Vector partOffset = transformVector(rotation, new Vector(part.x, part.y, part.z)).add(visualOffset);
                Location displayTarget = target.clone().add(partOffset);
                displayTarget.setYaw(0.0F);
                displayTarget.setPitch(0.0F);
                teleportAsync(display, displayTarget);
            }
            return;
        }

        HeldDisplayCapture displayCapture = heldDisplayCaptures.get(player);
        if (displayCapture != null) {
            if (displayCapture.projectile) {
                Entity source = displayCapture.source;
                if (source.isValid()) {
                    source.setVelocity(new Vector());
                    teleportAsync(source, target);
                }
            } else if (displayCapture.display != null && displayCapture.display.isValid()) {
                teleportAsync(displayCapture.display, target);
            }
            return;
        }
        teleportAsync(entity, target);
    }

    private void teleportAsync(Entity entity, Location target) {
        entity.teleportAsync(target).whenComplete((success, error) -> {
            if (error != null) {
                plugin.getLogger().warning("Unable to move held " + entity.getType() + " to "
                        + target.getWorld().getName() + ": " + error.getMessage());
            } else if (!Boolean.TRUE.equals(success)) {
                plugin.getLogger().warning("Teleport of held " + entity.getType() + " to "
                        + target.getWorld().getName() + " was cancelled");
            }
        });
    }

    private boolean canEntityTeleportSafely(Entity entity, Location location) {
        if (entity == null || location == null || entity.getWorld() != location.getWorld()) return false;

        Location current = entity.getLocation();
        Vector offset = location.toVector().subtract(current.toVector());
        BoundingBox targetBox = entity.getBoundingBox().clone().shift(offset);
        World world = location.getWorld();
        int minX = (int) Math.floor(targetBox.getMinX());
        int minY = (int) Math.floor(targetBox.getMinY());
        int minZ = (int) Math.floor(targetBox.getMinZ());
        int maxX = (int) Math.floor(targetBox.getMaxX());
        int maxY = (int) Math.floor(targetBox.getMaxY());
        int maxZ = (int) Math.floor(targetBox.getMaxZ());

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;

                    Block block = world.getBlockAt(x, y, z);
                    if (block.isPassable()) continue;

                    for (BoundingBox collisionBox : block.getCollisionShape().getBoundingBoxes()) {
                        if (collisionBox.clone().shift(x, y, z).overlaps(targetBox)) return false;
                    }
                }
            }
        }
        return true;
    }

    // --- Обработка событий ---

    // Прокрутка колесом мыши
    @EventHandler
    public void onHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        if (!playerEntityMap.containsKey(player)) return;

        int diff = event.getNewSlot() - event.getPreviousSlot();
        if (diff == 0) return;
        // Обработка прокрутки через край (0 -> 8 или 8 -> 0)
        if (diff > 5) diff = -1; else if (diff < -5) diff = 1;

        Location offset = playerEntityLocationMap.get(player);
        if (offset == null) return;
        double dist = offset.length();
        if (dist == 0.0) return;
        event.setCancelled(true);
        GravityGunSettings.Values gun = gunValues(player);
        double newDist = Math.max(gun.holdMin(), Math.min(gun.holdMax(), dist + (diff > 0 ? -1 : 1) * gun.holdStep()));

        offset.multiply(newDist / dist);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSneakToggle(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        HeldBlockGroup group = heldBlockGroups.get(player);
        if (group == null) return;

        if (event.isSneaking()) {
            if (isGravityGun(player.getInventory().getItemInMainHand())
                    && gunValues(player).rotationMode() != GravityGunSettings.RotationMode.DISABLED) {
                beginSneakRotation(player, group);
            }
        } else if (group.sneakRotationActive) {
            endSneakRotation(player, group, player.getLocation().getYaw());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSneakRotationLook(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        HeldBlockGroup group = heldBlockGroups.get(player);
        Location to = event.getTo();
        if (group == null || to == null || !group.sneakRotationActive) return;

        if (!player.isSneaking() || !isGravityGun(player.getInventory().getItemInMainHand())
                || gunValues(player).rotationMode() == GravityGunSettings.RotationMode.DISABLED) {
            endSneakRotation(player, group, event.getFrom().getYaw());
            return;
        }

        Location from = event.getFrom();
        float yawDelta = yawDelta(from.getYaw(), to.getYaw());
        float pitchDelta = to.getPitch() - from.getPitch();
        if (yawDelta != 0.0F || pitchDelta != 0.0F) {
            Quaternionf yawRotation = new Quaternionf()
                    .rotationY((float) Math.toRadians(-yawDelta * group.rotationSensitivityGesture));
            double cameraYaw = Math.toRadians(group.cameraBaselineYaw);
            Quaternionf pitchRotation = new Quaternionf()
                    .rotationAxis((float) Math.toRadians(-pitchDelta * group.rotationSensitivityGesture),
                            (float) Math.cos(cameraYaw), 0.0f, (float) Math.sin(cameraYaw));
            Quaternionf delta = yawRotation.mul(pitchRotation);
            group.gestureRotation.set(delta.mul(group.gestureRotation)).normalize();
        }

        if (group.rotationModeGesture == GravityGunSettings.RotationMode.LOCKED
                && currentTick % group.cameraLockIntervalGesture == 0) {
            Location lockedView = to.clone();
            lockedView.setYaw(group.cameraBaselineYaw);
            lockedView.setPitch(group.cameraBaselinePitch);
            event.setTo(lockedView);
        }
    }

    private void beginSneakRotation(Player player, HeldBlockGroup group) {
        if (group.sneakRotationActive) return;
        GravityGunSettings.Values values = gunValues(player);
        if (values.rotationMode() == GravityGunSettings.RotationMode.DISABLED) return;
        float yaw = player.getLocation().getYaw();
        float pitch = player.getLocation().getPitch();
        if (group.gestureRotationUsed) {
            group.gestureRotation.set(heldBlockRotation(group, player));
        } else {
            float existingYaw = yawDelta(group.initialPlayerYaw, yaw);
            group.gestureRotation.rotationY((float) Math.toRadians(-existingYaw));
            group.gestureRotationUsed = true;
        }
        group.cameraBaselineYaw = yaw;
        group.cameraBaselinePitch = pitch;
        group.rotationModeGesture = values.rotationMode();
        group.rotationSensitivityGesture = values.rotationSensitivity();
        group.cameraLockIntervalGesture = values.rotationLockInterval();
        group.rotationGizmoGesture = values.rotationGizmoEnabled();
        group.normalYawAnchor = yaw;
        group.sneakRotationActive = true;
    }

    private void restoreFreeLookCamera(Player player, HeldBlockGroup group) {
        if (group.rotationModeGesture == GravityGunSettings.RotationMode.FREE_LOOK && player.isOnline()) {
            player.setRotation(group.cameraBaselineYaw, group.cameraBaselinePitch);
        }
    }

    private void endSneakRotation(Player player, HeldBlockGroup group, float currentYaw) {
        group.sneakRotationActive = false;
        clearRotationGizmo(group);
        if (group.rotationModeGesture == GravityGunSettings.RotationMode.FREE_LOOK) {
            group.normalYawAnchor = group.cameraBaselineYaw;
            restoreFreeLookCamera(player, group);
        } else {
            group.normalYawAnchor = currentYaw;
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (event.getHand() == EquipmentSlot.OFF_HAND) return;

        Action action = event.getAction();
        boolean left_key = action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK;
        boolean right_key = action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
        // PHYSICAL and other non-click actions (sculk sensors, trampling, etc.) must stay untouched.
        if (!left_key && !right_key) return;

        ItemStack item = player.getInventory().getItemInMainHand();
        if (!isGravityGun(item)) return;

        event.setCancelled(true);

        long now = System.currentTimeMillis();
        if (playerLastGrabTime.getOrDefault(player, 0L) + 200 > now) return;

        if (playerEntityMap.containsKey(player)) {
            if (left_key) launch(player); else release(player);
            playerLastGrabTime.put(player, now);
            return;
        }

        if (right_key) {
            GravityGunSettings.Values gun = gunValues(player);
            RayTraceResult res = player.getWorld().rayTrace(player.getEyeLocation(), player.getEyeLocation().getDirection(), gun.grabRange(), FluidCollisionMode.NEVER, true, 0.5, e -> e != player);
            if (res != null) {
                if (res.getHitEntity() != null) {
                    Entity hit = fallingBlockService.resolveVisual(res.getHitEntity());
                    if (isValidTarget(hit, gun)) {
                        grab(player, hit, item);
                        return;
                    }
                } else if (res.getHitBlock() != null && gun.allowBlocks() && isAllowMaterial(res.getHitBlock().getType(), gun)) {
                    grabBlock(player, res.getHitBlock(), item);
                    return;
                }
            } else {
                // Попытка притягивания (Pull)
                RayTraceResult pullRes = player.getWorld().rayTraceEntities(player.getEyeLocation(), player.getEyeLocation().getDirection(), gun.pullRange(), 1.0, e -> e != player && isValidTarget(e, gun));
                if (pullRes != null && pullRes.getHitEntity() != null) {
                    pull(pullRes.getHitEntity(), player);
                    return;
                } else {
                    RayTraceResult entityRes = player.getWorld().rayTraceEntities(player.getEyeLocation(), player.getEyeLocation().getDirection(), gun.grabRange(), 1.0, e -> e != player && isValidTarget(e, gun));
                    if (entityRes != null && entityRes.getHitEntity() != null) {
                        grab(player, entityRes.getHitEntity(), item);
                        playerLastGrabTime.put(player, now);
                        return;
                    }
                }

            }
        }
        playMissSound(player);
    }

    /**
     * Left-clicking a held projectile attacks it instead of empty air, so the
     * server suppresses {@link PlayerInteractEvent} for that click. The arm
     * swing is still sent, which lets the gun launch the projectile normally.
     */
    @EventHandler
    public void onArmSwing(PlayerArmSwingEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        if (!isGravityGun(player.getInventory().getItemInMainHand())) return;

        Entity held = playerEntityMap.get(player);
        if (!(held instanceof Projectile) && !(held instanceof Item)) return;

        long now = System.currentTimeMillis();
        if (playerLastGrabTime.getOrDefault(player, 0L) + 200 > now) return;
        playerLastGrabTime.put(player, now);
        launch(player);
    }

    private void playMissSound(Player player) {
        long now = System.currentTimeMillis();
        if (now - playerLastMissSound.getOrDefault(player, 0L) < 400L) return;
        playerLastMissSound.put(player, now);
        player.playSound(player.getLocation(), Sound.ITEM_TRIDENT_THROW, 1f, 0f);
    }

    private boolean isValidTarget(Entity e) {
        return isValidTarget(e, null);
    }

    private boolean isValidTarget(Entity e, GravityGunSettings.Values gun) {
        if (e == null) return false;
        if ((e instanceof BlockDisplay || e instanceof ItemDisplay)
                && e.getPersistentDataContainer().has(keyGG_is_holding, PersistentDataType.BOOLEAN)) return false;
        if (gun == null) gun = GravityGun.gravityGunSettings.read(null);
        if (e instanceof Player && !gun.allowPlayers()) return false;
        if (!gun.allowEntities()) return false;
        return isAllowEntityType(e.getType(), gun);
    }

    void grab(Player player, Entity entity, ItemStack gravityGun) {
        GravityGunSettings.Values gun = GravityGun.gravityGunSettings.read(gravityGun);
        long now = System.currentTimeMillis();
        if (playerLastGrabTime.containsKey(player) && (now - playerLastGrabTime.get(player)) < gun.grabCooldown() * 1000) {
            return;
        }
        playerLastGrabTime.put(player, now);
        HeldBlockGroup carriedBlockGroup = null;
        HeldDisplayCapture displayCapture = null;
        AbstractArrow.PickupStatus arrowPickupStatus = null;
        if (entity instanceof AbstractArrow arrow) {
            PendingArrowPickupRestore pendingRestore = pendingArrowPickupRestores.remove(arrow.getUniqueId());
            if (pendingRestore != null) {
                pendingRestore.task.cancel();
                arrowPickupStatus = pendingRestore.pickupStatus;
            } else {
                arrowPickupStatus = arrow.getPickupStatus();
            }
        }

        if (gun.displayItems() && (entity instanceof Item || entity instanceof Projectile)) {
            displayCapture = createHeldDisplayCapture(player, entity);
            if (displayCapture != null) {
                entity = displayCapture.display != null ? displayCapture.display : displayCapture.source;
            }
        }

        if (entity.getPersistentDataContainer().has(keyIsBlock, PersistentDataType.BOOLEAN)) {
            if (entity.getPersistentDataContainer().get(keyIsBlock, PersistentDataType.BOOLEAN)) {
                if (entity instanceof FallingBlock fallingBlock) {
                    PersistentDataContainer pdc_fb = fallingBlock.getPersistentDataContainer();
                    String groupId = pdc_fb.get(keyBlockGroup, PersistentDataType.STRING);
                    FallingBlockGroup fallingGroup = null;
                    if (groupId != null) {
                        try {
                            fallingGroup = fallingBlockService.group(groupId);
                        } catch (IllegalArgumentException ignored) {
                            plugin.getLogger().warning("Invalid captured block group identifier on " + fallingBlock.getUniqueId());
                        }
                    }

                    if (fallingGroup == null) {
                        String blockData = pdc_fb.get(keyBlockData, PersistentDataType.STRING);
                        if (blockData == null) return;
                        BlockPart part = new BlockPart(0, 0, 0, blockData,
                                pdc_fb.get(keyInventoryData, PersistentDataType.STRING),
                                pdc_fb.get(keyBlockExtraData, PersistentDataType.STRING),
                                pdc_fb.getOrDefault(keyUseItemDisplay, PersistentDataType.BOOLEAN, false));
                        Display display = spawnBlockDisplay(fallingBlock.getLocation(), part, fallingBlock.getBlockData(), hold_display_interpolation_duration);
                        setHeldBlockData(display, part);
                        fallingBlockService.removeVisual(fallingBlock);
                        fallingBlock.remove();
                        entity = display;
                        carriedBlockGroup = new HeldBlockGroup(
                                List.of(part), List.of(display), List.of(0), player.getLocation().getYaw(),
                                new Vector()
                        );
                    } else {
                        int clickedPart = pdc_fb.getOrDefault(keyBlockPart, PersistentDataType.INTEGER, 0);
                        if (clickedPart < 0 || clickedPart >= fallingGroup.parts.size()) return;

                        List<Integer> order = new ArrayList<>();
                        order.add(clickedPart);
                        for (int index = 0; index < fallingGroup.parts.size(); index++) {
                            if (index != clickedPart) order.add(index);
                        }

                        BlockPart anchor = fallingGroup.parts.get(clickedPart);
                        List<BlockPart> parts = new ArrayList<>();
                        List<Display> displays = new ArrayList<>();
                        List<Integer> displayParts = new ArrayList<>();
                        Location rootLocation = fallingBlock.getLocation();
                        for (int index : order) {
                            BlockPart oldPart = fallingGroup.parts.get(index);
                            BlockPart part = new BlockPart(oldPart.x - anchor.x, oldPart.y - anchor.y,
                                    oldPart.z - anchor.z, oldPart.blockData, oldPart.inventoryData,
                                    oldPart.extraData, oldPart.itemDisplay);
                            parts.add(part);
                        }
                        boolean bedGroup = parts.stream().allMatch(part ->
                                Bukkit.createBlockData(part.blockData) instanceof Bed);
                        for (int index = 0; index < parts.size(); index++) {
                            if (bedGroup && index > 0) continue;
                            BlockPart part = parts.get(index);
                            Location partLocation = rootLocation.clone().add(part.x, part.y, part.z);
                            Display display = spawnBlockDisplay(partLocation, part, Bukkit.createBlockData(part.blockData), hold_display_interpolation_duration);
                            setHeldBlockData(display, part);
                            displays.add(display);
                            displayParts.add(index);
                        }

                        fallingBlockService.removeGroup(groupId, fallingGroup);
                        carriedBlockGroup = new HeldBlockGroup(parts, displays, displayParts,
                                player.getLocation().getYaw(), bedVisualOffset(parts, bedGroup));
                        entity = displays.getFirst();
                    }
                } else if (entity instanceof Display display) {
                    String blockData = entity.getPersistentDataContainer().get(keyBlockData, PersistentDataType.STRING);
                    if (blockData != null) {
                        BlockPart part = new BlockPart(0, 0, 0, blockData,
                                entity.getPersistentDataContainer().get(keyInventoryData, PersistentDataType.STRING),
                                entity.getPersistentDataContainer().get(keyBlockExtraData, PersistentDataType.STRING),
                                entity.getPersistentDataContainer().getOrDefault(keyUseItemDisplay, PersistentDataType.BOOLEAN, false));
                        carriedBlockGroup = new HeldBlockGroup(
                                List.of(part), List.of(display), List.of(0), player.getLocation().getYaw(),
                                new Vector()
                        );
                    }
                }
            }
        }

        Location eyeLocation = player.getEyeLocation();
        Location entityLocation = entity.getLocation();
        playerEntityLocationMap.put(player, new Location(player.getWorld(), entityLocation.getX() - eyeLocation.getX(), entityLocation.getY() - eyeLocation.getY(), entityLocation.getZ() - eyeLocation.getZ()));
        initializeHeldMotion(player, holdDistance(player));
        PersistentDataContainer persistentDataContainer = entity.getPersistentDataContainer();
        persistentDataContainer.set(this.keyGG_vx, PersistentDataType.FLOAT, 0.0F);
        persistentDataContainer.set(this.keyGG_vy, PersistentDataType.FLOAT, 0.0F);
        persistentDataContainer.set(this.keyGG_vz, PersistentDataType.FLOAT, 0.0F);
        this.playerEntityMap.put(player, entity);
        playerGrabTime.put(player, now);
        if (displayCapture != null) heldDisplayCaptures.put(player, displayCapture);
        if (entity instanceof AbstractArrow arrow && arrowPickupStatus != null) {
            heldArrowPickupStatuses.put(player, arrowPickupStatus);
            arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        }
        if (carriedBlockGroup != null) {
            heldBlockGroups.put(player, carriedBlockGroup);
            if (player.isSneaking()
                    && gun.rotationMode() != GravityGunSettings.RotationMode.DISABLED) {
                beginSneakRotation(player, carriedBlockGroup);
            }
        }
        originalGravity.put(entity.getUniqueId(), entity.hasGravity());
        if (entity instanceof LivingEntity le) {
            originalCollectable.put(le.getUniqueId(), le.isCollidable());
            le.setCollidable(false);
            le.setFallDistance(0);
        }
        entity.setGravity(false);
        entity.setVelocity(new Vector(0, 0, 0));

        gravityGun.editMeta(im -> {
            if (im instanceof CrossbowMeta cm) {
                cm.addChargedProjectile(new ItemStack(Material.FIREWORK_ROCKET));
                CustomModelDataComponent cmd = cm.getCustomModelDataComponent();
                cmd.setStrings(List.of("gravity-gun-blue"));
                cm.setCustomModelDataComponent(cmd);
            }
        });
        gravityGun.editPersistentDataContainer(pdc -> {
            pdc.set(keyGG_is_holding, PersistentDataType.BOOLEAN, true);
        });
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1f, 0.5f);
        spawnEntityEffect(entity, Particle.ELECTRIC_SPARK, 12, 0.25, 0.02);
    }

    private void setHeldBlockData(Display display, BlockPart part) {
        PersistentDataContainer pdc = display.getPersistentDataContainer();
        pdc.set(keyIsBlock, PersistentDataType.BOOLEAN, true);
        pdc.set(keyGG_is_holding, PersistentDataType.BOOLEAN, true);
        BlockData data = Bukkit.createBlockData(part.blockData);
        pdc.set(keyBlockType, PersistentDataType.STRING, data.getMaterial().name());
        pdc.set(keyBlockData, PersistentDataType.STRING, part.blockData);
        pdc.set(keyUseItemDisplay, PersistentDataType.BOOLEAN, part.itemDisplay);
        if (part.inventoryData != null) pdc.set(keyInventoryData, PersistentDataType.STRING, part.inventoryData);
        if (part.extraData != null) pdc.set(keyBlockExtraData, PersistentDataType.STRING, part.extraData);
    }

    @SuppressWarnings("removal")
    private HeldDisplayCapture createHeldDisplayCapture(Player player, Entity source) {
        GravityGunSettings.Values gun = gunValues(player);
        EntitySnapshot snapshot;
        try {
            snapshot = source.createSnapshot();
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Unable to snapshot " + source.getType() + " for display capture: " + exception.getMessage());
            return null;
        }
        if (snapshot == null) {
            plugin.getLogger().warning("Paper returned no entity snapshot for " + source.getType() + "; display capture skipped.");
            return null;
        }

        ItemStack itemStack = source instanceof Item item ? item.getItemStack().clone() : null;
        boolean projectile = source instanceof Projectile;
        Item item = source instanceof Item droppedItem ? droppedItem : null;
        Firework firework = source instanceof Firework rocket ? rocket : null;
        boolean gravity = source.hasGravity();
        boolean invisible = source.isInvisible();
        boolean noPhysics = source.hasNoPhysics();
        int ticksLived = source.getTicksLived();
        Vector velocity = source.getVelocity().clone();
        int pickupDelay = item == null ? 0 : item.getPickupDelay();
        boolean itemWillAge = item != null && item.willAge();
        boolean itemUnlimitedLifetime = item != null && item.isUnlimitedLifetime();
        boolean itemCanPlayerPickup = item != null && item.canPlayerPickup();
        boolean itemCanMobPickup = item != null && item.canMobPickup();
        UUID itemOwner = item == null ? null : item.getOwner();
        UUID itemThrower = item == null ? null : item.getThrower();
        int itemHealth = item == null ? 0 : item.getHealth();
        int fireworkLife = firework == null ? 0 : firework.getLife();
        int fireworkTicksFlown = firework == null ? 0 : firework.getTicksFlown();
        int fireworkTicksToDetonate = firework == null ? 0 : firework.getTicksToDetonate();

        ItemDisplay display = null;
        try {
            if (!projectile) {
                display = source.getWorld().spawn(source.getLocation(), ItemDisplay.class, entity -> {
                    entity.setItemStack(itemStack);
                    entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GROUND);
                    entity.setPersistent(false);
                    entity.getPersistentDataContainer().set(keyGG_is_holding, PersistentDataType.BOOLEAN, true);
                });
                configureDisplayMovement(display, gun.holdInterpolation());
            }
            source.setNoPhysics(true);
            source.setGravity(false);
            source.setVelocity(new Vector());
            if (item != null) {
                item.setWillAge(false);
                item.setCanPlayerPickup(false);
                item.setCanMobPickup(false);
            }
            HeldDisplayCapture capture = new HeldDisplayCapture(source, display, snapshot, gravity, invisible, noPhysics,
                    ticksLived, velocity, projectile, itemStack, pickupDelay, itemWillAge,
                    itemUnlimitedLifetime, itemCanPlayerPickup, itemCanMobPickup, itemOwner,
                    itemThrower, itemHealth, firework, fireworkLife, fireworkTicksFlown,
                    fireworkTicksToDetonate);
            if (item != null) item.remove();
            return capture;
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Unable to create display for " + source.getType() + ": " + exception.getMessage());
            if (display != null) display.remove();
            if (source.isValid()) {
                source.setGravity(gravity);
                source.setInvisible(invisible);
                source.setNoPhysics(noPhysics);
                source.setVelocity(velocity);
            }
            if (item != null && item.isValid()) {
                item.setWillAge(itemWillAge);
                item.setCanPlayerPickup(itemCanPlayerPickup);
                item.setCanMobPickup(itemCanMobPickup);
            }
            return null;
        }
    }

    @SuppressWarnings("removal")
    private void updateHeldDisplayCapture(Player player, Location target) {
        HeldDisplayCapture capture = heldDisplayCaptures.get(player);
        if (capture == null) return;

        Entity source = capture.source;
        if (source.isValid()) {
            source.setTicksLived(Math.max(1, capture.ticksLived));
            if (source instanceof Item item) item.setPickupDelay(capture.pickupDelay);
            if (capture.firework != null && capture.firework.isValid()) {
                capture.firework.setLife(capture.fireworkLife);
                capture.firework.setTicksFlown(capture.fireworkTicksFlown);
                capture.firework.setTicksToDetonate(capture.fireworkTicksToDetonate);
            }
        }

        Location displayTarget = target.clone();
        if (capture.projectile) {
            displayTarget.setYaw(player.getEyeLocation().getYaw());
            displayTarget.setPitch(player.getEyeLocation().getPitch());
            if (source.isValid()) {
                source.teleport(displayTarget);
                source.setVelocity(new Vector());
            }
        } else {
            capture.display.teleport(displayTarget);
        }
    }

    @SuppressWarnings("removal")
    private Entity restoreDisplayCapture(Player player, HeldDisplayCapture capture, Location location) {
        Entity source = capture.source;
        boolean recreated = false;
        if (!source.isValid()) {
            try {
                source = capture.snapshot.createEntity(location);
                recreated = true;
            } catch (RuntimeException exception) {
                plugin.getLogger().severe("Unable to restore captured " + capture.source.getType() + ": " + exception.getMessage());
                return null;
            }
        }
        if (source == null || !source.isValid() || source.getType() != capture.snapshot.getEntityType()) {
            if (recreated && source != null && source.isValid()) source.remove();
            plugin.getLogger().severe("Captured entity could not be restored; keeping its display to avoid losing it.");
            return null;
        }
        if (!source.teleport(location)) {
            if (recreated) source.remove();
            plugin.getLogger().severe("Unable to move captured entity back to its display location.");
            return null;
        }

        source.setTicksLived(Math.max(1, capture.ticksLived));
        source.setGravity(capture.gravity);
        source.setNoPhysics(capture.noPhysics);
        source.setInvisible(capture.invisible);
        if (source instanceof Item item) {
            item.setItemStack(capture.itemStack.clone());
            item.setPickupDelay(Math.max(capture.pickupDelay, 10));
            item.setWillAge(capture.itemWillAge);
            item.setUnlimitedLifetime(capture.itemUnlimitedLifetime);
            item.setCanPlayerPickup(capture.itemCanPlayerPickup);
            item.setCanMobPickup(capture.itemCanMobPickup);
            item.setOwner(capture.itemOwner);
            item.setThrower(capture.itemThrower);
            item.setHealth(capture.itemHealth);
        }
        if (source instanceof Firework rocket) {
            rocket.setLife(capture.fireworkLife);
            rocket.setTicksFlown(capture.fireworkTicksFlown);
            rocket.setTicksToDetonate(capture.fireworkTicksToDetonate);
        }
        if (source instanceof Projectile) {
            source.setRotation(player.getEyeLocation().getYaw(), player.getEyeLocation().getPitch());
        }
        if (capture.display != null) capture.display.remove();
        return source;
    }

    void pull(Entity entity, Player player) {
        GravityGunSettings.Values gun = gunValues(player);
        Vector vec = player.getLocation().toVector().subtract(entity.getLocation().toVector()).normalize().multiply(gun.pullForce());
        entity.setVelocity(vec);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_HIT, 1f, 2f);
        spawnEntityEffect(entity, Particle.ENCHANT, 8, 0.2, 0.1);
    }

    private void grabBlock(Player player, Block block, ItemStack gravityGun) {
        if (playerEntityMap.containsKey(player)) return;
        GravityGunSettings.Values gun = GravityGun.gravityGunSettings.read(gravityGun);
        long now = System.currentTimeMillis();
        if (now - playerLastGrabTime.getOrDefault(player, 0L) < gun.grabCooldown() * 1000) return;

        List<Block> blocks = new ArrayList<>();
        blocks.add(block);

        BlockData anchorData = block.getBlockData();
        boolean splittingChest = anchorData instanceof Chest chest && chest.getType() != Chest.Type.SINGLE;
        Block remainingChest = null;
        Chest remainingChestData = null;
        String remainingChestInventory = null;
        if (splittingChest) {
            Chest chest = (Chest) anchorData;
            BlockFace offset = chest.getType() == Chest.Type.LEFT
                    ? rotateHorizontal(chest.getFacing(), 1)
                    : rotateHorizontal(chest.getFacing(), -1);
            Block other = block.getRelative(offset);
            if (other.getBlockData() instanceof Chest otherChest
                    && otherChest.getType() != Chest.Type.SINGLE
                    && otherChest.getType() != chest.getType()
                    && otherChest.getFacing() == chest.getFacing()) {
                remainingChest = other;
                remainingChestData = (Chest) otherChest.clone();
                remainingChestData.setType(Chest.Type.SINGLE);
                remainingChestInventory = blockStateService.serializeInventory(other);
            }
            anchorData = anchorData.clone();
            ((Chest) anchorData).setType(Chest.Type.SINGLE);
        } else {
            Block partner = findMultiblockPartner(block);
            if (partner != null) blocks.add(partner);
        }

        List<BlockPart> parts = new ArrayList<>();
        List<BlockData> blockDataList = new ArrayList<>();
        for (Block partBlock : blocks) {
            BlockData data = partBlock == block ? anchorData : partBlock.getBlockData();
            BlockState state = partBlock.getState();
            boolean itemDisplay = usesItemDisplay(state, data);
            String inventoryData = blockStateService.serializeInventory(partBlock);
            String extraData = state instanceof TileState ? blockStateService.serializeExtraData(state) : null;
            parts.add(new BlockPart(
                    partBlock.getX() - block.getX(),
                    partBlock.getY() - block.getY(),
                    partBlock.getZ() - block.getZ(),
                    data.getAsString(),
                    inventoryData,
                    extraData,
                    itemDisplay
            ));
            blockDataList.add(data);
        }

        boolean bedGroup = parts.stream().allMatch(part -> Bukkit.createBlockData(part.blockData) instanceof Bed);
        List<Display> displays = new ArrayList<>();
        List<Integer> displayParts = new ArrayList<>();
        for (int index = 0; index < parts.size(); index++) {
            if (bedGroup && index > 0) continue;
            BlockPart part = parts.get(index);
            Location displayLocation = blocks.get(index).getLocation().toCenterLocation();
            Display display = spawnBlockDisplay(displayLocation, part, blockDataList.get(index),
                    GravityGun.gravityGunSettings.read(gravityGun).holdInterpolation());
            displays.add(display);
            displayParts.add(index);
            setHeldBlockData(display, part);
        }

        Display rootDisplay = displays.getFirst();
        List<Block> inventoriesCleared = new ArrayList<>();
        List<String> savedInventories = new ArrayList<>();
        boolean inventoriesReady = true;
        for (int index = 0; index < blocks.size(); index++) {
            Block partBlock = blocks.get(index);
            if (!blockStateService.clearInventory(partBlock, parts.get(index).inventoryData)) {
                inventoriesReady = false;
                break;
            }
            inventoriesCleared.add(partBlock);
            savedInventories.add(parts.get(index).inventoryData);
        }
        if (inventoriesReady && remainingChest != null
                && !blockStateService.clearInventory(remainingChest, remainingChestInventory)) {
            inventoriesReady = false;
        }
        if (!inventoriesReady) {
            for (int index = 0; index < inventoriesCleared.size(); index++) {
                blockStateService.restoreInventoryImmediately(inventoriesCleared.get(index), savedInventories.get(index));
            }
            displays.forEach(Entity::remove);
            return;
        }

        for (Block partBlock : blocks) partBlock.setType(Material.AIR, false);

        if (remainingChest != null && remainingChestData != null) {
            normalizeRemainingChest(remainingChest, remainingChestData, remainingChestInventory);
        }

        List<Block> updatedBlocks = new ArrayList<>(blocks);
        if (remainingChest != null) updatedBlocks.add(remainingChest);
        grab(player, rootDisplay, gravityGun);
        if (playerEntityMap.get(player) == rootDisplay) {
            HeldBlockGroup group = new HeldBlockGroup(parts, displays, displayParts,
                    player.getLocation().getYaw(), bedVisualOffset(parts, bedGroup));
            heldBlockGroups.put(player, group);
        } else {
            displays.forEach(Entity::remove);
            for (int i = 0; i < blocks.size(); i++) {
                blocks.get(i).setBlockData(Bukkit.createBlockData(parts.get(i).blockData), false);
                blockStateService.restoreInventory(blocks.get(i), parts.get(i).inventoryData);
                blockStateService.restoreExtraData(blocks.get(i), parts.get(i).extraData);
            }
        }
        BlockPhysicsUpdates.updateNeighbors(plugin, updatedBlocks);
    }

    private Vector bedVisualOffset(List<BlockPart> parts, boolean bedGroup) {
        if (!bedGroup || parts.isEmpty()) return new Vector();
        BlockData data = Bukkit.createBlockData(parts.get(0).blockData);
        if (!(data instanceof Bed bed)) return new Vector();
        BlockFace head = bed.getFacing();
        double half = bed.getPart() == Bed.Part.FOOT ? 0.5 : -0.5;
        return new Vector(head.getModX() * half, 0.0, head.getModZ() * half);
    }

    private void normalizeRemainingChest(Block remaining, Chest singleData, String inventoryData) {
        remaining.setBlockData(singleData, false);
        blockStateService.restoreInventoryImmediately(remaining, inventoryData);
        debug("Split double chest, remaining half normalized at " + remaining.getLocation());
    }

    List<Material> placeAllRotationBlocks(Player player) {
        List<Material> rotationBlocks = Arrays.stream(Material.values())
                .filter(Material::isBlock)
                .filter(material -> !material.isAir())
                .filter(this::changesWhenRotated)
                .toList();

        Location playerLocation = player.getLocation();
        Vector forward = playerLocation.getDirection().setY(0);
        if (forward.lengthSquared() < 1.0E-6) forward = new Vector(0, 0, 1);
        else forward.normalize();
        Vector right = new Vector(-forward.getZ(), 0, forward.getX());
        int width = 6;
        List<Material> placed = new ArrayList<>();
        List<Block> targets = new ArrayList<>();

        for (int index = 0; index < rotationBlocks.size(); index++) {
            int column = index % width;
            int row = index / width;
            Vector offset = forward.clone().multiply(4 + row * 2.0)
                    .add(right.clone().multiply((column - (width - 1) / 2.0) * 2.0));
            int x = playerLocation.getBlockX() + (int) Math.round(offset.getX());
            int z = playerLocation.getBlockZ() + (int) Math.round(offset.getZ());
            targets.add(player.getWorld().getBlockAt(x, playerLocation.getBlockY(), z));
        }

        int minX = targets.stream().mapToInt(Block::getX).min().orElse(playerLocation.getBlockX()) - 3;
        int maxX = targets.stream().mapToInt(Block::getX).max().orElse(playerLocation.getBlockX()) + 3;
        int minZ = targets.stream().mapToInt(Block::getZ).min().orElse(playerLocation.getBlockZ()) - 3;
        int maxZ = targets.stream().mapToInt(Block::getZ).max().orElse(playerLocation.getBlockZ()) + 3;
        int floorY = playerLocation.getBlockY() - 1;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                player.getWorld().getBlockAt(x, floorY, z).setType(Material.BEDROCK, false);
            }
        }

        List<Block> placedBlocks = new ArrayList<>();
        for (int index = 0; index < rotationBlocks.size(); index++) {
            Material material = rotationBlocks.get(index);
            Block target = targets.get(index);
            BlockData lowerData = Bukkit.createBlockData(material);
            Block upper = null;
            if (lowerData instanceof Door door) {
                door.setHalf(Bisected.Half.BOTTOM);
                upper = target.getRelative(0, 1, 0);
                if ((!target.getType().isAir() && !target.isReplaceable())
                        || (!upper.getType().isAir() && !upper.isReplaceable())) continue;

                BlockData upperData = lowerData.clone();
                ((Bisected) upperData).setHalf(Bisected.Half.TOP);
                upper.setBlockData(upperData, false);
            } else if (!target.getType().isAir() && !target.isReplaceable()) {
                continue;
            }
            target.setBlockData(lowerData, false);
            placedBlocks.add(target);
            placed.add(material);
        }

        for (Block block : placedBlocks) block.getState().update(true, true);
        return placed;
    }

    List<Material> placeAllFallingVisualBlocks(Player player) {
        List<Material> candidates = Arrays.stream(Material.values())
                .filter(this::isFallingVisualTestCandidate)
                .toList();
        Location playerLocation = player.getLocation();
        Vector forward = playerLocation.getDirection().setY(0);
        if (forward.lengthSquared() < 1.0E-6) forward = new Vector(0, 0, 1);
        else forward.normalize();
        Vector right = new Vector(-forward.getZ(), 0, forward.getX());
        int width = 5;
        List<Block> targets = new ArrayList<>();

        for (int index = 0; index < candidates.size(); index++) {
            int column = index % width;
            int row = index / width;
            Vector offset = forward.clone().multiply(4 + row * 4.0)
                    .add(right.clone().multiply((column - (width - 1) / 2.0) * 4.0));
            int x = playerLocation.getBlockX() + (int) Math.round(offset.getX());
            int z = playerLocation.getBlockZ() + (int) Math.round(offset.getZ());
            targets.add(player.getWorld().getBlockAt(x, playerLocation.getBlockY(), z));
        }

        int minX = targets.stream().mapToInt(Block::getX).min().orElse(playerLocation.getBlockX()) - 2;
        int maxX = targets.stream().mapToInt(Block::getX).max().orElse(playerLocation.getBlockX()) + 2;
        int minZ = targets.stream().mapToInt(Block::getZ).min().orElse(playerLocation.getBlockZ()) - 2;
        int maxZ = targets.stream().mapToInt(Block::getZ).max().orElse(playerLocation.getBlockZ()) + 2;
        int floorY = playerLocation.getBlockY() - 1;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                Block floor = player.getWorld().getBlockAt(x, floorY, z);
                if (floor.getType().isAir() || floor.isReplaceable()) {
                    floor.setType(Material.BEDROCK, false);
                }
            }
        }

        List<Material> placed = new ArrayList<>();
        List<Block> placedBlocks = new ArrayList<>();
        for (int index = 0; index < candidates.size(); index++) {
            Material material = candidates.get(index);
            Block target = targets.get(index);
            BlockData data = Bukkit.createBlockData(material);
            Block head = null;
            BlockData headData = null;
            Block hangingSignSupport = material.name().endsWith("_HANGING_SIGN")
                    ? target.getRelative(0, 1, 0) : null;
            if (data instanceof Bed bed) {
                bed.setPart(Bed.Part.FOOT);
                BlockFace facing = BlockFace.NORTH;
                bed.setFacing(facing);
                head = target.getRelative(facing);
                headData = data.clone();
                ((Bed) headData).setPart(Bed.Part.HEAD);
                ((Bed) headData).setFacing(facing);
            }
            if ((!target.getType().isAir() && !target.isReplaceable())
                    || (head != null && !head.getType().isAir() && !head.isReplaceable())
                    || (hangingSignSupport != null && !hangingSignSupport.getType().isAir()
                    && !hangingSignSupport.isReplaceable())) {
                continue;
            }
            if (hangingSignSupport != null) hangingSignSupport.setType(Material.BEDROCK, false);
            target.setBlockData(data, false);
            placedBlocks.add(target);
            if (head != null) {
                head.setBlockData(headData, false);
                placedBlocks.add(head);
            }
            placed.add(material);
        }

        for (Block block : placedBlocks) block.getState().update(true, true);
        return placed;
    }

    private boolean isFallingVisualTestCandidate(Material material) {
        if (!material.isBlock() || !material.isItem() || material.isAir()) return false;
        String name = material.name();
        if (name.contains("_WALL_") || name.startsWith("WALL_")) return false;
        return name.contains("CHEST")
                || name.endsWith("_BED")
                || name.endsWith("_SIGN")
                || name.endsWith("_HANGING_SIGN")
                || name.endsWith("_BANNER")
                || name.endsWith("_HEAD")
                || name.endsWith("_SKULL")
                || name.endsWith("_SHULKER_BOX")
                || name.endsWith("_STATUE")
                || FALLING_VISUAL_TEST_BLOCK_NAMES.contains(name);
    }

    private boolean changesWhenRotated(Material material) {
        BlockData data = Bukkit.createBlockData(material);
        String original = data.getAsString();
        data.rotate(StructureRotation.CLOCKWISE_90);
        return !original.equals(data.getAsString());
    }

    private Display spawnBlockDisplay(Location location, BlockPart part, BlockData data, int interpolation) {
        Display display;
        if (part.itemDisplay) {
            ItemDisplay itemDisplay = location.getWorld().spawn(location, ItemDisplay.class, entity -> {
                entity.setItemStack(createDisplayItem(part, data));
                entity.setItemDisplayTransform(ItemDisplayTransform.NONE);
            });
            display = itemDisplay;
        } else {
            BlockDisplay blockDisplay = location.getWorld().spawn(location, BlockDisplay.class, entity -> entity.setBlock(data));
            display = blockDisplay;
        }

        configureDisplayMovement(display, interpolation);
        applyDisplayTransform(display, part, data, itemDisplayBaseRotation(part, data));
        setHeldBlockData(display, part);
        return display;
    }

    private void configureDisplayMovement(Display display, int teleportDuration) {
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(0);
        display.setTeleportDuration(teleportDuration);
    }

    private boolean usesItemDisplay(BlockState state, BlockData data) {
        // These blocks either have an empty block model or a block-entity-only
        // renderer, so the item form is the only way to show a complete model.
        // Beds and chests additionally use special item renderers.
        return data instanceof Bed
                || state instanceof org.bukkit.block.Chest
                || state instanceof EnderChest
                || state instanceof Sign
                || state instanceof Banner
                || state instanceof Skull
                || state instanceof ShulkerBox
                || state instanceof DecoratedPot
                || state instanceof Conduit
                || state instanceof CopperGolemStatue;
    }

    private ItemStack createDisplayItem(BlockPart part, BlockData data) {
        Material material = displayItemMaterial(data.getMaterial());
        if (material == null) {
            debug("No item form for block entity " + data.getMaterial() + "; display will be invisible");
            return new ItemStack(Material.AIR);
        }

        if (part.extraData != null) {
            try {
                YamlConfiguration yaml = new YamlConfiguration();
                yaml.loadFromString(part.extraData);
                ItemStack saved = yaml.getItemStack("displayItem");
                if (saved != null && saved.getType() == material) {
                    if (isCopperGolemStatue(data)) applyBlockData(saved, data);
                    return saved;
                }
            } catch (Exception exception) {
                debug("Unable to read display item for " + material + ": " + exception.getMessage());
            }
        }
        ItemStack fallback = new ItemStack(material);
        if (isCopperGolemStatue(data)) applyBlockData(fallback, data);
        return fallback;
    }

    private void applyBlockData(ItemStack stack, BlockData data) {
        ItemMeta meta = stack.getItemMeta();
        if (!(meta instanceof BlockDataMeta blockDataMeta)) return;
        try {
            blockDataMeta.setBlockData(data);
            stack.setItemMeta(blockDataMeta);
        } catch (IllegalArgumentException exception) {
            debug("Unable to attach block data to display item for " + data.getMaterial()
                    + ": " + exception.getMessage());
        }
    }

    private Material displayItemMaterial(Material blockMaterial) {
        // Wall variants have no item form of their own; render the standing variant instead.
        String name = blockMaterial.name();
        String[][] wallVariants = {
                {"_WALL_HANGING_SIGN", "_HANGING_SIGN"},
                {"_WALL_SIGN", "_SIGN"},
                {"_WALL_BANNER", "_BANNER"},
                {"_WALL_SKULL", "_SKULL"},
                {"_WALL_HEAD", "_HEAD"}
        };
        for (String[] variant : wallVariants) {
            if (!name.endsWith(variant[0])) continue;
            Material candidate = Material.matchMaterial(
                    name.substring(0, name.length() - variant[0].length()) + variant[1]);
            if (candidate != null && candidate.isItem()) return candidate;
        }
        if (name.startsWith("POTTED_")) return Material.FLOWER_POT;
        return blockMaterial.isItem() ? blockMaterial : null;
    }

    private void applyDisplayTransform(Display display, BlockPart part, BlockData data, float angleDegrees) {
        Quaternionf rotation = new Quaternionf().rotationY((float) Math.toRadians(angleDegrees));
        Vector3f translation;
        if (part.itemDisplay) {
            // ItemDisplayRenderer already applies NO_TRANSFORM, which centers
            // the item model on the display origin. Adding the block pivot
            // here would shift every item form by half a block.
            translation = new Vector3f();
            // Statue item models rely on a 180 degree Z rotation that every
            // vanilla display context supplies but NONE does not. The model is
            // also 1.5 blocks tall and its feet pivot sits one block away from
            // the item origin, so lift it until it matches the block form.
            if (isCopperGolemStatue(data)) {
                rotation.rotateZ((float) Math.PI);
                translation.set(0.0f, 0.5f, 0.0f);
            }
        } else {
            translation = new Vector3f(-0.5f, -0.5f, -0.5f).rotate(rotation);
        }
        display.setTransformation(new Transformation(translation, rotation,
                new Vector3f(1.0f, 1.0f, 1.0f), new Quaternionf()));
    }

    private void applyDisplayTransform(Display display, BlockPart part, BlockData data,
                                       Quaternionf objectRotation, float baseAngleDegrees) {
        Quaternionf baseRotation = new Quaternionf().rotationY((float) Math.toRadians(baseAngleDegrees));
        Vector3f translation;
        if (part.itemDisplay) {
            translation = new Vector3f();
            if (isCopperGolemStatue(data)) {
                baseRotation.rotateZ((float) Math.PI);
                translation.set(0.0f, 0.5f, 0.0f).rotate(objectRotation);
            }
        } else {
            translation = new Vector3f(-0.5f, -0.5f, -0.5f);
        }

        Quaternionf rotation = new Quaternionf(objectRotation).mul(baseRotation);
        if (!part.itemDisplay) translation.rotate(rotation);
        display.setTransformation(new Transformation(translation, rotation,
                new Vector3f(1.0f, 1.0f, 1.0f), new Quaternionf()));
    }

    private boolean isCopperGolemStatue(BlockData data) {
        return data.getMaterial().name().endsWith("COPPER_GOLEM_STATUE");
    }

    private float itemDisplayBaseRotation(BlockPart part, BlockData data) {
        if (!part.itemDisplay) return 0.0f;
        BlockFace facing;
        if (data instanceof org.bukkit.block.data.type.Skull skull) {
            // Bukkit reports floor-skull rotations using the generic 16-way
            // cycle (0 = south), while the skull model itself faces the
            // opposite direction.
            facing = skull.getRotation().getOppositeFace();
        } else if (data instanceof org.bukkit.block.data.type.WallSkull wallSkull) {
            facing = wallSkull.getFacing();
        } else if (data instanceof Directional directional) {
            facing = directional.getFacing();
        } else if (data instanceof Rotatable rotatable) {
            facing = rotatable.getRotation();
        } else {
            facing = null;
        }
        if (facing == null || !isHorizontal(facing)) return 0.0f;
        return 180.0f - blockFaceYaw(facing);
    }

    private float blockFaceYaw(BlockFace face) {
        return switch (face) {
            case SOUTH -> 0.0f;
            case SOUTH_SOUTH_WEST -> 22.5f;
            case SOUTH_WEST -> 45.0f;
            case WEST_SOUTH_WEST -> 67.5f;
            case WEST -> 90.0f;
            case WEST_NORTH_WEST -> 112.5f;
            case NORTH_WEST -> 135.0f;
            case NORTH_NORTH_WEST -> 157.5f;
            case NORTH -> 180.0f;
            case NORTH_NORTH_EAST -> 202.5f;
            case NORTH_EAST -> 225.0f;
            case EAST_NORTH_EAST -> 247.5f;
            case EAST -> 270.0f;
            case EAST_SOUTH_EAST -> 292.5f;
            case SOUTH_EAST -> 315.0f;
            case SOUTH_SOUTH_EAST -> 337.5f;
            default -> 0.0f;
        };
    }




    private ItemStack createDisplayItem(BlockState state) {
        Material material = displayItemMaterial(state.getType());
        if (material == null) return null;

        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta instanceof BannerMeta bannerMeta && state instanceof Banner banner) {
            bannerMeta.setPatterns(banner.getPatterns());
            stack.setItemMeta(bannerMeta);
        } else if (meta instanceof SkullMeta skullMeta && state instanceof Skull skull) {
            PlayerProfile profile = skull.getPlayerProfile();
            if (profile != null) {
                skullMeta.setPlayerProfile(profile);
                stack.setItemMeta(skullMeta);
            }
        } else if (meta instanceof BlockStateMeta blockStateMeta) {
            if (state instanceof DecoratedPot pot) {
                blockStateMeta.setBlockState(pot.copy());
                stack.setItemMeta(blockStateMeta);
            } else if (state instanceof CopperGolemStatue statue) {
                // The copper golem item model selects its pose from the block
                // state carried by the item.
                blockStateMeta.setBlockState(statue.copy());
                stack.setItemMeta(blockStateMeta);
            }
        }
        return stack;
    }





    private Block findMultiblockPartner(Block block) {
        BlockData data = block.getBlockData();
        BlockFace offset = null;
        if (data instanceof Bed bed) {
            offset = bed.getPart() == Bed.Part.FOOT ? bed.getFacing() : bed.getFacing().getOppositeFace();
        } else if (data instanceof Door bisected) {
            return findBisectedPartner(block, bisected);
        }

        if (offset == null || !isHorizontal(offset)) return null;
        Block candidate = block.getRelative(offset);
        if (candidate.getType() != block.getType()) return null;
        BlockData candidateData = candidate.getBlockData();
        if (data instanceof Bed bed && candidateData instanceof Bed candidateBed
                && bed.getPart() != candidateBed.getPart() && bed.getFacing() == candidateBed.getFacing()) {
            return candidate;
        }
        return null;
    }

    private Block findBisectedPartner(Block block, Door door) {
        int verticalOffset = door.getHalf() == Bisected.Half.BOTTOM ? 1 : -1;
        Block candidate = block.getRelative(0, verticalOffset, 0);
        if (candidate.getType() != block.getType()) return null;
        BlockData candidateData = candidate.getBlockData();
        if (candidateData instanceof Door other && other.getHalf() != door.getHalf()) {
            if (block.getBlockData() instanceof Directional directional
                    && candidateData instanceof Directional candidateDirectional
                    && directional.getFacing() != candidateDirectional.getFacing()) return null;
            return candidate;
        }
        return null;
    }

    private boolean isHorizontal(BlockFace face) {
        // Signs, banners, and floor skulls can use the full 16-way rotation cycle.
        return face != BlockFace.SELF && face.getModY() == 0;
    }

    private BlockFace rotateHorizontal(BlockFace face, int steps) {
        BlockFace[] faces = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};
        for (int index = 0; index < faces.length; index++) {
            if (faces[index] == face) return faces[Math.floorMod(index + steps, faces.length)];
        }
        return face;
    }

    private int rotationSteps(float initialYaw, float currentYaw) {
        return Math.round(yawDelta(initialYaw, currentYaw) / 90.0f);
    }

    private float yawDelta(float initialYaw, float currentYaw) {
        return (currentYaw - initialYaw + 540.0f) % 360.0f - 180.0f;
    }

    private StructureRotation structureRotation(int steps) {
        return switch (Math.floorMod(steps, 4)) {
            case 1 -> StructureRotation.CLOCKWISE_90;
            case 2 -> StructureRotation.CLOCKWISE_180;
            case 3 -> StructureRotation.COUNTERCLOCKWISE_90;
            default -> StructureRotation.NONE;
        };
    }

    private Vector rotatePartOffset(BlockPart part, int steps) {
        return switch (Math.floorMod(steps, 4)) {
            case 1 -> new Vector(-part.z, part.y, part.x);
            case 2 -> new Vector(-part.x, part.y, -part.z);
            case 3 -> new Vector(part.z, part.y, -part.x);
            default -> new Vector(part.x, part.y, part.z);
        };
    }

    private Vector rotatePartOffset(BlockPart part, Quaternionf rotation) {
        if (isYawOnlyRotation(rotation)) {
            return rotatePartOffset(part, yawRotationSteps(rotation));
        }
        Vector transformed = transformVector(rotation, new Vector(part.x, part.y, part.z));
        return new Vector(Math.round(transformed.getX()), Math.round(transformed.getY()),
                Math.round(transformed.getZ()));
    }

    private BlockData orientBlockData(BlockPart part, int steps) {
        BlockData data = Bukkit.createBlockData(part.blockData);
        data.rotate(structureRotation(steps));
        return data;
    }

    private BlockData orientBlockData(BlockPart part, Quaternionf rotation) {
        BlockData data = Bukkit.createBlockData(part.blockData);
        Quaternionf snapped = snapCubeRotation(rotation);
        if (isYawOnlyRotation(snapped)) {
            data.rotate(structureRotation(yawRotationSteps(snapped)));
            return data;
        }

        if (data instanceof org.bukkit.block.data.Directional directional) {
            BlockFace facing = closestFace(snapped, directional.getFacing(), directional.getFaces());
            if (facing != null) directional.setFacing(facing);
        }
        if (data instanceof org.bukkit.block.data.Rotatable rotatable) {
            List<BlockFace> horizontalFaces = Arrays.stream(BlockFace.values())
                    .filter(face -> face != BlockFace.SELF && face.getModY() == 0)
                    .toList();
            BlockFace facing = closestFace(snapped, rotatable.getRotation(), horizontalFaces);
            if (facing != null) rotatable.setRotation(facing);
        }
        if (data instanceof org.bukkit.block.data.Orientable orientable) {
            Vector3f axis = switch (orientable.getAxis()) {
                case X -> new Vector3f(1.0f, 0.0f, 0.0f);
                case Y -> new Vector3f(0.0f, 1.0f, 0.0f);
                case Z -> new Vector3f(0.0f, 0.0f, 1.0f);
            };
            snapped.transform(axis);
            float x = Math.abs(axis.x), y = Math.abs(axis.y), z = Math.abs(axis.z);
            orientable.setAxis(x >= y && x >= z ? org.bukkit.Axis.X
                    : y >= z ? org.bukkit.Axis.Y : org.bukkit.Axis.Z);
        }
        return data;
    }

    private BlockFace closestFace(Quaternionf rotation, BlockFace original, Collection<BlockFace> candidates) {
        Vector3f direction = new Vector3f(original.getModX(), original.getModY(), original.getModZ());
        rotation.transform(direction);
        if (direction.lengthSquared() < 1.0E-6f) return null;
        direction.normalize();

        BlockFace closest = null;
        float closestDot = -Float.MAX_VALUE;
        for (BlockFace candidate : candidates) {
            if (candidate == BlockFace.SELF) continue;
            Vector3f candidateDirection = new Vector3f(
                    candidate.getModX(), candidate.getModY(), candidate.getModZ());
            if (candidateDirection.lengthSquared() == 0.0f) continue;
            candidateDirection.normalize();
            float dot = RotationMath.vectorDot(
                    direction.x, direction.y, direction.z,
                    candidateDirection.x, candidateDirection.y, candidateDirection.z);
            if (dot > closestDot) {
                closestDot = dot;
                closest = candidate;
            }
        }
        return closest;
    }

    private Quaternionf snapCubeRotation(Quaternionf rotation) {
        Quaternionf normalized = new Quaternionf(rotation).normalize();
        Quaternionf closest = new Quaternionf();
        float closestDot = -1.0f;
        for (int x = 0; x < 4; x++) {
            for (int y = 0; y < 4; y++) {
                for (int z = 0; z < 4; z++) {
                    Quaternionf candidate = new Quaternionf()
                            .rotationX((float) (x * Math.PI / 2.0))
                            .rotateY((float) (y * Math.PI / 2.0))
                            .rotateZ((float) (z * Math.PI / 2.0));
                    float dot = Math.abs(RotationMath.quaternionDot(
                            normalized.x, normalized.y, normalized.z, normalized.w,
                            candidate.x, candidate.y, candidate.z, candidate.w));
                    if (dot > closestDot) {
                        closestDot = dot;
                        closest.set(candidate);
                    }
                }
            }
        }
        return closest.normalize();
    }

    private Quaternionf snapYawRotation(Quaternionf rotation) {
        Quaternionf normalized = new Quaternionf(rotation).normalize();
        Quaternionf closest = new Quaternionf();
        float closestDot = -1.0f;
        for (int step = 0; step < 4; step++) {
            Quaternionf candidate = new Quaternionf().rotationY((float) (step * Math.PI / 2.0));
            float dot = Math.abs(RotationMath.quaternionDot(
                    normalized.x, normalized.y, normalized.z, normalized.w,
                    candidate.x, candidate.y, candidate.z, candidate.w));
            if (dot > closestDot) {
                closestDot = dot;
                closest.set(candidate);
            }
        }
        return closest.normalize();
    }

    private boolean requiresHorizontalGroupRotation(List<BlockPart> parts) {
        return parts.size() > 1 && parts.stream().anyMatch(part -> {
            BlockData data = Bukkit.createBlockData(part.blockData);
            return data instanceof Bed || data instanceof org.bukkit.block.data.type.Door
                    || data instanceof org.bukkit.block.data.type.Chest;
        });
    }

    private boolean isYawOnlyRotation(Quaternionf rotation) {
        Vector3f up = rotation.transform(new Vector3f(0.0f, 1.0f, 0.0f));
        return Math.abs(up.x) < 1.0E-4f && Math.abs(up.z) < 1.0E-4f && up.y > 0.999f;
    }

    private int yawRotationSteps(Quaternionf rotation) {
        Vector3f right = rotation.transform(new Vector3f(1.0f, 0.0f, 0.0f));
        return Math.round((float) Math.toDegrees(Math.atan2(right.z, right.x)) / 90.0f);
    }

    private int heldRotationSteps(HeldBlockGroup group, Player player) {
        return rotationSteps(group.initialPlayerYaw, player.getLocation().getYaw());
    }

    private Quaternionf heldBlockRotation(HeldBlockGroup group, Player player) {
        float currentYaw = player.getLocation().getYaw();
        if (!group.gestureRotationUsed) {
            return new Quaternionf().rotationY((float) Math.toRadians(
                    -yawDelta(group.initialPlayerYaw, currentYaw)));
        }

        Quaternionf rotation = new Quaternionf(group.gestureRotation);
        if (group.sneakRotationActive
                && group.rotationModeGesture == GravityGunSettings.RotationMode.FREE_LOOK) {
            Quaternionf cameraRotation = cameraDeltaRotation(group, player);
            rotation = cameraRotation.mul(rotation);
        } else if (!group.sneakRotationActive) {
            Quaternionf normalLookRotation = new Quaternionf().rotationY((float) Math.toRadians(
                    -yawDelta(group.normalYawAnchor, currentYaw)));
            rotation = normalLookRotation.mul(rotation);
        }
        return rotation.normalize();
    }

    private Quaternionf cameraDeltaRotation(HeldBlockGroup group, Player player) {
        float currentYaw = player.getLocation().getYaw();
        float currentPitch = player.getLocation().getPitch();
        float yawDelta = yawDelta(group.cameraBaselineYaw, currentYaw);
        float pitchDelta = currentPitch - group.cameraBaselinePitch;
        Quaternionf yawRotation = new Quaternionf().rotationY((float) Math.toRadians(-yawDelta));
        double cameraYaw = Math.toRadians(group.cameraBaselineYaw);
        Quaternionf pitchRotation = new Quaternionf()
                .rotationAxis((float) Math.toRadians(-pitchDelta),
                        (float) Math.cos(cameraYaw), 0.0f, (float) Math.sin(cameraYaw));
        return yawRotation.mul(pitchRotation).normalize();
    }

    private void updateHeldBlockGroup(Player player, Location rootLocation) {
        HeldBlockGroup group = heldBlockGroups.get(player);
        if (group == null) return;

        Quaternionf rotation = heldBlockRotation(group, player);
        Vector visualOffset = transformVector(rotation, group.rootVisualOffset);
        for (int index = 0; index < group.displays.size(); index++) {
            BlockPart part = group.parts.get(group.displayParts.get(index));
            Display display = group.displays.get(index);
            BlockData data = Bukkit.createBlockData(part.blockData);

            applyDisplayTransform(display, part, data, rotation, itemDisplayBaseRotation(part, data));

            Vector offset = transformVector(rotation, new Vector(part.x, part.y, part.z)).add(visualOffset);
            Location displayLocation = rootLocation.clone().add(offset);
            displayLocation.setYaw(0.0F);
            displayLocation.setPitch(0.0F);
            display.teleport(displayLocation);
        }
        if (group.sneakRotationActive && group.rotationGizmoGesture) {
            Location gizmoCenter = rootLocation.clone().add(visualOffset);
            updateRotationGizmo(group, gizmoCenter, rotation);
        }
        if (chest_attachment_enabled) updateChestMergePreview(player, group, rootLocation);
        if (block_attachment_enabled) updateBlockAttachmentPreview(player, group, rootLocation);
    }

    private List<BlockPart> rotatedPartsForRelease(HeldBlockGroup group, Player player) {
        Quaternionf rotation = heldBlockRotation(group, player);
        boolean freeRotation = group.gestureRotationUsed;
        Quaternionf snappedRotation = freeRotation
                ? requiresHorizontalGroupRotation(group.parts)
                ? snapYawRotation(rotation) : snapCubeRotation(rotation)
                : null;
        int steps = freeRotation ? 0 : heldRotationSteps(group, player);
        return rotateBlockParts(group.parts, freeRotation, snappedRotation, steps);
    }

    private List<BlockPart> rotateBlockParts(List<BlockPart> parts, boolean freeRotation,
                                             Quaternionf snappedRotation, int steps) {
        List<BlockPart> rotatedParts = new ArrayList<>(parts.size());
        for (BlockPart part : parts) {
            Vector offset = freeRotation
                    ? rotatePartOffset(part, snappedRotation)
                    : rotatePartOffset(part, steps);
            BlockData data = freeRotation
                    ? orientBlockData(part, snappedRotation)
                    : orientBlockData(part, steps);
            rotatedParts.add(new BlockPart(
                    (int) offset.getX(), (int) offset.getY(), (int) offset.getZ(),
                    data.getAsString(), part.inventoryData, part.extraData, part.itemDisplay
            ));
        }
        return rotatedParts;
    }

    private void updateChestMergePreview(Player player, HeldBlockGroup group, Location heldLocation) {
        if (currentTick % 2 != 0 || !chest_attachment_enabled || !isSingleHeldChest(group)) return;
        List<ChestMergeCandidate> candidates = findChestMergeCandidates(group, heldLocation);
        ChestMergeCandidate active = activeChestMergeCandidate(candidates, heldLocation);
        Set<Block> shownChests = new HashSet<>();
        for (ChestMergeCandidate candidate : candidates) {
            if (!shownChests.contains(candidate.chestBlock())
                    && shownChests.size() >= ATTACHMENT_MAX_PREVIEWS) continue;
            shownChests.add(candidate.chestBlock());
            Color color = candidate.equals(active)
                    ? Color.fromRGB(40, 255, 70) : Color.fromRGB(255, 45, 45);
            drawChestMergeOutline(player, candidate, color);
        }
    }

    private ChestMergeCandidate activeChestMergeCandidate(
            List<ChestMergeCandidate> candidates, Location heldLocation) {
        return candidates.stream()
                .filter(candidate -> isChestEnteringSlot(heldLocation, candidate))
                .findFirst().orElse(null);
    }

    private boolean isChestEnteringSlot(Location heldLocation, ChestMergeCandidate candidate) {
        Location targetCenter = candidate.targetBlock().getLocation().add(0.5, 0.5, 0.5);
        double acrossSide = candidate.side().getModX() != 0
                ? Math.abs(heldLocation.getZ() - targetCenter.getZ())
                : Math.abs(heldLocation.getX() - targetCenter.getX());
        Block chestBlock = candidate.chestBlock();
        BlockFace side = candidate.side();
        double sidePlane = side.getModX() != 0
                ? chestBlock.getX() + (side.getModX() > 0 ? 1.0 : 0.0)
                : chestBlock.getZ() + (side.getModZ() > 0 ? 1.0 : 0.0);
        double heldSidePosition = side.getModX() != 0 ? heldLocation.getX() : heldLocation.getZ();
        int sideDirection = side.getModX() != 0 ? side.getModX() : side.getModZ();
        double distanceFromSide = (heldSidePosition - sidePlane) * sideDirection;
        return isCenteredOnAttachmentFace(distanceFromSide)
                && acrossSide <= ATTACHMENT_ALIGNMENT_THRESHOLD
                && Math.abs(heldLocation.getY() - targetCenter.getY())
                <= ATTACHMENT_ALIGNMENT_THRESHOLD;
    }

    private boolean isCenteredOnAttachmentFace(double distanceFromSide) {
        return distanceFromSide >= -ATTACHMENT_FACE_CENTER_TOLERANCE
                && distanceFromSide <= ATTACHMENT_FACE_CENTER_TOLERANCE;
    }

    private boolean isSingleHeldChest(HeldBlockGroup group) {
        if (group.parts.size() != 1) return false;
        BlockData data = Bukkit.createBlockData(group.parts.getFirst().blockData);
        return data instanceof Chest chest && chest.getType() == Chest.Type.SINGLE;
    }

    private void updateBlockAttachmentPreview(Player player, HeldBlockGroup group, Location heldLocation) {
        if (currentTick % 2 != 0 || !block_attachment_enabled) return;
        List<BlockPart> placementParts = rotatedPartsForRelease(group, player);
        Location placementAnchor = heldLocation.clone().subtract(
                releaseVisualOffset(group, player));
        int shown = 0;
        for (BlockAttachmentCandidate candidate : findBlockAttachmentCandidates(placementParts, placementAnchor)) {
            if (!isBlockEnteringSlot(placementAnchor, candidate)) continue;
            drawBlockAttachmentOutline(player, candidate.targetBlock(), candidate.face(),
                    Color.fromRGB(40, 255, 70));
            if (++shown >= ATTACHMENT_MAX_PREVIEWS) break;
        }
    }

    private Vector releaseVisualOffset(HeldBlockGroup group, Player player) {
        if (!group.gestureRotationUsed) {
            return rotateVectorY(group.rootVisualOffset,
                    -yawDelta(group.initialPlayerYaw, player.getLocation().getYaw()));
        }
        Quaternionf rotation = heldBlockRotation(group, player);
        Quaternionf snappedRotation = requiresHorizontalGroupRotation(group.parts)
                ? snapYawRotation(rotation) : snapCubeRotation(rotation);
        return transformVector(snappedRotation, group.rootVisualOffset);
    }

    private List<BlockAttachmentCandidate> findBlockAttachmentCandidates(
            List<BlockPart> parts, Location heldLocation) {
        if (parts.isEmpty()) return List.of();
        World world = heldLocation.getWorld();
        if (world == null) return List.of();

        List<BlockAttachmentCandidate> candidates = new ArrayList<>();
        for (BlockPart contactPart : parts) {
            boolean carriedChest = Bukkit.createBlockData(contactPart.blockData) instanceof Chest;
            double partX = heldLocation.getX() + contactPart.x;
            double partY = heldLocation.getY() + contactPart.y;
            double partZ = heldLocation.getZ() + contactPart.z;
            int centerX = Location.locToBlock(partX);
            int centerY = Location.locToBlock(partY);
            int centerZ = Location.locToBlock(partZ);
            for (int x = centerX - 2; x <= centerX + 2; x++) {
                for (int y = centerY - 2; y <= centerY + 2; y++) {
                    for (int z = centerZ - 2; z <= centerZ + 2; z++) {
                        if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                        Block targetBlock = world.getBlockAt(x, y, z);
                        if (!targetBlock.getType().isSolid()) continue;
                        if (carriedChest && targetBlock.getBlockData() instanceof Chest) continue;
                        double distanceSquared = targetBlock.getLocation().add(0.5, 0.5, 0.5)
                                .distanceSquared(new Location(world, partX, partY, partZ));
                        if (distanceSquared > ATTACHMENT_SEARCH_RADIUS * ATTACHMENT_SEARCH_RADIUS) continue;

                        for (BlockFace face : ATTACHMENT_FACES) {
                            Block targetCell = targetBlock.getRelative(face);
                            Block anchorBlock = targetCell.getRelative(
                                    -contactPart.x, -contactPart.y, -contactPart.z);
                            if (!canPlaceAttachmentAt(world, anchorBlock, parts)) continue;
                            candidates.add(new BlockAttachmentCandidate(
                                    targetBlock, face, anchorBlock, contactPart, distanceSquared));
                        }
                    }
                }
            }
        }
        candidates.sort(Comparator.comparingDouble(BlockAttachmentCandidate::distanceSquared)
                .thenComparingInt(candidate -> candidate.targetBlock().getX())
                .thenComparingInt(candidate -> candidate.targetBlock().getY())
                .thenComparingInt(candidate -> candidate.targetBlock().getZ())
                .thenComparingInt(candidate -> candidate.face().getModX())
                .thenComparingInt(candidate -> candidate.face().getModY())
                .thenComparingInt(candidate -> candidate.face().getModZ()));
        return candidates;
    }

    private boolean canPlaceAttachmentAt(World world, Block anchorBlock, List<BlockPart> parts) {
        Set<Block> occupiedCells = new HashSet<>();
        for (BlockPart part : parts) {
            Block cell = anchorBlock.getRelative(part.x, part.y, part.z);
            if (cell.getY() < world.getMinHeight() || cell.getY() >= world.getMaxHeight()
                    || !world.isChunkLoaded(cell.getX() >> 4, cell.getZ() >> 4)
                    || !cell.getType().isAir()
                    || !occupiedCells.add(cell)) return false;
        }
        return true;
    }

    private boolean isBlockEnteringSlot(Location heldLocation, BlockAttachmentCandidate candidate) {
        BlockPart contact = candidate.contactPart();
        double[] held = {
                heldLocation.getX() + contact.x,
                heldLocation.getY() + contact.y,
                heldLocation.getZ() + contact.z
        };
        Block target = candidate.targetBlock();
        BlockFace face = candidate.face();
        int normalAxis = face.getModX() != 0 ? 0 : face.getModY() != 0 ? 1 : 2;
        int direction = face.getModX() != 0 ? face.getModX()
                : face.getModY() != 0 ? face.getModY() : face.getModZ();
        int[] blockCoordinates = {target.getX(), target.getY(), target.getZ()};
        double sidePlane = blockCoordinates[normalAxis] + (direction > 0 ? 1.0 : 0.0);
        double distanceFromSide = (held[normalAxis] - sidePlane) * direction;
        if (!isCenteredOnAttachmentFace(distanceFromSide)) return false;

        for (int axis = 0; axis < 3; axis++) {
            if (axis != normalAxis
                    && Math.abs(held[axis] - (blockCoordinates[axis] + 0.5))
                    > ATTACHMENT_ALIGNMENT_THRESHOLD) return false;
        }
        return true;
    }

    private void drawBlockAttachmentOutline(Player player, Block block, BlockFace face, Color color) {
        int normalAxis = face.getModX() != 0 ? 0 : face.getModY() != 0 ? 1 : 2;
        int firstAxis = (normalAxis + 1) % 3;
        int secondAxis = (normalAxis + 2) % 3;
        int direction = face.getModX() != 0 ? face.getModX()
                : face.getModY() != 0 ? face.getModY() : face.getModZ();
        int[] coordinates = {block.getX(), block.getY(), block.getZ()};
        double overhang = ATTACHMENT_OUTLINE_OVERHANG;
        double[] low = {block.getX() - overhang, block.getY() - overhang, block.getZ() - overhang};
        double[] high = {block.getX() + 1.0 + overhang,
                block.getY() + 1.0 + overhang, block.getZ() + 1.0 + overhang};
        double plane = coordinates[normalAxis] + (direction > 0 ? 1.0 : 0.0) + direction * overhang;
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.0f);

        for (int step = 0; step <= 8; step++) {
            double first = low[firstAxis] + (high[firstAxis] - low[firstAxis]) * step / 8.0;
            double second = low[secondAxis] + (high[secondAxis] - low[secondAxis]) * step / 8.0;
            spawnFaceOutlineParticle(player, normalAxis, firstAxis, secondAxis,
                    plane, first, low[secondAxis], dust);
            spawnFaceOutlineParticle(player, normalAxis, firstAxis, secondAxis,
                    plane, first, high[secondAxis], dust);
            spawnFaceOutlineParticle(player, normalAxis, firstAxis, secondAxis,
                    plane, low[firstAxis], second, dust);
            spawnFaceOutlineParticle(player, normalAxis, firstAxis, secondAxis,
                    plane, high[firstAxis], second, dust);
        }
    }

    private void spawnFaceOutlineParticle(Player player, int normalAxis, int firstAxis, int secondAxis,
                                          double plane, double first, double second,
                                          Particle.DustOptions dust) {
        double[] point = new double[3];
        point[normalAxis] = plane;
        point[firstAxis] = first;
        point[secondAxis] = second;
        player.spawnParticle(Particle.DUST, point[0], point[1], point[2], 1, dust);
    }

    private List<ChestMergeCandidate> findChestMergeCandidates(
            HeldBlockGroup group, Location heldLocation) {
        if (!isSingleHeldChest(group)) return List.of();
        Material material = Bukkit.createBlockData(group.parts.getFirst().blockData).getMaterial();
        World world = heldLocation.getWorld();
        if (world == null) return List.of();

        int centerX = heldLocation.getBlockX();
        int centerY = heldLocation.getBlockY();
        int centerZ = heldLocation.getBlockZ();
        List<ChestMergeCandidate> candidates = new ArrayList<>();
        for (int x = centerX - 2; x <= centerX + 2; x++) {
            for (int y = centerY - 2; y <= centerY + 2; y++) {
                for (int z = centerZ - 2; z <= centerZ + 2; z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                    Block chestBlock = world.getBlockAt(x, y, z);
                    if (!(chestBlock.getBlockData() instanceof Chest chestData)
                            || chestData.getType() != Chest.Type.SINGLE
                            || chestBlock.getType() != material) continue;

                    double chestDistanceSquared = heldLocation.distanceSquared(
                            chestBlock.getLocation().add(0.5, 0.5, 0.5));
                    if (chestDistanceSquared > ATTACHMENT_SEARCH_RADIUS * ATTACHMENT_SEARCH_RADIUS) continue;

                    for (int direction : new int[]{-1, 1}) {
                        BlockFace side = rotateHorizontal(chestData.getFacing(), direction);
                        Block targetBlock = chestBlock.getRelative(side);
                        if (!canAttachChestAt(chestBlock, targetBlock)) continue;
                        double distanceSquared = heldLocation.distanceSquared(
                                targetBlock.getLocation().add(0.5, 0.5, 0.5));
                        candidates.add(new ChestMergeCandidate(
                                chestBlock, targetBlock, side, distanceSquared));
                    }
                }
            }
        }
        candidates.sort(Comparator.comparingDouble(ChestMergeCandidate::distanceSquared)
                .thenComparingInt(candidate -> candidate.chestBlock().getX())
                .thenComparingInt(candidate -> candidate.chestBlock().getY())
                .thenComparingInt(candidate -> candidate.chestBlock().getZ())
                .thenComparingInt(candidate -> candidate.side().getModX())
                .thenComparingInt(candidate -> candidate.side().getModZ()));
        return candidates;
    }

    private boolean canAttachChestAt(Block chestBlock, Block targetBlock) {
        if (!targetBlock.getWorld().isChunkLoaded(
                    targetBlock.getX() >> 4, targetBlock.getZ() >> 4)
                || !chestBlock.getRelative(BlockFace.DOWN).getType().isSolid()
                || !targetBlock.getType().isAir()
                || !targetBlock.getRelative(BlockFace.DOWN).getType().isSolid()) return false;
        return true;
    }

    private void drawChestMergeOutline(Player player, ChestMergeCandidate candidate, Color color) {
        Block chest = candidate.chestBlock();
        BlockFace side = candidate.side();
        double overhang = ATTACHMENT_OUTLINE_OVERHANG;
        double faceX = chest.getX() + (side.getModX() > 0 ? 1.0 + overhang : -overhang);
        double faceZ = chest.getZ() + (side.getModZ() > 0 ? 1.0 + overhang : -overhang);
        double lowY = chest.getY() - overhang;
        double highY = chest.getY() + 1.0 + overhang;
        double lowAcross = side.getModX() != 0
                ? chest.getZ() - overhang : chest.getX() - overhang;
        double highAcross = side.getModX() != 0
                ? chest.getZ() + 1.0 + overhang : chest.getX() + 1.0 + overhang;
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.0f);

        for (int step = 0; step <= 8; step++) {
            double across = lowAcross + (highAcross - lowAcross) * step / 8.0;
            double height = lowY + (highY - lowY) * step / 8.0;
            spawnChestOutlineParticle(player, side, faceX, faceZ, across, lowY, dust);
            spawnChestOutlineParticle(player, side, faceX, faceZ, across, highY, dust);
            spawnChestOutlineParticle(player, side, faceX, faceZ, lowAcross, height, dust);
            spawnChestOutlineParticle(player, side, faceX, faceZ, highAcross, height, dust);
        }
    }

    private void spawnChestOutlineParticle(Player player, BlockFace side, double faceX, double faceZ,
                                           double across, double height, Particle.DustOptions dust) {
        double x = side.getModX() != 0 ? faceX : across;
        double z = side.getModZ() != 0 ? faceZ : across;
        player.spawnParticle(Particle.DUST, x, height, z, 1, dust);
    }

    private void updateRotationGizmo(HeldBlockGroup group, Location center, Quaternionf rotation) {
        double extent = group.parts.stream()
                .mapToDouble(part -> Math.max(Math.abs(part.x), Math.max(Math.abs(part.y), Math.abs(part.z))))
                .max().orElse(0.0);
        float radius = (float) (Math.max(0.65, Math.min(1.5, extent + 0.35)) * 1.5);
        for (int axis = 0; axis < 3; axis++) {
            for (int point = 0; point < ROTATION_GIZMO_SEGMENTS; point++) {
                double angle = 2.0 * Math.PI * point / ROTATION_GIZMO_SEGMENTS;
                float a = (float) (radius * Math.cos(angle));
                float b = (float) (radius * Math.sin(angle));
                Vector local = switch (axis) {
                    case 0 -> new Vector(0.0, a, b);
                    case 1 -> new Vector(a, 0.0, b);
                    default -> new Vector(a, b, 0.0);
                };
                Vector tangent = switch (axis) {
                    case 0 -> new Vector(0.0, -Math.sin(angle), Math.cos(angle));
                    case 1 -> new Vector(-Math.sin(angle), 0.0, Math.cos(angle));
                    default -> new Vector(-Math.sin(angle), Math.cos(angle), 0.0);
                };
                int index = axis * ROTATION_GIZMO_SEGMENTS + point;
                BlockDisplay display = rotationGizmoDisplay(group, center, index);
                Location displayLocation = center.clone().add(transformVector(rotation, local));
                displayLocation.setYaw(0.0f);
                displayLocation.setPitch(0.0f);
                display.teleport(displayLocation);
                Vector3f tangentDirection = new Vector3f(
                        (float) tangent.getX(), (float) tangent.getY(), (float) tangent.getZ());
                rotation.transform(tangentDirection);
                Quaternionf segmentRotation = new Quaternionf().rotationTo(
                        new Vector3f(0.0f, 0.0f, 1.0f), tangentDirection.normalize());
                float segmentLength = (float) (2.0 * radius
                        * Math.sin(Math.PI / ROTATION_GIZMO_SEGMENTS));
                Vector3f translation = new Vector3f(
                        -0.0375f, -0.0375f, -segmentLength / 2.0f);
                segmentRotation.transform(translation);
                display.setTransformation(new Transformation(
                        translation,
                        segmentRotation,
                        new Vector3f(0.075f, 0.075f, segmentLength),
                        new Quaternionf()));
            }
        }
    }

    private BlockDisplay rotationGizmoDisplay(HeldBlockGroup group, Location location, int index) {
        while (group.rotationGizmoDisplays.size() <= index) {
            int axis = group.rotationGizmoDisplays.size() / ROTATION_GIZMO_SEGMENTS;
            BlockDisplay display = location.getWorld().spawn(location, BlockDisplay.class, entity -> {
                entity.setBlock(Bukkit.createBlockData(ROTATION_GIZMO_BLOCKS[axis]));
                entity.setPersistent(false);
                entity.setGravity(false);
                entity.setInterpolationDelay(0);
                entity.setInterpolationDuration(0);
            });
            group.rotationGizmoDisplays.add(display);
        }
        BlockDisplay display = group.rotationGizmoDisplays.get(index);
        if (display.getWorld() != location.getWorld()) {
            clearRotationGizmo(group);
            return rotationGizmoDisplay(group, location, index);
        }
        return display;
    }

    private void clearRotationGizmo(HeldBlockGroup group) {
        for (BlockDisplay display : group.rotationGizmoDisplays) {
            if (display.isValid()) display.remove();
        }
        group.rotationGizmoDisplays.clear();
    }

    private Vector rotateVectorY(Vector vector, float degrees) {
        double radians = Math.toRadians(degrees);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        return new Vector(
                vector.getX() * cos + vector.getZ() * sin,
                vector.getY(),
                -vector.getX() * sin + vector.getZ() * cos
        );
    }

    private Vector transformVector(Quaternionf rotation, Vector vector) {
        Vector3f transformed = rotation.transform(new Vector3f(
                (float) vector.getX(), (float) vector.getY(), (float) vector.getZ()));
        return new Vector(transformed.x, transformed.y, transformed.z);
    }

    private void launch(Player player) {
        Entity e = release(player, false);
        if (e != null) {
            double launchPower = gunValues(player).launchPower();
            Vector velocity = player.getEyeLocation().getDirection().multiply(launchPower).add(e.getVelocity());
            e.setVelocity(velocity);
            fallingBlockService.applyGroupVelocity(e, velocity);
            fallingBlockService.trackGroupImpacts(e);
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1f, 0.5f);
            spawnEntityEffect(e, Particle.CRIT, 16, 0.2, 0.15);
        }
    }
    private void launch(Player player, Entity entity) {
        if (entity != null) {
            entity.setVelocity(player.getEyeLocation().getDirection().multiply(gunValues(player).launchPower()));
            fallingBlockService.applyGroupVelocity(entity, entity.getVelocity());
            fallingBlockService.trackGroupImpacts(entity);
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1f, 0.5f);
            spawnEntityEffect(entity, Particle.CRIT, 16, 0.2, 0.15);
        }
    }

    Entity release(Player player) {
        return release(player, true);
    }

    private Entity release(Player player, boolean showReleaseEffect) {
        if (!this.playerEntityMap.containsKey(player)) return null;
        Vector inheritedMomentum = sampleHeldMotion(player, holdDistance(player));
        HeldDisplayCapture displayCapture = heldDisplayCaptures.get(player);
        HeldBlockGroup heldBlockGroup = heldBlockGroups.get(player);
        ItemStack item = player.getInventory().getItemInMainHand();

        Entity entity = this.playerEntityMap.get(player);
        if (entity == null) return null;
        if (heldBlockGroup != null && heldBlockGroup.sneakRotationActive) {
            endSneakRotation(player, heldBlockGroup, player.getLocation().getYaw());
        }
        if (heldBlockGroup != null) clearRotationGizmo(heldBlockGroup);
        if (displayCapture != null) {
            entity = restoreDisplayCapture(player, displayCapture, entity.getLocation());
            if (entity == null) return null;
            heldDisplayCaptures.remove(player);
            originalGravity.remove(displayCapture.display != null
                    ? displayCapture.display.getUniqueId()
                    : entity.getUniqueId());
        }
        AbstractArrow.PickupStatus arrowPickupStatus = heldArrowPickupStatuses.remove(player);
        if (entity instanceof AbstractArrow arrow && arrowPickupStatus != null) {
            arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            PendingArrowPickupRestore pendingRestore = new PendingArrowPickupRestore(arrowPickupStatus);
            pendingRestore.task = scheduler.runTaskLater(plugin, () -> {
                if (pendingArrowPickupRestores.remove(arrow.getUniqueId(), pendingRestore)
                        && arrow.isValid()) {
                    arrow.setPickupStatus(pendingRestore.pickupStatus);
                }
            }, 10L);
            pendingArrowPickupRestores.put(arrow.getUniqueId(), pendingRestore);
        }

        heldMotionSamples.remove(player);
        heldBlockGroups.remove(player);
        this.playerEntityMap.remove(player);

        playerEntityLocationMap.remove(player);
        playerGrabTime.remove(player);
        if (displayCapture == null) {
            entity.setGravity(originalGravity.getOrDefault(entity.getUniqueId(), true));
        }
        originalGravity.remove(entity.getUniqueId());
        if (entity instanceof LivingEntity le) {
            le.setCollidable(originalCollectable.getOrDefault(le.getUniqueId(), true));
            originalCollectable.remove(le.getUniqueId());
        }
        invulnerableEntities.remove(entity.getUniqueId()); // Удаляем из списка неуязвимых

        if (isGravityGun(item)) {
            item.editMeta(im -> {
                if (im instanceof CrossbowMeta cm) {
                    cm.setChargedProjectiles(null);
                    CustomModelDataComponent cmd = cm.getCustomModelDataComponent();
                    cmd.setStrings(List.of("gravity-gun"));
                    cm.setCustomModelDataComponent(cmd);
                }
            });
        }

        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        pdc.set(keyGG_is_holding, PersistentDataType.BOOLEAN, false);

        if (entity instanceof Display && Boolean.TRUE.equals(pdc.get(keyIsBlock, PersistentDataType.BOOLEAN))) {
            String savedBlockData = pdc.get(keyBlockData, PersistentDataType.STRING);
            if (heldBlockGroup == null && savedBlockData == null) return null;
            List<BlockPart> parts = heldBlockGroup == null
                    ? List.of(new BlockPart(0, 0, 0, savedBlockData,
                    pdc.get(keyInventoryData, PersistentDataType.STRING),
                    pdc.get(keyBlockExtraData, PersistentDataType.STRING),
                    pdc.getOrDefault(keyUseItemDisplay, PersistentDataType.BOOLEAN, false)))
                    : heldBlockGroup.parts;
            boolean freeRotation = heldBlockGroup != null && heldBlockGroup.gestureRotationUsed;
            Quaternionf releaseRotation = heldBlockGroup == null
                    ? new Quaternionf()
                    : heldBlockRotation(heldBlockGroup, player);
            Quaternionf snappedRotation = freeRotation
                    ? requiresHorizontalGroupRotation(parts)
                    ? snapYawRotation(releaseRotation) : snapCubeRotation(releaseRotation)
                    : null;
            int steps = heldBlockGroup == null || freeRotation ? 0 : heldRotationSteps(heldBlockGroup, player);
            Vector releaseOffset = heldBlockGroup == null
                    ? new Vector() : releaseVisualOffset(heldBlockGroup, player);
            Location anchorLocation = entity.getLocation().clone().subtract(releaseOffset);
            boolean bedGroup = parts.size() == 2
                    && parts.stream().allMatch(part -> Bukkit.createBlockData(part.blockData) instanceof Bed);
            List<BlockPart> rotatedParts = new ArrayList<>();
            List<FallingBlock> fallingBlocks = new ArrayList<>();
            List<ItemStack> fallingVisualItems = new ArrayList<>();
            UUID groupId = UUID.randomUUID();
            rotatedParts.addAll(rotateBlockParts(parts, freeRotation, snappedRotation, steps));

            if (chest_attachment_enabled && heldBlockGroup != null && isSingleHeldChest(heldBlockGroup)) {
                ChestMergeCandidate mergeCandidate = activeChestMergeCandidate(
                        findChestMergeCandidates(heldBlockGroup, entity.getLocation()), entity.getLocation());
                if (mergeCandidate != null && fallingBlockService.mergeChest(
                        rotatedParts.getFirst(), mergeCandidate.chestBlock(),
                        mergeCandidate.targetBlock(), mergeCandidate.side())) {
                    for (Display display : heldBlockGroup.displays) {
                        if (display.isValid()) display.remove();
                    }
                    entity.remove();
                    Location mergeLocation = mergeCandidate.targetBlock().getLocation().add(0.5, 0.5, 0.5);
                    player.getWorld().playSound(mergeLocation, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1f, 2f);
                    if (showReleaseEffect) {
                        player.spawnParticle(Particle.CLOUD, mergeLocation, 10, 0.2, 0.2, 0.2, 0.02);
                    }
                    return null;
                }
            }

            if (block_attachment_enabled) {
                Location heldReleaseLocation = anchorLocation;
                BlockAttachmentCandidate attachment = findBlockAttachmentCandidates(
                                rotatedParts, heldReleaseLocation).stream()
                        .filter(candidate -> isBlockEnteringSlot(heldReleaseLocation, candidate))
                        .findFirst().orElse(null);
                if (attachment != null && fallingBlockService.placeAttachedParts(
                        rotatedParts, attachment.anchorBlock(), attachment.targetBlock(),
                        attachment.face(), attachment.contactPart())) {
                    if (heldBlockGroup != null) {
                        for (Display display : heldBlockGroup.displays) {
                            if (display.isValid()) display.remove();
                        }
                    }
                    entity.remove();
                    Location attachLocation = attachment.anchorBlock().getLocation().add(0.5, 0.5, 0.5);
                    player.getWorld().playSound(attachLocation, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1f, 2f);
                    if (showReleaseEffect) {
                        player.spawnParticle(Particle.CLOUD, attachLocation, 10, 0.2, 0.2, 0.2, 0.02);
                    }
                    return null;
                }
            }

            for (BlockPart rotatedPart : rotatedParts) {
                BlockData data = Bukkit.createBlockData(rotatedPart.blockData);
                Vector offset = new Vector(rotatedPart.x, rotatedPart.y, rotatedPart.z);
                Location spawnLocation = anchorLocation.clone().add(offset);
                ItemStack fallingVisualItem = rotatedPart.itemDisplay ? createDisplayItem(rotatedPart, data) : null;
                boolean hasFallingVisual = fallingVisualItem != null && !fallingVisualItem.getType().isAir();
                FallingBlock fallingBlock = fallingBlockService.spawn(
                        spawnLocation, rotatedPart, data, fallingVisualItem,
                        parts.size() > 1 ? groupId : null, fallingBlocks.size(), bedGroup);
                fallingVisualItems.add(hasFallingVisual ? fallingVisualItem : null);
                fallingBlocks.add(fallingBlock);
            }

            if (bedGroup && fallingVisualItems.stream().allMatch(Objects::nonNull)) {
                BlockPart bedPart = rotatedParts.getFirst();
                BlockData bedData = Bukkit.createBlockData(bedPart.blockData);
                fallingBlockService.spawnGroupVisual(fallingBlocks.getFirst(), bedPart, bedData,
                        fallingVisualItems.getFirst(), bedVisualOffset(rotatedParts, true));
            }

            if (heldBlockGroup != null) {
                for (int index = 1; index < heldBlockGroup.displays.size(); index++) {
                    heldBlockGroup.displays.get(index).remove();
                }
            }
            entity.remove();
            entity = fallingBlocks.getFirst();
            if (rotatedParts.size() > 1) {
                fallingBlockService.registerGroup(groupId, rotatedParts, fallingBlocks);
            }
        }

        if (displayCapture != null && displayCapture.projectile) {
            Vector direction = player.getEyeLocation().getDirection().normalize();
            entity.setRotation(player.getEyeLocation().getYaw(), player.getEyeLocation().getPitch());
            entity.setVelocity(direction.multiply(Math.max(displayCapture.velocity.length(), gunValues(player).launchPower())));
        } else {
            entity.setVelocity(inheritedMomentum);
        }
        fallingBlockService.applyGroupVelocity(entity, inheritedMomentum);
        fallingBlockService.trackGroupImpacts(entity);

        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1f, 2f);
        if (showReleaseEffect) {
            spawnEntityEffect(entity, Particle.CLOUD, 10, 0.2, 0.02);
        }
        return entity;
    }




    private ItemDisplay createFallingVisual(FallingBlock fallingBlock, BlockPart part, BlockData data,
                                            ItemStack displayItem, Vector offset) {
        ItemDisplay display = fallingBlock.getWorld().spawn(fallingBlock.getLocation().add(offset), ItemDisplay.class, entity -> {
            entity.setItemStack(displayItem);
            entity.setItemDisplayTransform(ItemDisplayTransform.NONE);
            entity.setPersistent(false);
            entity.getPersistentDataContainer().set(keyGG_is_holding, PersistentDataType.BOOLEAN, true);
        });
        configureDisplayMovement(display, DISPLAY_TELEPORT_DURATION);
        applyDisplayTransform(display, part, data, itemDisplayBaseRotation(part, data));
        return display;
    }

    public void releaseAll() {
        new HashSet<>(playerEntityMap.keySet()).forEach(this::release);
        fallingBlockService.releaseAll();
    }

    private boolean isAllowEntityType(EntityType type) {
        return isAllowEntityType(type, GravityGun.gravityGunSettings.read(null));
    }

    private boolean isAllowEntityType(EntityType type, GravityGunSettings.Values gun) {
        if (gun.entityListMode() == ListMode.DISABLED) return true;
        boolean contains = gun.entityTypes().contains(type);
        return gun.entityListMode() == ListMode.WHITELIST ? contains : !contains;
    }

    private boolean isAllowMaterial(Material mat) {
        return isAllowMaterial(mat, GravityGun.gravityGunSettings.read(null));
    }

    private boolean isAllowMaterial(Material mat, GravityGunSettings.Values gun) {
        if (gun.blockListMode() == ListMode.DISABLED) return true;
        boolean contains = gun.blockTypes().contains(mat);
        return gun.blockListMode() == ListMode.WHITELIST ? contains : !contains;
    }

    @EventHandler
    public void onEntityDamageByEntity(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Player player) {
            Entity target = fallingBlockService.resolveVisual(e.getEntity());
            if (isGravityGun(player.getInventory().getItemInMainHand())) {
                GravityGunSettings.Values gun = gunValues(player);
                if (isAllowEntityType(target.getType(), gun) && (gun.allowPlayers() || !(target instanceof Player))) {
                    if (this.playerEntityMap.containsKey(player) && target.equals(this.playerEntityMap.get(player))) {
                        e.setCancelled(true);
                        launch(player);
                    } else if (!this.playerEntityMap.containsValue(target)) {
                        e.setCancelled(true);
                        launch(player, target);
                    }
                }
            }
        }
    }

    @EventHandler
    public void onEntityDamage(EntityDamageEvent e) {
        Long invulnerabilityEnd = invulnerableEntities.get(e.getEntity().getUniqueId());
        if (invulnerabilityEnd != null) {
            long now = System.currentTimeMillis();
            if (now < invulnerabilityEnd) {
                e.setCancelled(true);
            } else {
                invulnerableEntities.remove(e.getEntity().getUniqueId());
            }
        }
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent e) {
        if (playerEntityMap.containsValue(e.getEntity())) {
            for (Map.Entry<Player, Entity> entry : playerEntityMap.entrySet()) {
                if (entry.getValue().equals(e.getEntity())) {
                    release(entry.getKey());
                    break;
                }
            }
        }
    }

    @EventHandler
    void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        release(player);
        actionBarPlayers.remove(player);
        playerLastGrabTime.remove(player);
        playerLastMissSound.remove(player);
        playerGrabTime.remove(player);
        heldMotionSamples.remove(player);
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        heldMotionSamples.remove(event.getPlayer());
    }

    @EventHandler
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        heldMotionSamples.remove(player);
        Entity held = playerEntityMap.get(player);
        Location offset = playerEntityLocationMap.get(player);
        if (held == null || offset == null || !held.isValid()) return;

        Location target = heldTargetLocation(player, held, offset);
        teleportHeldEntityToWorld(player, held, target);
    }

    @EventHandler public void onDeath(PlayerDeathEvent e) {
        if (playerEntityMap.containsValue(e.getEntity())) {
            for (Map.Entry<Player, Entity> entry : playerEntityMap.entrySet()) {
                if (entry.getValue().equals(e.getEntity())) {
                    release(entry.getKey());
                    break;
                }
            }
        } else if (playerEntityMap.containsKey(e.getEntity())) {
            release(e.getEntity());
        }
    }






    public boolean onEntityCropOrChangeBlockItem(Entity entity, Block block) {
        return fallingBlockService.handleChangeBlock(entity, block);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        event.setCancelled(onEntityCropOrChangeBlockItem(event.getEntity(), event.getBlock()));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityDropItem(EntityDropItemEvent event) {
        event.setCancelled(onEntityCropOrChangeBlockItem(event.getEntity(), event.getEntity().getLocation().getBlock()));
    }


    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        updateHotbarItems(event.getPlayer());
    }

    @EventHandler
    public void onLocaleChange(PlayerLocaleChangeEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            updateHotbarItems(event.getPlayer());
        }, 3L);
    }

    @EventHandler
    public void onPlayerInventorySlotChangeEvent(PlayerInventorySlotChangeEvent event) {
        updateGravityGun(event.getNewItemStack(), event.getPlayer());
        updateGravityGun(event.getOldItemStack(), event.getPlayer());
    }

    @EventHandler
    public void onEntityPickupItemEvent(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player) {
            updateGravityGun(event.getItem().getItemStack(), player);
        }
    }
}
package me.dl.GravityGun;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import io.papermc.paper.entity.TeleportFlag;
import io.papermc.paper.event.player.PlayerArmSwingEvent;
import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import io.papermc.paper.block.TileStateInventoryHolder;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.bukkit.*;
import org.bukkit.block.Banner;
import org.bukkit.block.Beacon;
import org.bukkit.block.Bell;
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
    private final Material MATERIAL = Material.CROSSBOW;
    private final MiniMessage mm = MiniMessage.miniMessage();
    private final GravityGun plugin;
    private final LanguageManager lang;

    List<Material> dangerousFallingBlock = List.of(Material.ANVIL, Material.CHIPPED_ANVIL, Material.DAMAGED_ANVIL, Material.POINTED_DRIPSTONE);
    List<Material> ignoreChangeFallingBlock = List.of(Material.SAND, Material.RED_SAND, Material.GRAVEL, Material.ANVIL, Material.CHIPPED_ANVIL, Material.DAMAGED_ANVIL, Material.POINTED_DRIPSTONE);

    // Параметры механики
    private String configName;
    private double range, pull_range, pull_force, launch_power;
    private double hold_distance_min, hold_distance_max, hold_distance_step;
    private double grab_cooldown, hold_max_time;
    private double momentum_multiplier, momentum_max_speed;
    private boolean momentum_enabled, effects_enabled, display_items_enabled;
    private boolean debug_enabled;

    public enum ListMode { BLACKLIST, WHITELIST, DISABLED;
        public static ListMode safeValueOf(String name) {
            try { return valueOf(name.toUpperCase()); } catch (Exception e) { return DISABLED; }
        }
    }

    private ListMode list_entities_mode, list_blocks_mode;
    private List<EntityType> list_entity_types;
    private List<Material> list_block_types;
    private boolean allow_grab_player, allow_grab_entities, allow_grab_blocks;

    // Ключи данных
    private final NamespacedKey keyGravityGun = new NamespacedKey(GravityGun.getInstance(), "GravityGun");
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
    private final Map<UUID, FallingBlockGroup> fallingBlockGroups = new HashMap<>();
    private final Map<UUID, Location> trackedImpactLocations = new HashMap<>();
    private final Map<UUID, Boolean> originalGravity = new HashMap<>();
    private final Map<UUID, Boolean> originalCollectable = new HashMap<>();
    private final Map<Player, Long> playerLastGrabTime = new HashMap<>();
    private final Map<Player, Long> playerLastMissSound = new HashMap<>();
    private final Map<Player, Long> playerGrabTime = new HashMap<>();
    private final Map<UUID, Long> invulnerableEntities = new HashMap<>();
    private final Set<UUID> restoredFallingBlocks = ConcurrentHashMap.newKeySet();

    private static final BlockFace[] HORIZONTAL_FACES = {
            BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST
    };

    private static final BukkitScheduler scheduler = Bukkit.getScheduler();
    int taskId;

    private float task_i = 0.0F;
    private float task_i_sound_amb = 0.0F;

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

    private static final class BlockPart {
        private final int x;
        private final int y;
        private final int z;
        private final String blockData;
        private final String inventoryData;
        private final String extraData;
        private final boolean itemDisplay;

        private BlockPart(int x, int y, int z, String blockData, String inventoryData,
                          String extraData, boolean itemDisplay) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.blockData = blockData;
            this.inventoryData = inventoryData;
            this.extraData = extraData;
            this.itemDisplay = itemDisplay;
        }
    }

    private static final class HeldBlockGroup {
        private final List<BlockPart> parts;
        private final List<Display> displays;
        private final List<Integer> displayParts;
        private final float initialPlayerYaw;
        private final Vector rootVisualOffset;

        private HeldBlockGroup(List<BlockPart> parts, List<Display> displays,
                               List<Integer> displayParts, float initialPlayerYaw,
                               Vector rootVisualOffset) {
            this.parts = parts;
            this.displays = displays;
            this.displayParts = displayParts;
            this.initialPlayerYaw = initialPlayerYaw;
            this.rootVisualOffset = rootVisualOffset == null ? new Vector() : rootVisualOffset.clone();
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

    private static final class FallingBlockGroup {
        private final List<BlockPart> parts;
        private final List<FallingBlock> entities;

        private FallingBlockGroup(List<BlockPart> parts, List<FallingBlock> entities) {
            this.parts = parts;
            this.entities = entities;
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
        reload();
        startTickTask();
    }

    public void reload() {
        var config = GravityGun.getInstance().getConfig();

        if (config.getString("item.name", "Gravity Gun") != "") {
            config.set("item.gravity-gun.name", config.getString("item.name", "").replace("Gravity Gun", ""));
            config.set("item.name", null);
            config.setComments("item.gravity-gun.name", Collections.singletonList("If empty, it will use the default name from the language file"));
            plugin.saveConfig();
        }

        this.configName = config.getString("item.gravity-gun.name", "");

        this.range = config.getDouble("mechanics.grab.range", 8.0);
        this.grab_cooldown = config.getDouble("mechanics.grab.cooldown", 0.3);
        this.pull_range = config.getDouble("mechanics.pull.range", 25.0);
        this.pull_force = config.getDouble("mechanics.pull.force", 0.6);
        this.launch_power = config.getDouble("mechanics.launch.power", 2.0);
        this.hold_distance_min = config.getDouble("mechanics.hold.distance.min", 1.0);
        this.hold_distance_max = config.getDouble("mechanics.hold.distance.max", 8.0);
        this.hold_distance_step = config.getDouble("mechanics.hold.distance.step", 1.0);
        this.hold_max_time = config.getDouble("mechanics.hold.max-time", 0.0);
        this.momentum_enabled = config.getBoolean("mechanics.release.momentum.enabled", true);
        this.momentum_multiplier = clamp(config.getDouble("mechanics.release.momentum.multiplier", 1.0), 0.0, 3.0);
        this.momentum_max_speed = clamp(config.getDouble("mechanics.release.momentum.max-speed", 1.5), 0.0, 4.0);
        this.display_items_enabled = config.getBoolean("mechanics.hold.display-items.enabled", true);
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

        updateHotbarItems();
    }

    private static double clamp(double value, double min, double max) {
        if (!Double.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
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
        if (!effects_enabled || entity == null || !entity.isValid()) return;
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
        if (!momentum_enabled) return new Vector();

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
        Vector currentMomentum = clampVector(movement.add(cameraMovement), momentum_max_speed);
        Vector smoothedMomentum = clampVector(previous.momentum.clone().multiply(0.35)
                .add(currentMomentum.multiply(0.65)), momentum_max_speed);

        heldMotionSamples.put(player, new HeldMotionSample(
                player.getWorld(), position, direction, distance, smoothedMomentum.clone()
        ));
        return clampVector(smoothedMomentum.multiply(momentum_multiplier), momentum_max_speed);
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

    private void updateGravityGun(ItemStack item, Player player) {
        if (isGravityGun(item)) {
            item.editMeta(meta -> {
                if (configName != "") {
                    meta.displayName(mm.deserialize(configName));
                } else {
                    // Если в конфиге пусто, берем из локализации игрока
                    meta.displayName(lang.getMessage(player, "item.gravity-gun.name", "<gold>Gravity Gun"));
                }
            });
        }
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

    private boolean isGravityGun(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(keyGravityGun, PersistentDataType.BOOLEAN);
    }

    private void startTickTask() {
        taskId = scheduler.runTaskTimer(GravityGun.getInstance(), () -> {
            task_i = (task_i >= 5.0F) ? 0.0F : task_i + 1.0F;
            task_i_sound_amb = (task_i_sound_amb >= 20.0F) ? 0.0F : task_i_sound_amb + 1.0F;

            updateTrackedImpacts();
            List<Player> toRelease = new ArrayList<>();

            playerEntityMap.forEach((player, entity) -> {
                if (entity == null || !entity.isValid()) {
                    toRelease.add(player);
                    return;
                }

                Location offset = this.playerEntityLocationMap.get(player);
                Location eye = player.getEyeLocation();

                double radius = (new Location(player.getWorld(), 0, 0, 0)).distance(offset);
                sampleHeldMotion(player, radius);
                double yawRad = Math.toRadians(90.0 + eye.getYaw());
                double pitchRad = -Math.toRadians(eye.getPitch());

                double ox = radius * Math.cos(yawRad) * Math.cos(pitchRad);
                double oy = radius * Math.sin(pitchRad);
                double oz = radius * Math.sin(yawRad) * Math.cos(pitchRad);

                float yaw = (entity instanceof Player p) ? p.getEyeLocation().getYaw() : eye.getYaw();
                float pitch = (entity instanceof Player p) ? p.getEyeLocation().getPitch() : 0;

                Location targetLoc = new Location(player.getWorld(), eye.getX() + ox, eye.getY() + oy, eye.getZ() + oz, yaw, pitch);

                if (entity instanceof Display && heldBlockGroups.containsKey(player)) {
                    targetLoc.setYaw(0.0F);
                    targetLoc.setPitch(0.0F);
                }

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
                    if (currentDist > hold_distance_max * 2) {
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
                                io.papermc.paper.entity.TeleportFlag.Relative.VELOCITY_ROTATION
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
                    if (currentDist > hold_distance_max + 5.0) {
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

                if (hold_max_time > 0 && (System.currentTimeMillis() - playerGrabTime.get(player)) > hold_max_time * 1000) {
                    toRelease.add(player);
                }

                if (task_i_sound_amb == 0) player.getWorld().playSound(player, Sound.BLOCK_BEACON_AMBIENT, 0.5f, 1.5f);

            });

            for (Player p : toRelease) {
                release(p);
            }
        }, 1L, 1L).getTaskId();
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

        event.setCancelled(true);
        Location offset = playerEntityLocationMap.get(player);
        double dist = new Location(player.getWorld(), 0,0,0).distance(offset);
        double newDist = Math.max(hold_distance_min, Math.min(hold_distance_max, dist + (diff > 0 ? -1 : 1) * hold_distance_step));

        offset.multiply(newDist / dist);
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
            RayTraceResult res = player.getWorld().rayTrace(player.getEyeLocation(), player.getEyeLocation().getDirection(), range, FluidCollisionMode.NEVER, true, 0.5, e -> e != player);
            if (res != null) {
                if (res.getHitEntity() != null) {
                    Entity hit = res.getHitEntity();
                    if (isValidTarget(hit)) {
                        grab(player, hit, item);
                        return;
                    }
                } else if (res.getHitBlock() != null && allow_grab_blocks && isAllowMaterial(res.getHitBlock().getType())) {
                    grabBlock(player, res.getHitBlock(), item);
                    return;
                }
            } else {
                // Попытка притягивания (Pull)
                RayTraceResult pullRes = player.getWorld().rayTraceEntities(player.getEyeLocation(), player.getEyeLocation().getDirection(), pull_range, 1.0, e -> e != player && isValidTarget(e));
                if (pullRes != null && pullRes.getHitEntity() != null) {
                    pull(pullRes.getHitEntity(), player);
                    return;
                } else {
                    RayTraceResult entityRes = player.getWorld().rayTraceEntities(player.getEyeLocation(), player.getEyeLocation().getDirection(), range, 1.0, e -> e != player && isValidTarget(e));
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
        if ((e instanceof BlockDisplay || e instanceof ItemDisplay)
                && e.getPersistentDataContainer().has(keyGG_is_holding, PersistentDataType.BOOLEAN)) return false;
        if (e instanceof Player && !allow_grab_player) return false;
        if (!allow_grab_entities) return false;
        return isAllowEntityType(e.getType());
    }

    void grab(Player player, Entity entity, ItemStack gravityGun) {
        long now = System.currentTimeMillis();
        if (playerLastGrabTime.containsKey(player) && (now - playerLastGrabTime.get(player)) < grab_cooldown * 1000) {
            return;
        }
        playerLastGrabTime.put(player, now);
        playerGrabTime.put(player, now);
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

        if (display_items_enabled && (entity instanceof Item || entity instanceof Projectile)) {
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
                            fallingGroup = fallingBlockGroups.get(UUID.fromString(groupId));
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
                        Display display = spawnBlockDisplay(fallingBlock.getLocation(), part, fallingBlock.getBlockData());
                        setHeldBlockData(display, part);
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
                            Display display = spawnBlockDisplay(partLocation, part, Bukkit.createBlockData(part.blockData));
                            setHeldBlockData(display, part);
                            displays.add(display);
                            displayParts.add(index);
                        }

                        fallingGroup.entities.forEach(Entity::remove);
                        fallingBlockGroups.remove(UUID.fromString(groupId));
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
        if (displayCapture != null) heldDisplayCaptures.put(player, displayCapture);
        if (entity instanceof AbstractArrow arrow && arrowPickupStatus != null) {
            heldArrowPickupStatuses.put(player, arrowPickupStatus);
            arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        }
        if (carriedBlockGroup != null) {
            heldBlockGroups.put(player, carriedBlockGroup);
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
            source.setTicksLived(capture.ticksLived);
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

        source.setTicksLived(capture.ticksLived);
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
        Vector vec = player.getLocation().toVector().subtract(entity.getLocation().toVector()).normalize().multiply(pull_force);
        entity.setVelocity(vec);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_HIT, 1f, 2f);
        spawnEntityEffect(entity, Particle.ENCHANT, 8, 0.2, 0.1);
    }

    private void grabBlock(Player player, Block block, ItemStack gravityGun) {
        if (playerEntityMap.containsKey(player)) return;
        long now = System.currentTimeMillis();
        if (now - playerLastGrabTime.getOrDefault(player, 0L) < grab_cooldown * 1000) return;

        List<Block> blocks = new ArrayList<>();
        blocks.add(block);

        BlockData anchorData = block.getBlockData();
        boolean splittingChest = anchorData instanceof Chest chest && chest.getType() != Chest.Type.SINGLE;
        Block remainingChest = null;
        Chest remainingChestData = null;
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
            String inventoryData = serializeInventory(partBlock);
            String extraData = state instanceof TileState ? serializeExtraData(state) : null;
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
            Display display = spawnBlockDisplay(displayLocation, part, blockDataList.get(index));
            displays.add(display);
            displayParts.add(index);
            setHeldBlockData(display, part);
        }

        Display rootDisplay = displays.getFirst();
        for (Block partBlock : blocks) partBlock.setType(Material.AIR, false);
        for (Block partBlock : blocks) partBlock.setType(Material.AIR, true);

        if (remainingChest != null && remainingChestData != null) {
            normalizeRemainingChest(remainingChest, remainingChestData);
        }

        grab(player, rootDisplay, gravityGun);
        if (playerEntityMap.get(player) == rootDisplay) {
            HeldBlockGroup group = new HeldBlockGroup(parts, displays, displayParts,
                    player.getLocation().getYaw(), bedVisualOffset(parts, bedGroup));
            heldBlockGroups.put(player, group);
        } else {
            displays.forEach(Entity::remove);
            for (int i = 0; i < blocks.size(); i++) {
                blocks.get(i).setBlockData(Bukkit.createBlockData(parts.get(i).blockData), true);
                restoreInventory(blocks.get(i), parts.get(i).inventoryData);
                restoreExtraData(blocks.get(i), parts.get(i).extraData);
            }
        }
    }

    private Vector bedVisualOffset(List<BlockPart> parts, boolean bedGroup) {
        if (!bedGroup || parts.isEmpty()) return new Vector();
        BlockData data = Bukkit.createBlockData(parts.get(0).blockData);
        if (!(data instanceof Bed bed)) return new Vector();
        BlockFace head = bed.getFacing();
        double half = bed.getPart() == Bed.Part.FOOT ? 0.5 : -0.5;
        return new Vector(head.getModX() * half, 0.0, head.getModZ() * half);
    }

    private void normalizeRemainingChest(Block remaining, Chest singleData) {
        String inventoryData = serializeInventory(remaining);
        remaining.setBlockData(singleData, false);
        restoreInventory(remaining, inventoryData);
        remaining.getState().update(true, false);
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

    private boolean changesWhenRotated(Material material) {
        BlockData data = Bukkit.createBlockData(material);
        String original = data.getAsString();
        data.rotate(StructureRotation.CLOCKWISE_90);
        return !original.equals(data.getAsString());
    }

    private Display spawnBlockDisplay(Location location, BlockPart part, BlockData data) {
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

        display.setInterpolationDelay(0);
        display.setInterpolationDuration(0);
        applyDisplayTransform(display, part, data, itemDisplayBaseRotation(part, data));
        setHeldBlockData(display, part);
        return display;
    }

    private boolean usesItemDisplay(BlockState state, BlockData data) {
        // These blocks either have an empty block model or a block-entity-only
        // renderer, so the item form is the only way to show a complete model.
        // Beds and chests additionally use special item renderers.
        // Bell is kept on the item form because its block model only contains
        // the support; the body is rendered by BellRenderer exclusively.
        return data instanceof Bed
                || state instanceof org.bukkit.block.Chest
                || state instanceof EnderChest
                || state instanceof Sign
                || state instanceof Banner
                || state instanceof Skull
                || state instanceof ShulkerBox
                || state instanceof DecoratedPot
                || state instanceof Conduit
                || state instanceof CopperGolemStatue
                || state instanceof Bell;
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

    private String serializeInventory(Block block) {
        BlockState state = block.getState();
        if (!(state instanceof TileStateInventoryHolder inventoryHolder)) return null;

        YamlConfiguration config = new YamlConfiguration();
        config.set("inventory", Arrays.asList(inventoryHolder.getSnapshotInventory().getContents()));
        return config.saveToString();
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

    private String serializeExtraData(BlockState state) {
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
            if (state instanceof Nameable nameable && nameable.customName() != null) {
                yaml.set("customName", GsonComponentSerializer.gson().serialize(nameable.customName()));
            }

            ItemStack displayItem = createDisplayItem(state);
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

    private void restoreExtraData(Block block, String extraData) {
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
                            debug("Skipping unknown banner pattern " + entry);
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
                            debug("Skipping invalid skull profile id " + id);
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
                            debug("Skipping unknown pot sherd " + entry);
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
                            debug("Skipping unknown spawner type " + typeName);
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
                if (state instanceof Nameable nameable && yaml.contains("customName")) {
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
                debug("Skipping invalid sign line at " + path + "." + index);
            }
        }
        if (yaml.contains(path + ".glowing")) side.setGlowingText(yaml.getBoolean(path + ".glowing"));
        if (yaml.contains(path + ".color")) {
            try {
                side.setColor(DyeColor.valueOf(yaml.getString(path + ".color", "BLACK")));
            } catch (IllegalArgumentException exception) {
                debug("Skipping invalid sign color at " + path);
            }
        }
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

    private BlockData orientBlockData(BlockPart part, int steps) {
        BlockData data = Bukkit.createBlockData(part.blockData);
        data.rotate(structureRotation(steps));
        return data;
    }

    private int heldRotationSteps(HeldBlockGroup group, Player player) {
        return rotationSteps(group.initialPlayerYaw, player.getLocation().getYaw());
    }

    private void updateHeldBlockGroup(Player player, Location rootLocation) {
        HeldBlockGroup group = heldBlockGroups.get(player);
        if (group == null) return;

        float delta = yawDelta(group.initialPlayerYaw, player.getLocation().getYaw());
        Vector visualOffset = rotateVectorY(group.rootVisualOffset, -delta);
        for (int index = 0; index < group.displays.size(); index++) {
            BlockPart part = group.parts.get(group.displayParts.get(index));
            Display display = group.displays.get(index);
            BlockData data = Bukkit.createBlockData(part.blockData);

            float angle = itemDisplayBaseRotation(part, data) - delta;
            applyDisplayTransform(display, part, data, angle);

            Vector offset = rotateVectorY(new Vector(part.x, part.y, part.z), -delta).add(visualOffset);
            Location displayLocation = rootLocation.clone().add(offset);
            displayLocation.setYaw(0.0F);
            displayLocation.setPitch(0.0F);
            display.teleport(displayLocation);
        }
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

    private void launch(Player player) {
        Entity e = release(player, false);
        if (e != null) {
            Vector velocity = player.getEyeLocation().getDirection().multiply(launch_power).add(e.getVelocity());
            e.setVelocity(velocity);
            applyFallingGroupVelocity(e, velocity);
            trackFallingGroupImpacts(e);
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1f, 0.5f);
            spawnEntityEffect(e, Particle.CRIT, 16, 0.2, 0.15);
        }
    }
    private void launch(Player player, Entity entity) {
        if (entity != null) {
            entity.setVelocity(player.getEyeLocation().getDirection().multiply(launch_power));
            applyFallingGroupVelocity(entity, entity.getVelocity());
            trackFallingGroupImpacts(entity);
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
        if (displayCapture == null) {
            entity.setGravity(originalGravity.getOrDefault(entity.getUniqueId(), true));
        }
        if (entity instanceof LivingEntity le) le.setCollidable(originalCollectable.getOrDefault(le.getUniqueId(), true));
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
            int steps = heldBlockGroup == null ? 0 : heldRotationSteps(heldBlockGroup, player);
            Vector releaseOffset = heldBlockGroup == null
                    ? new Vector()
                    : rotateVectorY(heldBlockGroup.rootVisualOffset,
                    -yawDelta(heldBlockGroup.initialPlayerYaw, player.getLocation().getYaw()));
            Location anchorLocation = entity.getLocation().clone().subtract(releaseOffset);
            List<BlockPart> rotatedParts = new ArrayList<>();
            List<FallingBlock> fallingBlocks = new ArrayList<>();
            UUID groupId = UUID.randomUUID();

            for (BlockPart part : parts) {
                Vector offset = rotatePartOffset(part, steps);
                BlockData data = orientBlockData(part, steps);
                BlockPart rotatedPart = new BlockPart(
                        (int) offset.getX(), (int) offset.getY(), (int) offset.getZ(),
                        data.getAsString(), part.inventoryData, part.extraData, part.itemDisplay
                );
                rotatedParts.add(rotatedPart);

                Location spawnLocation = anchorLocation.clone().add(offset);
                FallingBlock fallingBlock = spawnFallingBlock(spawnLocation, data);
                PersistentDataContainer fallingData = fallingBlock.getPersistentDataContainer();
                fallingData.set(keyIsBlock, PersistentDataType.BOOLEAN, true);
                fallingData.set(keyBlockType, PersistentDataType.STRING, data.getMaterial().name());
                fallingData.set(keyBlockData, PersistentDataType.STRING, data.getAsString());
                fallingData.set(keyUseItemDisplay, PersistentDataType.BOOLEAN, part.itemDisplay);
                if (parts.size() > 1) {
                    fallingData.set(keyBlockGroup, PersistentDataType.STRING, groupId.toString());
                    fallingData.set(keyBlockPart, PersistentDataType.INTEGER, fallingBlocks.size());
                }
                if (part.inventoryData != null) {
                    fallingData.set(keyInventoryData, PersistentDataType.STRING, part.inventoryData);
                }
                if (part.extraData != null) {
                    fallingData.set(keyBlockExtraData, PersistentDataType.STRING, part.extraData);
                }
                fallingBlocks.add(fallingBlock);
            }

            if (heldBlockGroup != null) {
                for (int index = 1; index < heldBlockGroup.displays.size(); index++) {
                    heldBlockGroup.displays.get(index).remove();
                }
            }
            entity.remove();
            entity = fallingBlocks.getFirst();
            if (rotatedParts.size() > 1) {
                fallingBlockGroups.put(groupId, new FallingBlockGroup(rotatedParts, fallingBlocks));
            }
        }

        if (displayCapture != null && displayCapture.projectile) {
            Vector direction = player.getEyeLocation().getDirection().normalize();
            entity.setRotation(player.getEyeLocation().getYaw(), player.getEyeLocation().getPitch());
            entity.setVelocity(direction.multiply(Math.max(displayCapture.velocity.length(), launch_power)));
        } else {
            entity.setVelocity(inheritedMomentum);
        }
        applyFallingGroupVelocity(entity, inheritedMomentum);
        trackFallingGroupImpacts(entity);

        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1f, 2f);
        if (showReleaseEffect) {
            spawnEntityEffect(entity, Particle.CLOUD, 10, 0.2, 0.02);
        }
        return entity;
    }

    private FallingBlockGroup getFallingBlockGroup(Entity entity) {
        if (!(entity instanceof FallingBlock)) return null;
        String groupId = entity.getPersistentDataContainer().get(keyBlockGroup, PersistentDataType.STRING);
        if (groupId == null) return null;
        try {
            return fallingBlockGroups.get(UUID.fromString(groupId));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private void applyFallingGroupVelocity(Entity entity, Vector velocity) {
        FallingBlockGroup group = getFallingBlockGroup(entity);
        if (group == null) return;
        for (FallingBlock part : group.entities) {
            if (part.isValid()) part.setVelocity(velocity);
        }
    }

    private void trackFallingGroupImpacts(Entity entity) {
        FallingBlockGroup group = getFallingBlockGroup(entity);
        if (group == null) {
            trackImpact(entity);
            return;
        }
        for (FallingBlock part : group.entities) trackImpact(part);
    }

    private FallingBlock spawnFallingBlock(Location location, BlockData data) {
        FallingBlock fallingBlock = location.getWorld().spawn(location, FallingBlock.class, entity -> {
            entity.setBlockData(data);
            entity.setDropItem(true);
        });

        Material material = data.getMaterial();
        if (dangerousFallingBlock.contains(material)) {
            fallingBlock.setHurtEntities(true);
            if (material.name().contains("ANVIL")) {
                fallingBlock.setDamagePerBlock(2.0f);
                fallingBlock.setMaxDamage(40);
            } else if (material == Material.POINTED_DRIPSTONE) {
                fallingBlock.setDamagePerBlock(3.0f);
                fallingBlock.setMaxDamage(100);
            }
        } else {
            fallingBlock.setHurtEntities(false);
        }
        return fallingBlock;
    }
    public void releaseAll() { new HashSet<>(playerEntityMap.keySet()).forEach(this::release); }

    private boolean isAllowEntityType(EntityType type) {
        if (list_entities_mode == ListMode.DISABLED) return true;
        boolean contains = list_entity_types.contains(type);
        return list_entities_mode == ListMode.WHITELIST ? contains : !contains;
    }

    private boolean isAllowMaterial(Material mat) {
        if (list_blocks_mode == ListMode.DISABLED) return true;
        boolean contains = list_block_types.contains(mat);
        return list_blocks_mode == ListMode.WHITELIST ? contains : !contains;
    }

    @EventHandler
    public void onEntityDamageByEntity(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Player player) {
            if (isGravityGun(player.getInventory().getItemInMainHand())) {
                if (isAllowEntityType(e.getEntity().getType()) && (allow_grab_player || !(e.getEntity() instanceof Player))) {
                    if (this.playerEntityMap.containsKey(player) && e.getEntity().equals(this.playerEntityMap.get(player))) {
                        e.setCancelled(true);
                        launch(player);
                    } else if (!this.playerEntityMap.containsValue(e.getEntity())) {
                        e.setCancelled(true);
                        launch(player, e.getEntity());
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

    @EventHandler void onQuit(PlayerQuitEvent e) { release(e.getPlayer()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        heldMotionSamples.remove(event.getPlayer());
    }

    @EventHandler
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        heldMotionSamples.remove(event.getPlayer());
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

    private boolean restoreBlock(FallingBlock fb, Block block) {
        UUID fallingId = fb.getUniqueId();
        if (!restoredFallingBlocks.add(fallingId)) return true;
        boolean success = false;
        try {
            success = restoreBlockInternal(fb, block);
            return success;
        } finally {
            if (!success) {
                restoredFallingBlocks.remove(fallingId);
            } else {
                scheduler.runTask(plugin, () -> restoredFallingBlocks.remove(fallingId));
            }
        }
    }

    private boolean restoreBlockInternal(FallingBlock fb, Block block) {
        PersistentDataContainer pdc = fb.getPersistentDataContainer();
        String groupId = pdc.get(keyBlockGroup, PersistentDataType.STRING);
        FallingBlockGroup group = null;
        if (groupId != null) {
            try {
                group = fallingBlockGroups.get(UUID.fromString(groupId));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Invalid captured block group identifier on " + fb.getUniqueId());
                return false;
            }
        }
        boolean grouped = group != null;
        if (group == null) {
            String rawData = pdc.get(keyBlockData, PersistentDataType.STRING);
            if (rawData == null) return false;
            group = new FallingBlockGroup(
                    List.of(new BlockPart(0, 0, 0, rawData,
                            pdc.get(keyInventoryData, PersistentDataType.STRING),
                            pdc.get(keyBlockExtraData, PersistentDataType.STRING),
                            pdc.getOrDefault(keyUseItemDisplay, PersistentDataType.BOOLEAN, false))),
                    List.of(fb)
            );
            groupId = null;
        }

        int partIndex = grouped ? pdc.getOrDefault(keyBlockPart, PersistentDataType.INTEGER, 0) : 0;
        if (partIndex < 0 || partIndex >= group.parts.size()) return false;
        BlockPart hitPart = group.parts.get(partIndex);
        int baseX = block.getX() - hitPart.x;
        int baseY = block.getY() - hitPart.y;
        int baseZ = block.getZ() - hitPart.z;
        Block landingBlock = findGroupLandingBlock(group, fb, baseX, baseY, baseZ);
        if (landingBlock == null) return false;

        spawnBlockImpact(fb.getLocation(), block);
        if (groupId != null) {
            fallingBlockGroups.remove(UUID.fromString(groupId));
        }

        for (int index = 0; index < group.entities.size(); index++) {
            FallingBlock fallingBlock = group.entities.get(index);
            trackedImpactLocations.remove(fallingBlock.getUniqueId());
            fallingBlock.remove();
            BlockPart part = group.parts.get(index);
            Block target = landingBlock.getRelative(part.x, part.y, part.z);
            target.setBlockData(Bukkit.createBlockData(part.blockData), false);
        }

        for (int index = 0; index < group.parts.size(); index++) {
            BlockPart part = group.parts.get(index);
            Block target = landingBlock.getRelative(part.x, part.y, part.z);
            restoreInventory(target, part.inventoryData);
            restoreExtraData(target, part.extraData);
        }
        for (BlockPart part : group.parts) {
            landingBlock.getRelative(part.x, part.y, part.z).getState().update(true, true);
        }
        return true;
    }

    private Block findGroupLandingBlock(FallingBlockGroup group, FallingBlock entity, int baseX, int baseY, int baseZ) {
        Block best = null;
        double bestScore = Double.MAX_VALUE;
        for (int y = baseY + 2; y >= baseY - 5; y--) {
            for (int x = baseX - 1; x <= baseX + 1; x++) {
                for (int z = baseZ - 1; z <= baseZ + 1; z++) {
                    if (!groupFitsAt(group, entity.getWorld(), x, y, z)) continue;

                    Location candidate = new Location(entity.getWorld(), x + 0.5, y + 0.5, z + 0.5);
                    double score = candidate.distanceSquared(entity.getLocation());
                    if (y > baseY) score += 4.0;
                    if (score < bestScore) {
                        best = entity.getWorld().getBlockAt(x, y, z);
                        bestScore = score;
                    }
                }
            }
        }
        return best;
    }

    private boolean groupFitsAt(FallingBlockGroup group, World world, int baseX, int baseY, int baseZ) {
        for (BlockPart part : group.parts) {
            int x = baseX + part.x;
            int y = baseY + part.y;
            int z = baseZ + part.z;
            if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;

            Block target = world.getBlockAt(x, y, z);
            if (!target.getType().isAir() && !target.isReplaceable()) return false;

            BlockData data = Bukkit.createBlockData(part.blockData);
            if (data instanceof Bisected bisected && bisected.getHalf() == Bisected.Half.TOP) continue;
            if (!target.getRelative(0, -1, 0).getType().isSolid()) return false;
        }
        return true;
    }

    private void restoreInventory(Block block, String inventoryData) {
        if (inventoryData == null) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            BlockState state = block.getState();
            if (!(state instanceof TileStateInventoryHolder inventoryHolder)) return;
            try {
                YamlConfiguration config = new YamlConfiguration();
                config.loadFromString(inventoryData);
                List<?> contents = config.getList("inventory");
                if (contents != null) {
                    inventoryHolder.getSnapshotInventory().setContents(contents.toArray(new ItemStack[0]));
                    state.update(true, false);
                }
            } catch (Exception e) {
                plugin.getLogger().warning("Unable to restore a captured block inventory: " + e.getMessage());
            }
        });
    }

    public boolean onEntityCropOrChangeBlockItem(Entity entity, Block block) {
        if (entity instanceof FallingBlock fallingBlock) {
            if (!fallingBlock.getPersistentDataContainer().has(keyIsBlock, PersistentDataType.BOOLEAN)) return false;

            if (ignoreChangeFallingBlock.contains(fallingBlock.getBlockData().getMaterial())) {
                return false;
            }

            return restoreBlock(fallingBlock, block);
        } else {
            return false;
        }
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
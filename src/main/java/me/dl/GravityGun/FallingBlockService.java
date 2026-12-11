package me.dl.GravityGun;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Chest;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

final class FallingBlockService {
    private static final Set<Material> DANGEROUS_BLOCKS = Set.of(
            Material.ANVIL, Material.CHIPPED_ANVIL, Material.DAMAGED_ANVIL, Material.POINTED_DRIPSTONE);
    private static final Set<Material> IGNORE_CHANGE_BLOCKS = Set.of(
            Material.SAND, Material.RED_SAND, Material.GRAVEL, Material.ANVIL,
            Material.CHIPPED_ANVIL, Material.DAMAGED_ANVIL, Material.POINTED_DRIPSTONE);

    private final GravityGun plugin;
    private final BlockStateService blockStateService;
    private final NamespacedKey keyIsBlock;
    private final NamespacedKey keyBlockType;
    private final NamespacedKey keyBlockData;
    private final NamespacedKey keyInventoryData;
    private final NamespacedKey keyBlockExtraData;
    private final NamespacedKey keyUseItemDisplay;
    private final NamespacedKey keyBlockGroup;
    private final NamespacedKey keyBlockPart;
    private final FallingVisualFactory visualFactory;
    private final Consumer<Entity> impactTracker;
    private final Consumer<UUID> impactCleanup;
    private final BiConsumer<Location, Block> impactSpawner;
    private final Map<UUID, FallingBlockGroup> groups = new HashMap<>();
    private final Map<UUID, ItemDisplay> visuals = new HashMap<>();
    private final Map<UUID, FallingBlock> visualOwners = new HashMap<>();
    private final Map<UUID, Vector> visualOffsets = new HashMap<>();
    private final Map<UUID, FallingBlock> hiddenFallingBlocks = new HashMap<>();
    private final Set<UUID> restoredBlocks = ConcurrentHashMap.newKeySet();
    private final BukkitScheduler scheduler = Bukkit.getScheduler();

    FallingBlockService(GravityGun plugin, BlockStateService blockStateService,
                        FallingVisualFactory visualFactory, Consumer<Entity> impactTracker,
                        Consumer<UUID> impactCleanup, BiConsumer<Location, Block> impactSpawner) {
        this.plugin = plugin;
        this.blockStateService = blockStateService;
        this.visualFactory = visualFactory;
        this.impactTracker = impactTracker;
        this.impactCleanup = impactCleanup;
        this.impactSpawner = impactSpawner;
        this.keyIsBlock = new NamespacedKey(plugin, "isBlock");
        this.keyBlockType = new NamespacedKey(plugin, "blockType");
        this.keyBlockData = new NamespacedKey(plugin, "blockData");
        this.keyInventoryData = new NamespacedKey(plugin, "inventoryData");
        this.keyBlockExtraData = new NamespacedKey(plugin, "blockExtraData");
        this.keyUseItemDisplay = new NamespacedKey(plugin, "useItemDisplay");
        this.keyBlockGroup = new NamespacedKey(plugin, "blockGroup");
        this.keyBlockPart = new NamespacedKey(plugin, "blockPart");
    }

    FallingBlock spawn(Location location, BlockPart part, BlockData data, ItemStack displayItem,
                       UUID groupId, int partIndex, boolean deferVisual) {
        boolean hasVisual = displayItem != null && !displayItem.getType().isAir();
        FallingBlock fallingBlock = location.getWorld().spawn(location, FallingBlock.class, entity -> {
            entity.setBlockData(data);
            entity.setDropItem(true);
            entity.setVisibleByDefault(!hasVisual);
        });
        if (hasVisual) {
            hiddenFallingBlocks.put(fallingBlock.getUniqueId(), fallingBlock);
            if (!deferVisual) spawnVisual(fallingBlock, part, data, displayItem, new Vector());
        }

        PersistentDataContainer pdc = fallingBlock.getPersistentDataContainer();
        pdc.set(keyIsBlock, PersistentDataType.BOOLEAN, true);
        pdc.set(keyBlockType, PersistentDataType.STRING, data.getMaterial().name());
        pdc.set(keyBlockData, PersistentDataType.STRING, data.getAsString());
        pdc.set(keyUseItemDisplay, PersistentDataType.BOOLEAN, part.itemDisplay);
        if (groupId != null) {
            pdc.set(keyBlockGroup, PersistentDataType.STRING, groupId.toString());
            pdc.set(keyBlockPart, PersistentDataType.INTEGER, partIndex);
        }
        if (part.inventoryData != null) pdc.set(keyInventoryData, PersistentDataType.STRING, part.inventoryData);
        if (part.extraData != null) pdc.set(keyBlockExtraData, PersistentDataType.STRING, part.extraData);

        Material material = data.getMaterial();
        if (DANGEROUS_BLOCKS.contains(material)) {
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

    void spawnGroupVisual(FallingBlock owner, BlockPart part, BlockData data,
                          ItemStack displayItem, Vector offset) {
        if (displayItem == null || displayItem.getType().isAir()) return;
        if (!hiddenFallingBlocks.containsKey(owner.getUniqueId())) {
            owner.setVisibleByDefault(false);
            hiddenFallingBlocks.put(owner.getUniqueId(), owner);
        }
        spawnVisual(owner, part, data, displayItem, offset);
    }

    private void spawnVisual(FallingBlock fallingBlock, BlockPart part, BlockData data,
                             ItemStack displayItem, Vector offset) {
        ItemDisplay display = visualFactory.create(fallingBlock, part, data, displayItem, offset);
        visuals.put(fallingBlock.getUniqueId(), display);
        visualOwners.put(display.getUniqueId(), fallingBlock);
        if (offset.lengthSquared() > 0) visualOffsets.put(fallingBlock.getUniqueId(), offset.clone());
    }

    void registerGroup(UUID id, List<BlockPart> parts, List<FallingBlock> entities) {
        groups.put(id, new FallingBlockGroup(parts, entities));
    }

    boolean mergeChest(BlockPart carriedPart, Block existingBlock, Block targetBlock, BlockFace side) {
        if (!targetBlock.getWorld().isChunkLoaded(targetBlock.getX() >> 4, targetBlock.getZ() >> 4)) return false;
        BlockData carriedData = Bukkit.createBlockData(carriedPart.blockData);
        BlockData existingData = existingBlock.getBlockData();
        if (!(carriedData instanceof Chest carriedChest)
                || !(existingData instanceof Chest existingChest)
                || carriedChest.getType() != Chest.Type.SINGLE
                || existingChest.getType() != Chest.Type.SINGLE
                || carriedData.getMaterial() != existingData.getMaterial()
                || !existingBlock.getRelative(side).equals(targetBlock)
                || !targetBlock.getType().isAir()
                || !targetBlock.getRelative(BlockFace.DOWN).getType().isSolid()
                || !existingBlock.getRelative(BlockFace.DOWN).getType().isSolid()) {
            return false;
        }

        BlockData originalExistingData = existingData.clone();
        BlockData pairedExistingData = existingData.clone();
        BlockData pairedCarriedData = carriedData.clone();
        Chest existingPair = (Chest) pairedExistingData;
        Chest carriedPair = (Chest) pairedCarriedData;
        boolean carriedOnRight = side == rotateHorizontal(existingChest.getFacing(), 1);
        Chest.Type expectedExistingType = carriedOnRight ? Chest.Type.LEFT : Chest.Type.RIGHT;
        Chest.Type expectedCarriedType = carriedOnRight ? Chest.Type.RIGHT : Chest.Type.LEFT;
        existingPair.setType(expectedExistingType);
        carriedPair.setFacing(existingChest.getFacing());
        carriedPair.setType(expectedCarriedType);

        try {
            existingBlock.setBlockData(pairedExistingData, false);
            targetBlock.setBlockData(pairedCarriedData, false);

            if (!(existingBlock.getBlockData() instanceof Chest actualExisting)
                    || actualExisting.getType() != expectedExistingType
                    || !(targetBlock.getBlockData() instanceof Chest actualCarried)
                    || actualCarried.getType() != expectedCarriedType
                    || actualExisting.getFacing() != actualCarried.getFacing()) {
                rollbackChestMerge(existingBlock, targetBlock, originalExistingData);
                return false;
            }

            if (!blockStateService.restoreInventoryImmediately(targetBlock, carriedPart.inventoryData)) {
                rollbackChestMerge(existingBlock, targetBlock, originalExistingData);
                return false;
            }
            blockStateService.restoreExtraData(targetBlock, carriedPart.extraData);
            BlockPhysicsUpdates.updateNeighbors(plugin, List.of(existingBlock, targetBlock));
            return true;
        } catch (RuntimeException exception) {
            rollbackChestMerge(existingBlock, targetBlock, originalExistingData);
            plugin.getLogger().warning("Unable to merge carried chest at " + targetBlock.getLocation()
                    + ": " + exception.getMessage());
            return false;
        }
    }

    boolean placeAttachedParts(List<BlockPart> parts, Block anchorBlock, Block targetBlock,
                               BlockFace face, BlockPart contactPart) {
        if (parts.isEmpty() || !anchorBlock.getWorld().equals(targetBlock.getWorld())
                || !targetBlock.getType().isSolid()
                || !targetBlock.getWorld().isChunkLoaded(targetBlock.getX() >> 4, targetBlock.getZ() >> 4)
                || !anchorBlock.getRelative(contactPart.x, contactPart.y, contactPart.z)
                .equals(targetBlock.getRelative(face))) return false;

        List<Block> destinations = new java.util.ArrayList<>(parts.size());
        Set<Block> uniqueDestinations = new java.util.HashSet<>();
        for (BlockPart part : parts) {
            Block destination = anchorBlock.getRelative(part.x, part.y, part.z);
            if (!destination.getWorld().isChunkLoaded(destination.getX() >> 4, destination.getZ() >> 4)
                    || !destination.getType().isAir()
                    || !uniqueDestinations.add(destination)) return false;
            destinations.add(destination);
        }

        try {
            for (int index = 0; index < parts.size(); index++) {
                destinations.get(index).setBlockData(Bukkit.createBlockData(parts.get(index).blockData), false);
            }
            for (int index = 0; index < parts.size(); index++) {
                BlockPart part = parts.get(index);
                if (!blockStateService.restoreInventoryImmediately(destinations.get(index), part.inventoryData)) {
                    clearAttachedParts(destinations);
                    return false;
                }
            }
            for (int index = 0; index < parts.size(); index++) {
                blockStateService.restoreExtraData(destinations.get(index), parts.get(index).extraData);
            }
            BlockPhysicsUpdates.updateNeighbors(plugin, destinations);
            return true;
        } catch (RuntimeException exception) {
            clearAttachedParts(destinations);
            plugin.getLogger().warning("Unable to attach block group at " + anchorBlock.getLocation()
                    + ": " + exception.getMessage());
            return false;
        }
    }

    private void clearAttachedParts(List<Block> destinations) {
        for (Block destination : destinations) destination.setType(Material.AIR, false);
    }

    private void rollbackChestMerge(Block existingBlock, Block targetBlock, BlockData originalExistingData) {
        targetBlock.setType(Material.AIR, false);
        existingBlock.setBlockData(originalExistingData, false);
    }

    private BlockFace rotateHorizontal(BlockFace face, int steps) {
        BlockFace[] faces = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};
        for (int index = 0; index < faces.length; index++) {
            if (faces[index] == face) return faces[Math.floorMod(index + steps, faces.length)];
        }
        return face;
    }

    FallingBlockGroup group(String id) {
        if (id == null) return null;
        try {
            return groups.get(UUID.fromString(id));
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("Invalid captured block group identifier: " + id);
            return null;
        }
    }

    void removeGroup(String id) {
        if (id == null) return;
        try {
            groups.remove(UUID.fromString(id));
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("Invalid captured block group identifier: " + id);
        }
    }

    void updateVisuals() {
        Iterator<Map.Entry<UUID, ItemDisplay>> iterator = visuals.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, ItemDisplay> entry = iterator.next();
            FallingBlock fallingBlock = Bukkit.getEntity(entry.getKey()) instanceof FallingBlock block ? block : null;
            ItemDisplay display = entry.getValue();
            if (fallingBlock == null || !fallingBlock.isValid()) {
                iterator.remove();
                visualOwners.remove(display.getUniqueId());
                visualOffsets.remove(entry.getKey());
                hiddenFallingBlocks.remove(entry.getKey());
                if (display.isValid()) display.remove();
                continue;
            }
            if (!display.isValid()) {
                iterator.remove();
                visualOwners.remove(display.getUniqueId());
                visualOffsets.remove(entry.getKey());
                hiddenFallingBlocks.remove(entry.getKey());
                fallingBlock.setVisibleByDefault(true);
                continue;
            }
            Location location = fallingBlock.getLocation().add(
                    visualOffsets.getOrDefault(entry.getKey(), new Vector()));
            display.teleport(location);
            display.setRotation(fallingBlock.getYaw(), fallingBlock.getPitch());
        }
    }

    Entity resolveVisual(Entity entity) {
        if (!(entity instanceof ItemDisplay)) return entity;
        FallingBlock fallingBlock = visualOwners.get(entity.getUniqueId());
        return fallingBlock != null && fallingBlock.isValid() ? fallingBlock : entity;
    }

    void removeVisual(FallingBlock fallingBlock) {
        UUID id = fallingBlock.getUniqueId();
        hiddenFallingBlocks.remove(id);
        fallingBlock.setVisibleByDefault(true);
        ItemDisplay display = visuals.remove(id);
        visualOffsets.remove(id);
        if (display == null) return;
        visualOwners.remove(display.getUniqueId());
        if (display.isValid()) display.remove();
    }

    void removeGroupVisuals(FallingBlockGroup group) {
        for (FallingBlock part : group.entities) removeVisual(part);
    }

    void removeGroup(String groupId, FallingBlockGroup group) {
        removeGroupVisuals(group);
        for (FallingBlock part : group.entities) {
            impactCleanup.accept(part.getUniqueId());
            if (part.isValid()) part.remove();
        }
        removeGroup(groupId);
    }

    void applyGroupVelocity(Entity entity, Vector velocity) {
        FallingBlockGroup group = groupFor(entity);
        if (group == null) return;
        for (FallingBlock part : group.entities) {
            if (part.isValid()) part.setVelocity(velocity);
        }
    }

    void trackGroupImpacts(Entity entity) {
        FallingBlockGroup group = groupFor(entity);
        if (group == null) {
            impactTracker.accept(entity);
            return;
        }
        for (FallingBlock part : group.entities) impactTracker.accept(part);
    }

    private FallingBlockGroup groupFor(Entity entity) {
        if (!(entity instanceof FallingBlock)) return null;
        return group(entity.getPersistentDataContainer().get(keyBlockGroup, PersistentDataType.STRING));
    }

    boolean handleChangeBlock(Entity entity, Block block) {
        if (!(entity instanceof FallingBlock fallingBlock)) return false;
        PersistentDataContainer pdc = fallingBlock.getPersistentDataContainer();
        if (!pdc.has(keyIsBlock, PersistentDataType.BOOLEAN)
                || !Boolean.TRUE.equals(pdc.get(keyIsBlock, PersistentDataType.BOOLEAN))) return false;
        if (IGNORE_CHANGE_BLOCKS.contains(fallingBlock.getBlockData().getMaterial())) return false;
        return restoreBlock(fallingBlock, block);
    }

    private boolean restoreBlock(FallingBlock fallingBlock, Block block) {
        UUID id = fallingBlock.getUniqueId();
        if (!restoredBlocks.add(id)) return true;
        boolean success = false;
        try {
            success = restoreBlockInternal(fallingBlock, block);
            return success;
        } finally {
            if (!success) {
                restoredBlocks.remove(id);
            } else {
                scheduler.runTask(plugin, () -> restoredBlocks.remove(id));
            }
        }
    }

    private boolean restoreBlockInternal(FallingBlock fallingBlock, Block block) {
        PersistentDataContainer pdc = fallingBlock.getPersistentDataContainer();
        String groupId = pdc.get(keyBlockGroup, PersistentDataType.STRING);
        FallingBlockGroup group = group(groupId);
        boolean grouped = group != null;
        if (group == null) {
            String rawData = pdc.get(keyBlockData, PersistentDataType.STRING);
            if (rawData == null) return false;
            group = new FallingBlockGroup(
                    List.of(new BlockPart(0, 0, 0, rawData,
                            pdc.get(keyInventoryData, PersistentDataType.STRING),
                            pdc.get(keyBlockExtraData, PersistentDataType.STRING),
                            pdc.getOrDefault(keyUseItemDisplay, PersistentDataType.BOOLEAN, false))),
                    List.of(fallingBlock));
            groupId = null;
        }

        int partIndex = grouped ? pdc.getOrDefault(keyBlockPart, PersistentDataType.INTEGER, 0) : 0;
        if (partIndex < 0 || partIndex >= group.parts.size()) return false;
        BlockPart hitPart = group.parts.get(partIndex);
        int baseX = block.getX() - hitPart.x;
        int baseY = block.getY() - hitPart.y;
        int baseZ = block.getZ() - hitPart.z;
        Block landingBlock = findGroupLandingBlock(group, fallingBlock, baseX, baseY, baseZ);
        if (landingBlock == null) return false;

        impactSpawner.accept(fallingBlock.getLocation(), block);
        if (groupId != null) removeGroup(groupId);

        for (int index = 0; index < group.entities.size(); index++) {
            FallingBlock partEntity = group.entities.get(index);
            impactCleanup.accept(partEntity.getUniqueId());
            removeVisual(partEntity);
            partEntity.remove();
            BlockPart part = group.parts.get(index);
            Block target = landingBlock.getRelative(part.x, part.y, part.z);
            target.setBlockData(Bukkit.createBlockData(part.blockData), false);
        }

        for (BlockPart part : group.parts) {
            Block target = landingBlock.getRelative(part.x, part.y, part.z);
            blockStateService.restoreInventory(target, part.inventoryData);
            blockStateService.restoreExtraData(target, part.extraData);
        }
        List<Block> placedBlocks = group.parts.stream()
                .map(part -> landingBlock.getRelative(part.x, part.y, part.z))
                .toList();
        BlockPhysicsUpdates.updateNeighbors(plugin, placedBlocks);
        return true;
    }

    private Block findGroupLandingBlock(FallingBlockGroup group, FallingBlock entity,
                                        int baseX, int baseY, int baseZ) {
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

    void releaseAll() {
        for (FallingBlock fallingBlock : hiddenFallingBlocks.values()) {
            if (fallingBlock.isValid()) fallingBlock.setVisibleByDefault(true);
        }
        for (ItemDisplay display : visuals.values()) {
            if (display.isValid()) display.remove();
        }
        visuals.clear();
        visualOwners.clear();
        visualOffsets.clear();
        hiddenFallingBlocks.clear();
        groups.clear();
    }

    @FunctionalInterface
    interface FallingVisualFactory {
        ItemDisplay create(FallingBlock fallingBlock, BlockPart part, BlockData data,
                           ItemStack displayItem, Vector offset);
    }
}

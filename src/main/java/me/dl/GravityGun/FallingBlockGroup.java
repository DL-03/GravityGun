package me.dl.GravityGun;

import org.bukkit.entity.FallingBlock;

import java.util.List;

final class FallingBlockGroup {
    final List<BlockPart> parts;
    final List<FallingBlock> entities;

    FallingBlockGroup(List<BlockPart> parts, List<FallingBlock> entities) {
        this.parts = List.copyOf(parts);
        this.entities = List.copyOf(entities);
    }
}

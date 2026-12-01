package me.dl.GravityGun;

final class BlockPart {
    final int x;
    final int y;
    final int z;
    final String blockData;
    final String inventoryData;
    final String extraData;
    final boolean itemDisplay;

    BlockPart(int x, int y, int z, String blockData, String inventoryData,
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

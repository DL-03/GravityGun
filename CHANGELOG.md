# Changelog

## [0.4.1] - 2026-12-01

### Fixed
- Prevented captured block inventories from being dropped and then restored with the same contents.
- Preserved both halves' inventories when splitting a double chest.
- Kept held objects with the player when changing dimensions.
- Displayed blocks with empty falling-block models (such as chests) while preserving their normal falling physics.
- Displayed a falling bed as one complete bed model instead of separate displays for each half.
- Prevented an exception when quickly re-grabbing a newly spawned projectile with zero lived ticks.
- Rendered held and falling bells with their block model instead of the flat item icon.
- Added a configurable teleport interpolation duration for objects held as displays.

### Changed
- Restore captured inventory data immediately when a block is placed, and roll it back if capture cannot safely proceed.
- Cleaned up temporary player and entity state when releasing a held entity or when a player disconnects.
- Smoothed synchronized held and falling display movement with short teleport interpolation.
- Added `/gg debug place_all_falling_visual_blocks` to create a platform of likely problematic block-entity visuals.
- Extracted block-state serialization/restoration and falling-block lifecycle handling from `Manager` into focused services.

### Performance
- Avoided creating a temporary `Location` for held-object distance calculations in the per-tick update.

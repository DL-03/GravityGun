# Changelog

## [0.5.0] - 2026-12-02

### Added
- Added console settings commands: `/gg config <key> [value]` (including `language`) and `/gg edit <player> <key> [value]` for an online player holding a Gravity Gun.
- Added `/gg edit` for per-gun settings and `/gg config` for global settings through native Paper Dialogs, with category menus, category-scoped save/reset behavior, hover hints, and a dedicated permission for global configuration: `gravity-gun.config`.
- Added localized Dialogs, help, lore, debug messages, and action-bar status for hold duration and grab cooldown.
- Added permission-gated per-gun configuration for safe mechanics and elevated entity/block limits.
- Added configurable Shift-look rotation for held blocks and groups, with Camera Lock (default), Free Look, and Disabled modes, per-gun sensitivity and gizmo overrides, and configurable camera correction frequency.
- Added a temporary RGB axis guide built from colored Display segments; it replaced particle rings and uses correctly sized segments that meet the ring circumference without overlap.
- Added independent block attachment and chest joining toggles in `/gg config`.
- Added red/green chest merge previews and immediate double-chest merging when a compatible held chest is released beside another chest.
- Added JUnit coverage for version/tag parsing, update reporting, language selection/fallback, and bundled language-pack loading.

### Changed
- Bumped the plugin version to 0.5.0.
- Changed per-gun settings to fall back to `config.yml` values and be validated and clamped before use.
- Updated Dialog input identifiers to use Paper's accepted input-name format and corrected yaw-snapped release orientation so directional block data and multi-block offsets use the same rotation direction.
- Changed chest merge previews to thin side-face outlines with close alignment required for a green target, and allowed nearby compatible merge targets.
- Changed update checking to fall back to the highest GitHub version tag when the repository has no published releases.

### Fixed
- Calculated quaternion and vector dot products directly to avoid JOML method-linkage errors on compatible Paper-derived servers during block rotation and release.
- Preserved each half's items when splitting double chests by mutating the live per-block chest inventory directly instead of updating a stale block-state snapshot.
- Set both chest half types explicitly during a merge instead of relying on automatic neighbor pairing.
- Triggered Paper neighbor, block-shape, and redstone-output updates after block pickup and completed placement.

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

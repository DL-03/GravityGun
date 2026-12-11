# Gravity Gun

GravityGun targets Paper 1.21.11 and uses Paper's native command and Dialog APIs. Clean Bukkit and Spigot are not supported.

A Minecraft plugin that recreates the Gravity Gun tool from Half-Life 2. The right mouse button can be used to pick up a creature or block, or to drop it. The left mouse button can be used to push a creature or launch it if the object is captured. 

| Command       | Permission         | Description                                                    |
|---------------|--------------------|----------------------------------------------------------------|
| help          |                    | Show this help                                                 |
| reload        | gravity-gun.reload | Reload the plugin configuration                                |
| give [target] | gravity-gun.give   | Give the gravity gun to yourself or another player             |
| fix [target]  | gravity-gun.fix    | Fix gravity and collision player after unlucky player grabs it |
| edit          | gravity-gun.edit | Open the settings Dialog for the gravity gun in the main hand |
| config        | gravity-gun.config | Open the global configuration Dialog and apply valid changes immediately |
| debug place_all_rotation_blocks | gravity-gun.debug | Place samples of block types whose BlockData changes under a 90° rotation |
| debug place_all_falling_visual_blocks | gravity-gun.debug | Place likely block-entity/rendered blocks for checking falling visuals |

### Permissions

| Permission | Default | Purpose |
|---|---|---|
| `gravity-gun.edit` | Everyone | Open `/gg edit` and edit the safe per-gun settings |
| `gravity-gun.edit.limits.entities` | No one | Edit per-gun entity allow-grab and entity list limits |
| `gravity-gun.edit.limits.blocks` | No one | Edit per-gun block allow-grab and block list limits |
| `gravity-gun.config` | OP | Open or edit global configuration through `/gg config` |
| `gravity-gun.reload` | OP | Reload configuration and language resources |
| `gravity-gun.give` | OP | Give a Gravity Gun to a player |
| `gravity-gun.fix` | OP | Restore a player's gravity and collision state |
| `gravity-gun.debug` | OP | Run Gravity Gun placement debug commands |
| `gravity-gun.admin` | OP | Receive update notifications in chat |

`/gg help` and basic help output do not require a permission.

### Console settings

The Paper command also supports text-based configuration from console. A key without a value prints the current value; add a value to change it:

- `/gg config <key>` reads a global setting; `/gg config <key> <value>` changes it, including `/gg config language ru_ru`.
- `/gg edit <player> <key>` reads an effective per-gun setting; `/gg edit <player> <key> <value>` changes it. The target must be online and holding a Gravity Gun.

## Native settings Dialogs

The gravity gun's item lore displays its effective grab, pull, hold, launch, momentum, rotation, effects, and entity/block limit settings, plus a `/gg edit` hint. Both `/gg edit` and `/gg config` open a category menu for grab/pull, hold/display, launch/momentum, limits, and effects; `/gg config` also has a system category for language and debug logging. Saving or resetting a category leaves all other categories unchanged. The `/gg edit` menu also has an option to reset every per-gun override. Values not overridden on that item continue to use `config.yml` defaults. Player-safe mechanics are available to users with `gravity-gun.edit`; entity and block limit controls require `gravity-gun.edit.limits.entities` and `gravity-gun.edit.limits.blocks` respectively. When block rotation is active, hold Shift and move the camera to rotate a held block or block group. Free Look shows the intended final orientation relative to the original view, then restores the camera when Shift is released. The default Camera Lock mode holds the camera at its starting view; its correction interval is configurable, though correction every tick can still feel jittery. A temporary RGB Display-entity axis guide is shown to nearby players during rotation by default and can be disabled globally or per gun.

`/gg config` requires `gravity-gun.config`. It opens the server configuration in a native Dialog, validates submitted values, saves `config.yml`, and applies the configuration immediately. `/gg reload` remains available for a full reload.

The action bar shows the remaining hold time while holding an object when `mechanics.hold.max-time` is greater than `0`; otherwise, it shows the active grab cooldown. Hold time takes priority if both statuses could apply. Dialog labels, gun lore, command help, debug messages, and action-bar text use the bundled `en_us`, `en_gb`, `ru_ru`, and `uk_ua` language packs.

Hover over a dialog setting to see its valid range and step, available choices, default value, and (for per-gun settings) the current global value. Default choices are marked directly in selectors.

While carrying a single chest, nearby compatible single chests show red outlines at their two available connection sides. Bring the held chest into one outlined position to turn that side green, then release to snap it into place as a double chest. Normal, trapped, and copper chests combine only with the same material; Ender Chests are excluded. Both inventories are preserved.

## Configuration

All settings live in `config.yml`. Missing options are added from the bundled defaults while the user's file keeps all existing values; the file is updated on startup and on `/gg reload`.

- `version` - config file format version.
- `debug` - enables extra logging about held block displays and restored block entities.
- `language` - language code for plugin messages and tooltips (`en_us`, `en_gb`, `ru_ru`, `uk_ua`).
- `item.gravity-gun.name` - custom name of the gravity gun item; an empty value falls back to the default name from the language file.

Mechanics:

- `mechanics.grab.range` - maximum distance to grab a block or entity.
- `mechanics.grab.cooldown` - minimum delay between two grab attempts.
- `mechanics.pull.range` - maximum distance for pull.
- `mechanics.pull.force` - strength of the pull force.
- `mechanics.attachments.blocks.enabled` - snap held blocks and fitting groups to solid block faces.
- `mechanics.attachments.chests.enabled` - allow compatible held chests to merge with nearby single chests.
- `mechanics.hold.max-time` - maximum time the grabbed object may be held before it is released; `0` disables this limit.
- `mechanics.hold.rotation.mode` - `LOCKED` (default), `FREE_LOOK`, or `DISABLED`; set globally through `/gg config` or overridden per gun in `/gg edit`.
- `mechanics.hold.rotation.sensitivity` - scales camera-to-object rotation from `0.1` to `2.0` in every mode; default `1.0`.
- `mechanics.hold.rotation.camera-lock-interval` - camera correction frequency in ticks for `LOCKED`, from `1` to `5`; default `1`. Larger values allow more camera movement between corrections and do not guarantee jitter-free locking.
- `mechanics.hold.rotation.gizmo.enabled` - temporary red/green/blue Display-entity axis guide visible to nearby players during active Shift rotation; default `true`, configurable globally or per gun.
- `mechanics.hold.display-interpolation-duration` - teleport interpolation duration in ticks for held display objects; `0` disables interpolation (valid range: `0`-`59`, default: `2`).
- `mechanics.hold.display-items.enabled` - holds dropped items as item displays and keeps projectiles on their native entity models.
- `mechanics.hold.distance.min` / `mechanics.hold.distance.max` / `mechanics.hold.distance.step` - minimum, maximum and step of the distance between the held object and the player's eye.
- `mechanics.launch.power` - launch speed that is applied when the held object is launched with the left mouse button or released.
- `mechanics.release.momentum.enabled` - inherits player movement and camera-turn momentum on release and launch.
- `mechanics.release.momentum.multiplier` - strength of the inherited momentum.
- `mechanics.release.momentum.max-speed` - maximum added momentum in blocks per tick.

Effects:

- `effects.enabled` - toggles gravity gun and block-impact particle effects.

Limits:

- `limits.entities.allow-grab` - whether entities can be grabbed at all.
- `limits.entities.allow-grab-players` - whether players can be grabbed.
- `limits.entities.list-mode` - `BLACKLIST`, `WHITELIST` or `DISABLED` for `limits.entities.list`.
- `limits.entities.list` - entity type names to apply the entity grab list to.
- `limits.blocks.allow-grab` - whether blocks can be grabbed at all.
- `limits.blocks.list-mode` - `BLACKLIST`, `WHITELIST` or `DISABLED` for `limits.blocks.list`.
- `limits.blocks.list` - block names to apply the block grab list to.

## Effects and release momentum

The `effects.enabled` option in `config.yml` controls the gravity gun's particle effects, including block-impact particles. Release momentum can be adjusted with `mechanics.release.momentum.multiplier` and `mechanics.release.momentum.max-speed`.

The `mechanics.hold.display-items.enabled` option is enabled by default. Dropped items are held as item displays, while projectiles retain and move their native entity models. Dropped items and arrows cannot be picked up while held or for half a second after release; their original pickup state is then restored. Projectiles are aimed along the player's view and given at least the configured launch speed when released. The left mouse button launches a captured projectile forward; it works even though the held projectile sits under the crosshair, because the arm swing event is used as a fallback. On startup and on reload the plugin fills in configuration options that are missing from the user's config while keeping existing values.

Held block displays follow the player's crosshair and rotate smoothly with the camera; on release, the rotation snaps to the nearest 90° before the blocks are placed. Directional blocks and multi-block structures rotate according to the player's horizontal camera turn since pickup. Doors and beds are carried and placed together. Double chests split when grabbed: the carried half becomes a single chest, and the remaining half on the ground also becomes single while keeping its own inventory intact. A carried chest can later merge with a compatible single chest using red/green outlines drawn on the chest's side face; the outline turns green when the held chest is roughly centered on the face plane. Other held blocks and fitting multi-block groups can attach on all six sides of a solid block, including above or beside it in midair. The green outline appears when the held block is roughly centered on the target face plane and centered across the face (about a quarter block of tolerance); on release it is placed directly rather than spawned as a falling block. Both mechanics can be toggled independently with `mechanics.attachments.blocks.enabled` and `mechanics.attachments.chests.enabled`, or in the Attachments category of `/gg config`; both are enabled by default. Beds are shown by a single display, including while falling, and fences and panes update their connections after placement. Blocks whose falling-block model is empty use a synchronized item display while falling, while the falling block itself continues to handle physics and placement. Synchronized displays use short teleport interpolation to smooth their movement.

The `/gg debug place_all_falling_visual_blocks` command creates a bedrock test platform with likely block-entity-rendered or empty-falling-model blocks, including beds, chests, signs, banners, skulls, shulker boxes, decorated pots, and other common block entities. This is a practical test set rather than an exhaustive guarantee; resource packs and Minecraft client rendering can introduce additional cases.

## Block entities

Block-entity blocks use a `BlockDisplay` whenever the block has a real 3D block model, so furnaces, barrels, beehives, campfires, shelves, vaults, droppers, dispensers, and similar blocks keep their normal block appearance while held. Blocks whose visuals only exist in a block-entity renderer or whose block model is empty are shown with their item model instead: chests (including copper and ender chests), beds, signs and hanging signs, banners, skulls, shulker boxes, decorated pots, conduits, and copper golem statues. Wall signs, wall banners, wall skulls, and wall hanging signs are displayed using their standing item form.

Contents and metadata such as chest inventories, sign text, banner patterns, skull profiles, pot sherds, copper golem poses, and custom names are stored with the held block and restored when it is placed. Details rendered only by a block-entity renderer are not visible while holding a block: shelf and campfire contents, vault animations, and the animated parts of spawners, for example. Bells use their block model while held and falling rather than the flat item icon; their block-entity swing animation is not reproduced.

The gravity gun only intercepts actual left and right clicks. Physical interactions such as walking on a sculk sensor are ignored, so they are neither cancelled nor accompanied by the grab sound. Setting `debug: true` in `config.yml` logs extra details about held block displays and restored block entities.

## For resource packs

For resource packs, there is the option to attach a model and texture to a crossbow via:
```
{
    "model": {
        "type": "select",
        "property": "custom_model_data",
        "fallback": {
            "type": "model",
            "model": "item/crossbow"
        },
        "cases": [
            {
                "when": "gravity-gun",
                "model": {
                    "type": "model",
                    "model": "item/gravity_gun"
                }
            },
            {
                "when": "gravity-gun-blue",
                "model": {
                    "type": "model",
                    "model": "item/gravity_gun_firework"
                }
            }
        ]
    }
}
```

![bStats Servers](https://bstats.org/signatures/bukkit/GravityGun.svg)

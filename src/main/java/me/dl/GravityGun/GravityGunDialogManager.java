package me.dl.GravityGun;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

public class GravityGunDialogManager {
    private final GravityGun plugin;
    private final GravityGunSettings settings;
    private YamlConfiguration bundledDefaults;
    private boolean bundledDefaultsLoaded;

    private enum Category {
        GRAB_PULL,
        HOLD_DISPLAY,
        LAUNCH_MOMENTUM,
        LIMITS,
        EFFECTS,
        ATTACHMENTS,
        SYSTEM
    }

    public GravityGunDialogManager(GravityGun plugin, GravityGunSettings settings) {
        this.plugin = plugin;
        this.settings = settings;
    }

    public void openEdit(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (!GravityGun.manager.isGravityGun(item)) {
            player.sendMessage(message(player, "message.edit.hold-gun",
                    "<gray>[<gold>GG</gold>]</gray> <red>Hold a Gravity Gun in your main hand"));
            return;
        }
        showMenu(player, "dialog.edit.menu.title", "Gravity Gun Settings",
                "dialog.edit.menu.body", "Choose a settings category for this gun.",
                editCategoryButtons(player));
    }

    private List<ActionButton> editCategoryButtons(Player player) {
        List<ActionButton> buttons = new ArrayList<>();
        for (Category category : List.of(Category.GRAB_PULL, Category.HOLD_DISPLAY,
                Category.LAUNCH_MOMENTUM, Category.LIMITS, Category.EFFECTS)) {
            if (category != Category.LIMITS || canEditAnyLimits(player)) {
                buttons.add(categoryButton(player, category, true));
            }
        }
        buttons.add(menuButton(player, "dialog.rotation.menu.open", "Rotation Settings",
                "dialog.rotation.menu.open-tooltip", "Configure held-object rotation",
                submitter -> openEditRotationSettings(submitter)));
        buttons.add(menuButton(player, "dialog.menu.reset-all", "Reset all overrides",
                "dialog.menu.reset-all-tooltip", "Remove every override from this gun",
                this::resetAllEditSettings));
        return buttons;
    }

    private boolean canEditAnyLimits(Player player) {
        return player.hasPermission("gravity-gun.edit.limits.entities")
                || player.hasPermission("gravity-gun.edit.limits.blocks");
    }

    private ActionButton categoryButton(Player player, Category category, boolean perGun) {
        String key = categoryKey(category);
        return menuButton(player, key + ".title", categoryFallback(category),
                key + ".tooltip", categoryTooltipFallback(category),
                submitter -> {
                    if (perGun) openEditSettings(submitter, category);
                    else openConfigSettings(submitter, category);
                });
    }

    private void openEditSettings(Player player, Category category) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (!GravityGun.manager.isGravityGun(item)) {
            player.sendMessage(message(player, "message.edit.hold-gun",
                    "<gray>[<gold>GG</gold>]</gray> <red>Hold a Gravity Gun in your main hand"));
            return;
        }

        GravityGunSettings.Values values = settings.read(item);
        List<DialogInput> inputs = editInputs(player, category, values);
        DialogBase base = DialogBase.builder(message(player, categoryKey(category) + ".title",
                        categoryFallback(category)))
                .externalTitle(message(player, "dialog.edit.external-title", "Gravity Gun"))
                .canCloseWithEscape(true)
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.CLOSE)
                .body(List.of(DialogBody.plainMessage(message(player, "dialog.edit.body",
                        "These settings apply to this gun. Unchanged values use the server defaults."), 420)))
                .inputs(inputs)
                .build();

        ActionButton submit = ActionButton.create(
                message(player, "dialog.edit.save", "Save"),
                message(player, "dialog.edit.save-tooltip", "Save this category to the Gravity Gun"),
                150,
                DialogAction.customClick((response, audience) -> {
                    if (!(audience instanceof Player submitter) || !submitter.isOnline()) return;
                    applyEditSubmit(submitter, category, response);
                }, callbackOptions()));

        ActionButton reset = ActionButton.create(
                message(player, "dialog.category.reset", "Inherit server defaults"),
                message(player, "dialog.category.reset-tooltip", "Remove overrides in this category"),
                180,
                DialogAction.customClick((response, audience) -> {
                    if (!(audience instanceof Player resetter) || !resetter.isOnline()) return;
                    resetEditCategory(resetter, category);
                }, callbackOptions()));
        ActionButton back = menuButton(player, "dialog.menu.back", "Back", null, null,
                this::openEdit);
        player.showDialog(Dialog.create(builder -> builder.empty().base(base)
                .type(DialogType.multiAction(List.of(submit, reset, back), null, 2))));
    }

    public void openConfig(Player player) {
        if (!player.hasPermission("gravity-gun.config")) return;
        showMenu(player, "dialog.config.menu.title", "Gravity Gun Configuration",
                "dialog.config.menu.categories.body", "Choose a configuration category.",
                configCategoryButtons(player));
    }

    private List<ActionButton> configCategoryButtons(Player player) {
        List<ActionButton> buttons = new ArrayList<>();
        for (Category category : List.of(Category.GRAB_PULL, Category.HOLD_DISPLAY,
                Category.LAUNCH_MOMENTUM, Category.LIMITS, Category.EFFECTS,
                Category.ATTACHMENTS, Category.SYSTEM)) {
            buttons.add(categoryButton(player, category, false));
        }
        buttons.add(menuButton(player, "dialog.rotation.menu.open", "Rotation Settings",
                "dialog.rotation.menu.open-tooltip", "Configure held-object rotation",
                submitter -> openConfigRotationSettings(submitter)));
        return buttons;
    }

    private List<DialogInput> editInputs(Player player, Category category, GravityGunSettings.Values values) {
        List<DialogInput> inputs = new ArrayList<>();
        switch (category) {
            case GRAB_PULL -> {
                inputs.add(number(player, "grab_range", "grab-range", "Grab range", 1.0f, 64.0f, values.grabRange(), 0.5f, true));
                inputs.add(number(player, "grab_cooldown", "grab-cooldown", "Grab cooldown (seconds)", 0.0f, 10.0f, values.grabCooldown(), 0.1f, true));
                inputs.add(number(player, "pull_range", "pull-range", "Pull range", 1.0f, 64.0f, values.pullRange(), 0.5f, true));
                inputs.add(number(player, "pull_force", "pull-force", "Pull force", 0.0f, 5.0f, values.pullForce(), 0.1f, true));
            }
            case HOLD_DISPLAY -> {
                inputs.add(number(player, "hold_min", "hold-min", "Minimum hold distance", 0.5f, 32.0f, values.holdMin(), 0.5f, true));
                inputs.add(number(player, "hold_max", "hold-max", "Maximum hold distance", 1.0f, 32.0f, values.holdMax(), 0.5f, true));
                inputs.add(number(player, "hold_step", "hold-step", "Hold distance step", 0.1f, 5.0f, values.holdStep(), 0.1f, true));
                inputs.add(number(player, "hold_max_time", "hold-max-time", "Maximum hold time (seconds)", 0.0f, 3600.0f, values.holdMaxTime(), 1.0f, true));
                inputs.add(number(player, "hold_interpolation", "hold-interpolation", "Display interpolation ticks", 0.0f, 59.0f, values.holdInterpolation(), 1.0f, true));
                inputs.add(booleanInput(player, "display_items", "display-items", "Hold dropped items as displays", values.displayItems(), true));
            }
            case LAUNCH_MOMENTUM -> {
                inputs.add(number(player, "launch_power", "launch-power", "Launch power", 0.0f, 10.0f, values.launchPower(), 0.1f, true));
                inputs.add(booleanInput(player, "momentum_enabled", "momentum-enabled", "Release momentum", values.momentumEnabled(), true));
                inputs.add(number(player, "momentum_multiplier", "momentum-multiplier", "Momentum multiplier", 0.0f, 3.0f, values.momentumMultiplier(), 0.1f, true));
                inputs.add(number(player, "momentum_max_speed", "momentum-max-speed", "Maximum added momentum", 0.0f, 4.0f, values.momentumMaxSpeed(), 0.1f, true));
            }
            case LIMITS -> addEditLimitInputs(player, values, inputs);
            case EFFECTS -> inputs.add(booleanInput(player, "effects", "effects", "Gravity Gun effects", values.effects(), true));
            case ATTACHMENTS -> throw new IllegalArgumentException(
                    "Attachment settings are only available in /gg config");
            case SYSTEM -> throw new IllegalArgumentException("System settings are only available in /gg config");
        }
        return inputs;
    }

    private void addEditLimitInputs(Player player, GravityGunSettings.Values values, List<DialogInput> inputs) {
        if (player.hasPermission("gravity-gun.edit.limits.entities")) {
            inputs.add(booleanInput(player, "allow_entities", "allow-entities", "Allow grabbing entities", values.allowEntities(), true));
            inputs.add(booleanInput(player, "allow_players", "allow-players", "Allow grabbing players", values.allowPlayers(), true));
            inputs.add(listMode(player, "entity_list_mode", "entity-list-mode", "Entity list mode", values.entityListMode().name(), true));
            inputs.add(DialogInput.text("entity_list", fieldLabel(player, "entity-list", "Entity names (comma-separated)", true))
                    .initial(String.join(", ", values.entityTypes().stream().map(Enum::name).toList()))
                    .maxLength(2048).build());
        }
        if (player.hasPermission("gravity-gun.edit.limits.blocks")) {
            inputs.add(booleanInput(player, "allow_blocks", "allow-blocks", "Allow grabbing blocks", values.allowBlocks(), true));
            inputs.add(listMode(player, "block_list_mode", "block-list-mode", "Block list mode", values.blockListMode().name(), true));
            inputs.add(DialogInput.text("block_list", fieldLabel(player, "block-list", "Block names (comma-separated)", true))
                    .initial(String.join(", ", values.blockTypes().stream().map(Enum::name).toList()))
                    .maxLength(4096).build());
        }
    }

    private List<DialogInput> configInputs(Player player, Category category) {
        var config = plugin.getConfig();
        List<DialogInput> inputs = new ArrayList<>();
        switch (category) {
            case GRAB_PULL -> {
                inputs.add(number(player, "grab_range", "grab-range", "Grab range", 1.0f, 64.0f, config.getDouble("mechanics.grab.range", 8.0), 0.5f, false));
                inputs.add(number(player, "grab_cooldown", "grab-cooldown", "Grab cooldown (seconds)", 0.0f, 10.0f, config.getDouble("mechanics.grab.cooldown", 0.3), 0.1f, false));
                inputs.add(number(player, "pull_range", "pull-range", "Pull range", 1.0f, 64.0f, config.getDouble("mechanics.pull.range", 25.0), 0.5f, false));
                inputs.add(number(player, "pull_force", "pull-force", "Pull force", 0.0f, 5.0f, config.getDouble("mechanics.pull.force", 0.6), 0.1f, false));
            }
            case HOLD_DISPLAY -> {
                inputs.add(number(player, "hold_min", "hold-min", "Minimum hold distance", 0.5f, 32.0f, config.getDouble("mechanics.hold.distance.min", 1.0), 0.5f, false));
                inputs.add(number(player, "hold_max", "hold-max", "Maximum hold distance", 1.0f, 32.0f, config.getDouble("mechanics.hold.distance.max", 8.0), 0.5f, false));
                inputs.add(number(player, "hold_step", "hold-step", "Hold distance step", 0.1f, 5.0f, config.getDouble("mechanics.hold.distance.step", 1.0), 0.1f, false));
                inputs.add(number(player, "hold_max_time", "hold-max-time", "Maximum hold time (seconds)", 0.0f, 3600.0f, config.getDouble("mechanics.hold.max-time", 0.0), 1.0f, false));
                inputs.add(number(player, "hold_interpolation", "hold-interpolation", "Display interpolation ticks", 0.0f, 59.0f, config.getInt("mechanics.hold.display-interpolation-duration", 2), 1.0f, false));
                inputs.add(booleanInput(player, "display_items", "display-items", "Hold dropped items as displays",
                        config.getBoolean("mechanics.hold.display-items.enabled", true), false));
            }
            case LAUNCH_MOMENTUM -> {
                inputs.add(number(player, "launch_power", "launch-power", "Launch power", 0.0f, 10.0f, config.getDouble("mechanics.launch.power", 2.0), 0.1f, false));
                inputs.add(booleanInput(player, "momentum_enabled", "momentum-enabled", "Release momentum",
                        config.getBoolean("mechanics.release.momentum.enabled", true), false));
                inputs.add(number(player, "momentum_multiplier", "momentum-multiplier", "Momentum multiplier", 0.0f, 3.0f, config.getDouble("mechanics.release.momentum.multiplier", 1.0), 0.1f, false));
                inputs.add(number(player, "momentum_max_speed", "momentum-max-speed", "Maximum added momentum", 0.0f, 4.0f, config.getDouble("mechanics.release.momentum.max-speed", 1.5), 0.1f, false));
            }
            case LIMITS -> {
                inputs.add(booleanInput(player, "allow_entities", "allow-entities", "Allow grabbing entities",
                        config.getBoolean("limits.entities.allow-grab", true), false));
                inputs.add(booleanInput(player, "allow_players", "allow-players", "Allow grabbing players",
                        config.getBoolean("limits.entities.allow-grab-players", true), false));
                inputs.add(listMode(player, "entity_list_mode", "entity-list-mode", "Entity list mode",
                        config.getString("limits.entities.list-mode", "BLACKLIST"), false));
                inputs.add(DialogInput.text("entity_list", fieldLabel(player, "entity-list", "Entity names (comma-separated)", false))
                        .initial(String.join(", ", config.getStringList("limits.entities.list")))
                        .maxLength(2048).build());
                inputs.add(booleanInput(player, "allow_blocks", "allow-blocks", "Allow grabbing blocks",
                        config.getBoolean("limits.blocks.allow-grab", true), false));
                inputs.add(listMode(player, "block_list_mode", "block-list-mode", "Block list mode",
                        config.getString("limits.blocks.list-mode", "BLACKLIST"), false));
                inputs.add(DialogInput.text("block_list", fieldLabel(player, "block-list", "Block names (comma-separated)", false))
                        .initial(String.join(", ", config.getStringList("limits.blocks.list")))
                        .maxLength(4096).build());
            }
            case EFFECTS -> inputs.add(booleanInput(player, "effects", "effects", "Gravity Gun effects",
                    config.getBoolean("effects.enabled", true), false));
            case ATTACHMENTS -> {
                inputs.add(booleanInput(player, "attachment_blocks", "attachment-blocks",
                        "Attach blocks to solid blocks",
                        config.getBoolean("mechanics.attachments.blocks.enabled", true), false));
                inputs.add(booleanInput(player, "attachment_chests", "attachment-chests",
                        "Join compatible chests",
                        config.getBoolean("mechanics.attachments.chests.enabled", true), false));
            }
            case SYSTEM -> {
                inputs.add(DialogInput.text("language", fieldLabel(player, "language", "Language code", false))
                        .initial(config.getString("language", "en_us")).maxLength(32).build());
                inputs.add(booleanInput(player, "debug", "debug", "Debug logging", config.getBoolean("debug", false), false));
            }
        }
        return inputs;
    }

    private void openConfigSettings(Player player, Category category) {
        if (!player.hasPermission("gravity-gun.config")) return;
        List<DialogInput> inputs = configInputs(player, category);
        DialogBase base = DialogBase.builder(message(player, categoryKey(category) + ".title",
                        categoryFallback(category)))
                .externalTitle(message(player, "dialog.config.external-title", "GG Config"))
                .canCloseWithEscape(true)
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.CLOSE)
                .body(List.of(DialogBody.plainMessage(message(player, "dialog.config.body",
                        "Save writes config.yml and reloads the plugin immediately."), 420)))
                .inputs(inputs)
                .build();

        ActionButton save = ActionButton.create(
                message(player, "dialog.config.save", "Save & Reload"),
                message(player, "dialog.config.save-tooltip", "Save this category and apply server configuration"),
                180,
                DialogAction.customClick((response, audience) -> {
                    if (!(audience instanceof Player submitter) || !submitter.isOnline()) return;
                    if (!submitter.hasPermission("gravity-gun.config")) return;
                    applyConfigSubmit(submitter, category, response);
                }, callbackOptions()));
        ActionButton reset = ActionButton.create(
                message(player, "dialog.category.reset", "Reset to defaults"),
                message(player, "dialog.category.reset-tooltip", "Restore defaults for this category"),
                180,
                DialogAction.customClick((response, audience) -> {
                    if (!(audience instanceof Player resetter) || !resetter.isOnline()
                            || !resetter.hasPermission("gravity-gun.config")) return;
                    resetConfigCategory(resetter, category);
                }, callbackOptions()));
        ActionButton back = menuButton(player, "dialog.menu.back", "Back", null, null,
                this::openConfig);
        player.showDialog(Dialog.create(builder -> builder.empty().base(base)
                .type(DialogType.multiAction(List.of(save, reset, back), null, 2))));
    }

    private void applyEditSubmit(Player player, Category category, DialogResponseView response) {
        ItemStack current = player.getInventory().getItemInMainHand();
        if (!GravityGun.manager.isGravityGun(current)) {
            player.sendMessage(message(player, "message.edit.hold-gun",
                    "<gray>[<gold>GG</gold>]</gray> <red>Hold a Gravity Gun in your main hand"));
            return;
        }
        YamlConfiguration overrides = settings.readOverrides(current);
        switch (category) {
            case GRAB_PULL -> {
                setNumber(overrides, "grab-range", response.getFloat("grab_range"), 1.0, 64.0);
                setNumber(overrides, "grab-cooldown", response.getFloat("grab_cooldown"), 0.0, 10.0);
                setNumber(overrides, "pull-range", response.getFloat("pull_range"), 1.0, 64.0);
                setNumber(overrides, "pull-force", response.getFloat("pull_force"), 0.0, 5.0);
            }
            case HOLD_DISPLAY -> {
                setNumber(overrides, "hold-min", response.getFloat("hold_min"), 0.5, 32.0);
                setNumber(overrides, "hold-max", response.getFloat("hold_max"), 1.0, 32.0);
                setNumber(overrides, "hold-step", response.getFloat("hold_step"), 0.1, 5.0);
                setNumber(overrides, "hold-max-time", response.getFloat("hold_max_time"), 0.0, 3600.0);
                setNumber(overrides, "hold-interpolation", response.getFloat("hold_interpolation"), 0.0, 59.0);
                setBoolean(overrides, "display-items", response.getBoolean("display_items"));
            }
            case LAUNCH_MOMENTUM -> {
                setNumber(overrides, "launch-power", response.getFloat("launch_power"), 0.0, 10.0);
                setBoolean(overrides, "momentum-enabled", response.getBoolean("momentum_enabled"));
                setNumber(overrides, "momentum-multiplier", response.getFloat("momentum_multiplier"), 0.0, 3.0);
                setNumber(overrides, "momentum-max-speed", response.getFloat("momentum_max_speed"), 0.0, 4.0);
            }
            case LIMITS -> {
                if (player.hasPermission("gravity-gun.edit.limits.entities")) {
                    setBoolean(overrides, "allow-entities", response.getBoolean("allow_entities"));
                    setBoolean(overrides, "allow-players", response.getBoolean("allow_players"));
                    setTextOption(overrides, "entity-list-mode", response.getText("entity_list_mode"));
                    setStringList(overrides, "entity-list", response.getText("entity_list"));
                }
                if (player.hasPermission("gravity-gun.edit.limits.blocks")) {
                    setBoolean(overrides, "allow-blocks", response.getBoolean("allow_blocks"));
                    setTextOption(overrides, "block-list-mode", response.getText("block_list_mode"));
                    setStringList(overrides, "block-list", response.getText("block_list"));
                }
            }
            case EFFECTS -> setBoolean(overrides, "effects", response.getBoolean("effects"));
            case ATTACHMENTS -> throw new IllegalArgumentException(
                    "Attachment settings are only available in /gg config");
            case SYSTEM -> throw new IllegalArgumentException("System settings are only available in /gg config");
        }
        settings.write(current, overrides);
        GravityGun.manager.refreshGravityGun(current, player);
        player.sendMessage(message(player, "message.edit.saved",
                "<gray>[<gold>GG</gold>]</gray> <green>Gravity Gun settings saved"));
    }

    private void applyConfigSubmit(Player player, Category category, DialogResponseView response) {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(
                new java.io.File(plugin.getDataFolder(), "config.yml"));
        switch (category) {
            case GRAB_PULL -> {
                setConfigNumber(config, "mechanics.grab.range", response.getFloat("grab_range"), 1.0, 64.0);
                setConfigNumber(config, "mechanics.grab.cooldown", response.getFloat("grab_cooldown"), 0.0, 10.0);
                setConfigNumber(config, "mechanics.pull.range", response.getFloat("pull_range"), 1.0, 64.0);
                setConfigNumber(config, "mechanics.pull.force", response.getFloat("pull_force"), 0.0, 5.0);
            }
            case HOLD_DISPLAY -> {
                setConfigNumber(config, "mechanics.hold.distance.min", response.getFloat("hold_min"), 0.5, 32.0);
                setConfigNumber(config, "mechanics.hold.distance.max", response.getFloat("hold_max"), 1.0, 32.0);
                setConfigNumber(config, "mechanics.hold.distance.step", response.getFloat("hold_step"), 0.1, 5.0);
                setConfigNumber(config, "mechanics.hold.max-time", response.getFloat("hold_max_time"), 0.0, 3600.0);
                setConfigNumber(config, "mechanics.hold.display-interpolation-duration", response.getFloat("hold_interpolation"), 0.0, 59.0);
                setConfigBoolean(config, "mechanics.hold.display-items.enabled", response.getBoolean("display_items"));
            }
            case LAUNCH_MOMENTUM -> {
                setConfigNumber(config, "mechanics.launch.power", response.getFloat("launch_power"), 0.0, 10.0);
                setConfigBoolean(config, "mechanics.release.momentum.enabled", response.getBoolean("momentum_enabled"));
                setConfigNumber(config, "mechanics.release.momentum.multiplier", response.getFloat("momentum_multiplier"), 0.0, 3.0);
                setConfigNumber(config, "mechanics.release.momentum.max-speed", response.getFloat("momentum_max_speed"), 0.0, 4.0);
            }
            case LIMITS -> {
                setConfigBoolean(config, "limits.entities.allow-grab", response.getBoolean("allow_entities"));
                setConfigBoolean(config, "limits.entities.allow-grab-players", response.getBoolean("allow_players"));
                setConfigBoolean(config, "limits.blocks.allow-grab", response.getBoolean("allow_blocks"));
                setConfigText(config, "limits.entities.list-mode", response.getText("entity_list_mode"));
                setConfigText(config, "limits.blocks.list-mode", response.getText("block_list_mode"));
                setConfigList(config, "limits.entities.list", response.getText("entity_list"));
                setConfigList(config, "limits.blocks.list", response.getText("block_list"));
            }
            case EFFECTS -> setConfigBoolean(config, "effects.enabled", response.getBoolean("effects"));
            case ATTACHMENTS -> {
                setConfigBoolean(config, "mechanics.attachments.blocks.enabled",
                        response.getBoolean("attachment_blocks"));
                setConfigBoolean(config, "mechanics.attachments.chests.enabled",
                        response.getBoolean("attachment_chests"));
            }
            case SYSTEM -> {
                String language = cleanText(response.getText("language"), "en_us");
                config.set("language", language.toLowerCase(java.util.Locale.ROOT).replace('-', '_'));
                setConfigBoolean(config, "debug", response.getBoolean("debug"));
            }
        }
        saveAndReloadConfig(player, config);
    }

    private void resetAllEditSettings(Player player) {
        ItemStack current = player.getInventory().getItemInMainHand();
        if (!GravityGun.manager.isGravityGun(current)) {
            player.sendMessage(message(player, "message.edit.hold-gun",
                    "<gray>[<gold>GG</gold>]</gray> <red>Hold a Gravity Gun in your main hand"));
            return;
        }
        settings.write(current, new YamlConfiguration());
        GravityGun.manager.refreshGravityGun(current, player);
        player.sendMessage(message(player, "message.edit.reset",
                "<gray>[<gold>GG</gold>]</gray> <green>Gravity Gun overrides reset"));
    }

    private void resetEditCategory(Player player, Category category) {
        ItemStack current = player.getInventory().getItemInMainHand();
        if (!GravityGun.manager.isGravityGun(current)) {
            player.sendMessage(message(player, "message.edit.hold-gun",
                    "<gray>[<gold>GG</gold>]</gray> <red>Hold a Gravity Gun in your main hand"));
            return;
        }
        YamlConfiguration overrides = settings.readOverrides(current);
        switch (category) {
            case GRAB_PULL -> removeKeys(overrides, "grab-range", "grab-cooldown", "pull-range", "pull-force");
            case HOLD_DISPLAY -> removeKeys(overrides, "hold-min", "hold-max", "hold-step",
                    "hold-max-time", "hold-interpolation", "display-items");
            case LAUNCH_MOMENTUM -> removeKeys(overrides, "launch-power", "momentum-enabled",
                    "momentum-multiplier", "momentum-max-speed");
            case LIMITS -> {
                if (player.hasPermission("gravity-gun.edit.limits.entities")) {
                    removeKeys(overrides, "allow-entities", "allow-players", "entity-list-mode", "entity-list");
                }
                if (player.hasPermission("gravity-gun.edit.limits.blocks")) {
                    removeKeys(overrides, "allow-blocks", "block-list-mode", "block-list");
                }
            }
            case EFFECTS -> removeKeys(overrides, "effects");
            case ATTACHMENTS -> throw new IllegalArgumentException(
                    "Attachment settings are only available in /gg config");
            case SYSTEM -> throw new IllegalArgumentException("System settings are only available in /gg config");
        }
        settings.write(current, overrides);
        GravityGun.manager.refreshGravityGun(current, player);
        player.sendMessage(message(player, "message.category.item-reset",
                "<gray>[<gold>GG</gold>]</gray> <green>Category settings now inherit server defaults"));
    }

    private void resetConfigCategory(Player player, Category category) {
        YamlConfiguration defaults = loadBundledDefaults();
        if (defaults == null) {
            player.sendMessage(message(player, "message.config-defaults-failed",
                    "<gray>[<gold>GG</gold>]</gray> <red>Could not load bundled defaults"));
            return;
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(
                new java.io.File(plugin.getDataFolder(), "config.yml"));
        for (String path : categoryConfigPaths(category)) {
            config.set(path, defaults.get(path));
        }
        saveAndReloadConfig(player, config);
    }

    private YamlConfiguration loadBundledDefaults() {
        InputStream resource = plugin.getResource("config.yml");
        if (resource == null) {
            plugin.getLogger().severe("Bundled config.yml is missing; category reset is unavailable.");
            return null;
        }
        try (InputStream input = resource;
             InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        } catch (java.io.IOException exception) {
            plugin.getLogger().severe("Could not read bundled config.yml defaults: " + exception.getMessage());
            return null;
        }
    }

    private List<String> categoryConfigPaths(Category category) {
        return switch (category) {
            case GRAB_PULL -> List.of("mechanics.grab.range", "mechanics.grab.cooldown",
                    "mechanics.pull.range", "mechanics.pull.force");
            case HOLD_DISPLAY -> List.of("mechanics.hold.distance.min", "mechanics.hold.distance.max",
                    "mechanics.hold.distance.step", "mechanics.hold.max-time",
                    "mechanics.hold.display-interpolation-duration", "mechanics.hold.display-items.enabled");
            case LAUNCH_MOMENTUM -> List.of("mechanics.launch.power", "mechanics.release.momentum.enabled",
                    "mechanics.release.momentum.multiplier", "mechanics.release.momentum.max-speed");
            case LIMITS -> List.of("limits.entities.allow-grab", "limits.entities.allow-grab-players",
                    "limits.entities.list-mode", "limits.entities.list", "limits.blocks.allow-grab",
                    "limits.blocks.list-mode", "limits.blocks.list");
            case EFFECTS -> List.of("effects.enabled");
            case ATTACHMENTS -> List.of("mechanics.attachments.blocks.enabled",
                    "mechanics.attachments.chests.enabled");
            case SYSTEM -> List.of("language", "debug");
        };
    }

    private void removeKeys(YamlConfiguration config, String... keys) {
        for (String key : keys) config.set(key, null);
    }

    private String categoryKey(Category category) {
        return switch (category) {
            case GRAB_PULL -> "dialog.category.grab-pull";
            case HOLD_DISPLAY -> "dialog.category.hold-display";
            case LAUNCH_MOMENTUM -> "dialog.category.launch-momentum";
            case LIMITS -> "dialog.category.limits";
            case EFFECTS -> "dialog.category.effects";
            case ATTACHMENTS -> "dialog.category.attachments";
            case SYSTEM -> "dialog.category.system";
        };
    }

    private String categoryFallback(Category category) {
        return switch (category) {
            case GRAB_PULL -> "Grab & Pull";
            case HOLD_DISPLAY -> "Hold & Display";
            case LAUNCH_MOMENTUM -> "Launch & Momentum";
            case LIMITS -> "Limits";
            case EFFECTS -> "Effects";
            case ATTACHMENTS -> "Attachments";
            case SYSTEM -> "System";
        };
    }

    private String categoryTooltipFallback(Category category) {
        return switch (category) {
            case GRAB_PULL -> "Configure grabbing and pulling";
            case HOLD_DISPLAY -> "Configure held-object distance and display";
            case LAUNCH_MOMENTUM -> "Configure launch and release momentum";
            case LIMITS -> "Configure entity and block restrictions";
            case EFFECTS -> "Configure visual and sound effects";
            case ATTACHMENTS -> "Configure block and chest attachment";
            case SYSTEM -> "Configure language and debug logging";
        };
    }

    private void openEditRotationSettings(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (!GravityGun.manager.isGravityGun(item)) {
            player.sendMessage(message(player, "message.edit.hold-gun",
                    "<gray>[<gold>GG</gold>]</gray> <red>Hold a Gravity Gun in your main hand"));
            return;
        }
        GravityGunSettings.Values values = settings.read(item);
        showRotationSettings(player, true, values.rotationMode(), values.rotationSensitivity(),
                values.rotationLockInterval(), values.rotationGizmoEnabled());
    }

    private void openConfigRotationSettings(Player player) {
        if (!player.hasPermission("gravity-gun.config")) return;
        GravityGunSettings.Values values = settings.read(null);
        showRotationSettings(player, false, values.rotationMode(), values.rotationSensitivity(),
                values.rotationLockInterval(), values.rotationGizmoEnabled());
    }

    private void showRotationSettings(Player player, boolean perGun,
                                      GravityGunSettings.RotationMode mode,
                                      double sensitivity, int lockInterval, boolean gizmoEnabled) {
        String titleKey = perGun ? "dialog.rotation.edit.title" : "dialog.rotation.config.title";
        String titleFallback = perGun ? "Gravity Gun Rotation" : "Rotation Configuration";
        List<DialogInput> inputs = List.of(
                rotationModeInput(player, mode, perGun),
                number(player, "rotation_sensitivity", "rotation.sensitivity",
                        "Rotation sensitivity", 0.1f, 2.0f, sensitivity, 0.1f, perGun),
                number(player, "rotation_lock_interval", "rotation.lock-interval",
                        "Camera correction interval (ticks)", 1.0f, 5.0f, lockInterval, 1.0f, perGun),
                booleanInput(player, "rotation_gizmo", "rotation.gizmo",
                        "Show colored axis rings while rotating", gizmoEnabled, perGun));
        DialogBase base = DialogBase.builder(message(player, titleKey, titleFallback))
                .externalTitle(message(player, "dialog.rotation.external-title", "Rotation Settings"))
                .canCloseWithEscape(true)
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.CLOSE)
                .body(List.of(DialogBody.plainMessage(message(player, "dialog.rotation.body",
                        "Choose how Shift rotates held blocks. Sensitivity affects all rotation modes."), 420)))
                .inputs(inputs)
                .build();

        ActionButton save = ActionButton.create(
                message(player, "dialog.rotation.save", "Save"),
                message(player, "dialog.rotation.save-tooltip", "Save rotation settings"),
                150,
                DialogAction.customClick((response, audience) -> {
                    if (!(audience instanceof Player submitter) || !submitter.isOnline()) return;
                    if (perGun) applyItemRotationSettings(submitter, response);
                    else applyGlobalRotationSettings(submitter, response);
                }, callbackOptions()));

        ActionButton reset = ActionButton.create(
                message(player, perGun ? "dialog.rotation.inherit" : "dialog.rotation.defaults",
                        perGun ? "Inherit server defaults" : "Reset to defaults"),
                message(player, perGun ? "dialog.rotation.inherit-tooltip" : "dialog.rotation.defaults-tooltip",
                        perGun ? "Remove this gun's rotation overrides" : "Restore default rotation settings"),
                180,
                DialogAction.customClick((response, audience) -> {
                    if (!(audience instanceof Player resetter) || !resetter.isOnline()) return;
                    if (perGun) resetItemRotationSettings(resetter);
                    else resetGlobalRotationSettings(resetter);
                }, callbackOptions()));

        ActionButton cancel = menuButton(player, "dialog.menu.back", "Back", null, null,
                perGun ? this::openEdit : this::openConfig);
        player.showDialog(Dialog.create(builder -> builder.empty().base(base)
                .type(DialogType.multiAction(List.of(save, reset, cancel), null, 2))));
    }

    private io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput rotationModeInput(
            Player player, GravityGunSettings.RotationMode selected, boolean perGun) {
        GravityGunSettings.RotationMode defaultMode = GravityGunSettings.RotationMode.safeValueOf(
                formatValue(defaultReference("rotation.mode-label", perGun)),
                GravityGunSettings.RotationMode.LOCKED);
        String choices = List.of(GravityGunSettings.RotationMode.LOCKED,
                        GravityGunSettings.RotationMode.FREE_LOOK, GravityGunSettings.RotationMode.DISABLED)
                .stream()
                .map(value -> modeLabel(player, value) + (value == defaultMode
                        ? " " + plain(player, "dialog.hint.default-marker", "(default)") : ""))
                .collect(java.util.stream.Collectors.joining(", "));
        List<SingleOptionDialogInput.OptionEntry> entries = List.of(
                rotationModeEntry(player, GravityGunSettings.RotationMode.LOCKED, selected, defaultMode,
                        "dialog.rotation.mode.locked", "Camera Lock"),
                rotationModeEntry(player, GravityGunSettings.RotationMode.FREE_LOOK, selected, defaultMode,
                        "dialog.rotation.mode.free-look", "Free Look"),
                rotationModeEntry(player, GravityGunSettings.RotationMode.DISABLED, selected, defaultMode,
                        "dialog.rotation.mode.disabled", "Disabled"));
        return DialogInput.singleOption("rotation_mode",
                fieldLabel(player, "rotation.mode-label", "Rotation mode", perGun,
                        choices), entries).build();
    }

    private SingleOptionDialogInput.OptionEntry rotationModeEntry(
            Player player, GravityGunSettings.RotationMode value,
            GravityGunSettings.RotationMode selected, GravityGunSettings.RotationMode defaultMode,
            String labelKey, String fallback) {
        Component display = message(player, labelKey, fallback);
        if (value == defaultMode) {
            display = display.append(Component.text(" " + plain(player, "dialog.hint.default-marker", "(default)")));
        }
        display = display.hoverEvent(HoverEvent.showText(Component.text(plain(player,
                value == defaultMode ? "dialog.hint.default-option" : "dialog.hint.available-option",
                value == defaultMode ? "Default option" : "Available option"))));
        return SingleOptionDialogInput.OptionEntry.create(value.name(), display, value == selected);
    }

    private void applyItemRotationSettings(Player player, DialogResponseView response) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (!GravityGun.manager.isGravityGun(item)) {
            player.sendMessage(message(player, "message.edit.hold-gun",
                    "<gray>[<gold>GG</gold>]</gray> <red>Hold a Gravity Gun in your main hand"));
            return;
        }
        YamlConfiguration overrides = settings.readOverrides(item);
        setRotationOverrides(overrides, response);
        removeLegacyRotationOverrides(overrides);
        settings.write(item, overrides);
        GravityGun.manager.refreshGravityGun(item, player);
        player.sendMessage(message(player, "message.rotation.item-saved",
                "<gray>[<gold>GG</gold>]</gray> <green>Rotation settings saved for this gun"));
    }

    private void resetItemRotationSettings(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (!GravityGun.manager.isGravityGun(item)) {
            player.sendMessage(message(player, "message.edit.hold-gun",
                    "<gray>[<gold>GG</gold>]</gray> <red>Hold a Gravity Gun in your main hand"));
            return;
        }
        YamlConfiguration overrides = settings.readOverrides(item);
        removeRotationOverrides(overrides);
        removeLegacyRotationOverrides(overrides);
        settings.write(item, overrides);
        GravityGun.manager.refreshGravityGun(item, player);
        player.sendMessage(message(player, "message.rotation.item-reset",
                "<gray>[<gold>GG</gold>]</gray> <green>Rotation settings now inherit server defaults"));
    }

    private void applyGlobalRotationSettings(Player player, DialogResponseView response) {
        if (!player.hasPermission("gravity-gun.config")) return;
        YamlConfiguration config = YamlConfiguration.loadConfiguration(
                new java.io.File(plugin.getDataFolder(), "config.yml"));
        setRotationConfig(config, response);
        removeLegacyRotationConfig(config);
        saveAndReloadConfig(player, config);
    }

    private void resetGlobalRotationSettings(Player player) {
        if (!player.hasPermission("gravity-gun.config")) return;
        YamlConfiguration config = YamlConfiguration.loadConfiguration(
                new java.io.File(plugin.getDataFolder(), "config.yml"));
        config.set("mechanics.hold.rotation.mode", GravityGunSettings.RotationMode.LOCKED.name());
        config.set("mechanics.hold.rotation.sensitivity", 1.0);
        config.set("mechanics.hold.rotation.camera-lock-interval", 1);
        config.set("mechanics.hold.rotation.gizmo.enabled", true);
        removeLegacyRotationConfig(config);
        saveAndReloadConfig(player, config);
    }

    private void saveAndReloadConfig(Player player, YamlConfiguration config) {
        try {
            config.save(new java.io.File(plugin.getDataFolder(), "config.yml"));
        } catch (java.io.IOException exception) {
            player.sendMessage(message(player, "message.config-save-failed",
                    "<gray>[<gold>GG</gold>]</gray> <red>Could not save config.yml"));
            plugin.getLogger().warning("Could not save config.yml: " + exception.getMessage());
            return;
        }
        plugin.reload();
        player.sendMessage(message(player, "message.config-saved",
                "<gray>[<gold>GG</gold>]</gray> <green>Configuration saved and reloaded"));
    }

    private void setRotationOverrides(YamlConfiguration overrides, DialogResponseView response) {
        overrides.set("rotation-mode", rotationMode(response.getText("rotation_mode")).name());
        setNumber(overrides, "rotation-sensitivity", response.getFloat("rotation_sensitivity"), 0.1, 2.0);
        Float interval = response.getFloat("rotation_lock_interval");
        if (interval != null) {
            overrides.set("rotation-camera-lock-interval",
                    Math.round(GravityGunSettings.clamp(interval, 1.0, 5.0)));
        }
        setBoolean(overrides, "rotation-gizmo", response.getBoolean("rotation_gizmo"));
    }

    private void setRotationConfig(YamlConfiguration config, DialogResponseView response) {
        config.set("mechanics.hold.rotation.mode", rotationMode(response.getText("rotation_mode")).name());
        setConfigNumber(config, "mechanics.hold.rotation.sensitivity",
                response.getFloat("rotation_sensitivity"), 0.1, 2.0);
        Float interval = response.getFloat("rotation_lock_interval");
        if (interval != null) {
            config.set("mechanics.hold.rotation.camera-lock-interval",
                    Math.round(GravityGunSettings.clamp(interval, 1.0, 5.0)));
        }
        setConfigBoolean(config, "mechanics.hold.rotation.gizmo.enabled",
                response.getBoolean("rotation_gizmo"));
    }

    private static GravityGunSettings.RotationMode rotationMode(String raw) {
        return GravityGunSettings.RotationMode.safeValueOf(raw, GravityGunSettings.RotationMode.LOCKED);
    }

    private static void removeRotationOverrides(YamlConfiguration overrides) {
        overrides.set("rotation-mode", null);
        overrides.set("rotation-sensitivity", null);
        overrides.set("rotation-camera-lock-interval", null);
        overrides.set("rotation-gizmo", null);
    }

    private static void removeLegacyRotationOverrides(YamlConfiguration overrides) {
        overrides.set("rotation-enabled", null);
        overrides.set("rotation-camera-lock", null);
    }

    private static void removeLegacyRotationConfig(YamlConfiguration config) {
        config.set("mechanics.hold.rotation.enabled", null);
        config.set("mechanics.hold.rotation.camera-lock", null);
    }

    private void showMenu(Player player, String titleKey, String titleFallback,
                          String bodyKey, String bodyFallback, List<ActionButton> buttons) {
        DialogBase base = DialogBase.builder(message(player, titleKey, titleFallback))
                .externalTitle(message(player, "dialog.menu.external-title", "Gravity Gun"))
                .canCloseWithEscape(true)
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.CLOSE)
                .body(List.of(DialogBody.plainMessage(message(player, bodyKey, bodyFallback), 420)))
                .build();
        player.showDialog(Dialog.create(builder -> builder.empty().base(base)
                .type(DialogType.multiAction(buttons, null, 2))));
    }

    private ActionButton menuButton(Player player, String labelKey, String labelFallback,
                                    String tooltipKey, String tooltipFallback, Consumer<Player> action) {
        return ActionButton.create(message(player, labelKey, labelFallback),
                tooltipKey == null ? null : message(player, tooltipKey, tooltipFallback), 180,
                DialogAction.customClick((response, audience) -> {
                    if (audience instanceof Player submitter && submitter.isOnline()) action.accept(submitter);
                }, callbackOptions()));
    }

    private io.papermc.paper.registry.data.dialog.input.NumberRangeDialogInput number(
            Player player, String key, String labelKey, String fallback, float start, float end,
            double initial, float step, boolean perGun) {
        return DialogInput.numberRange(key,
                        fieldLabel(player, labelKey, fallback, perGun,
                                formatNumber(start) + " – " + formatNumber(end)
                                        + " (" + plain(player, "dialog.hint.step", "step") + " " + formatNumber(step) + ")"),
                        start, end)
                .initial((float) initial)
                .step(step)
                .build();
    }

    private io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput listMode(
            Player player, String key, String labelKey, String fallback, String initial, boolean perGun) {
        String defaultMode = formatValue(defaultReference(labelKey, perGun));
        String choices = List.of(
                        new String[]{"DISABLED", "dialog.list.disabled", "Disabled"},
                        new String[]{"BLACKLIST", "dialog.list.blacklist", "Blacklist"},
                        new String[]{"WHITELIST", "dialog.list.whitelist", "Whitelist"})
                .stream()
                .map(option -> plain(player, option[1], option[2])
                        + (option[0].equalsIgnoreCase(defaultMode)
                        ? " " + plain(player, "dialog.hint.default-marker", "(default)") : ""))
                .collect(java.util.stream.Collectors.joining(", "));
        List<SingleOptionDialogInput.OptionEntry> entries = List.of(
                optionEntry(player, "DISABLED", "dialog.list.disabled", "Disabled", initial, defaultMode),
                optionEntry(player, "BLACKLIST", "dialog.list.blacklist", "Blacklist", initial, defaultMode),
                optionEntry(player, "WHITELIST", "dialog.list.whitelist", "Whitelist", initial, defaultMode));
        return DialogInput.singleOption(key,
                fieldLabel(player, labelKey, fallback, perGun, choices),
                entries).build();
    }

    private io.papermc.paper.registry.data.dialog.input.BooleanDialogInput booleanInput(
            Player player, String key, String labelKey, String fallback, boolean initial, boolean perGun) {
        boolean defaultValue = Boolean.parseBoolean(formatValue(defaultReference(labelKey, perGun)));
        String enabled = plain(player, "lore.enabled", "on");
        String disabled = plain(player, "lore.disabled", "off");
        String defaultMarker = " " + plain(player, "dialog.hint.default-marker", "(default)");
        return DialogInput.bool(key, fieldLabel(player, labelKey, fallback, perGun, null), initial,
                defaultValue ? enabled + defaultMarker : enabled,
                defaultValue ? disabled : disabled + defaultMarker);
    }

    private SingleOptionDialogInput.OptionEntry optionEntry(
            Player player, String value, String labelKey, String fallback,
            String selected, String defaultValue) {
        Component display = message(player, labelKey, fallback);
        if (value.equalsIgnoreCase(defaultValue)) {
            display = display.append(Component.text(" " + plain(player, "dialog.hint.default-marker", "(default)")));
        }
        boolean isDefault = value.equalsIgnoreCase(defaultValue);
        display = display.hoverEvent(HoverEvent.showText(Component.text(plain(player,
                isDefault ? "dialog.hint.default-option" : "dialog.hint.available-option",
                isDefault ? "Default option" : "Available option"))));
        return SingleOptionDialogInput.OptionEntry.create(
                value, display, value.equalsIgnoreCase(selected));
    }

    private Component fieldLabel(Player player, String labelKey, String fallback, boolean perGun) {
        return fieldLabel(player, labelKey, fallback, perGun, null);
    }

    private Component fieldLabel(
            Player player, String labelKey, String fallback, boolean perGun, String rangeOrOptions) {
        String path = configPath(labelKey);
        Object defaultValue = path == null ? null : bundledDefault(path);
        Object serverValue = path == null ? null : plugin.getConfig().get(path);
        List<Component> details = new ArrayList<>();
        if (rangeOrOptions != null) {
            boolean options = labelKey.endsWith("-mode") || labelKey.endsWith("mode-label");
            String key = options ? "dialog.hint.options" : "dialog.hint.range";
            details.add(hintLine(player, key, options ? "Options" : "Range",
                    rangeOrOptions));
        }
        if (defaultValue != null) {
            details.add(hintLine(player, "dialog.hint.default", "Default",
                    formatSettingValue(player, labelKey, defaultValue)));
        }
        if (perGun && serverValue != null) {
            details.add(hintLine(player, "dialog.hint.server", "Server config",
                    formatSettingValue(player, labelKey, serverValue)));
        } else if (serverValue != null && !java.util.Objects.equals(defaultValue, serverValue)) {
            details.add(hintLine(player, "dialog.hint.current", "Current",
                    formatSettingValue(player, labelKey, serverValue)));
        }
        if (details.isEmpty()) return settingLabelMessage(player, labelKey, fallback);
        Component hover = Component.empty();
        for (int i = 0; i < details.size(); i++) {
            if (i > 0) hover = hover.append(Component.newline());
            hover = hover.append(details.get(i));
        }
        return settingLabelMessage(player, labelKey, fallback)
                .hoverEvent(HoverEvent.showText(hover));
    }

    private Component settingLabelMessage(Player player, String labelKey, String fallback) {
        String key = labelKey.equals("rotation.mode-label")
                ? "dialog.rotation.mode-label" : "dialog.field." + labelKey;
        return message(player, key, fallback);
    }

    private String modeLabel(Player player, GravityGunSettings.RotationMode mode) {
        return switch (mode) {
            case LOCKED -> plain(player, "dialog.rotation.mode.locked", "Camera Lock");
            case FREE_LOOK -> plain(player, "dialog.rotation.mode.free-look", "Free Look");
            case DISABLED -> plain(player, "dialog.rotation.mode.disabled", "Disabled");
        };
    }

    private Component hintLine(Player player, String key, String fallback, String value) {
        return Component.text(plain(player, key, fallback) + ": " + value);
    }

    private String plain(Player player, String key, String fallback) {
        return PlainTextComponentSerializer.plainText().serialize(message(player, key, fallback));
    }

    private Object defaultReference(String fieldKey, boolean perGun) {
        String path = configPath(fieldKey);
        if (path == null) return null;
        return perGun ? plugin.getConfig().get(path) : bundledDefault(path);
    }

    private Object bundledDefault(String path) {
        if (!bundledDefaultsLoaded) {
            bundledDefaults = loadBundledDefaults();
            bundledDefaultsLoaded = true;
        }
        return bundledDefaults == null ? null : bundledDefaults.get(path);
    }

    private String configPath(String key) {
        return switch (key) {
            case "grab-range" -> "mechanics.grab.range";
            case "grab-cooldown" -> "mechanics.grab.cooldown";
            case "pull-range" -> "mechanics.pull.range";
            case "pull-force" -> "mechanics.pull.force";
            case "hold-min" -> "mechanics.hold.distance.min";
            case "hold-max" -> "mechanics.hold.distance.max";
            case "hold-step" -> "mechanics.hold.distance.step";
            case "hold-max-time" -> "mechanics.hold.max-time";
            case "hold-interpolation" -> "mechanics.hold.display-interpolation-duration";
            case "display-items" -> "mechanics.hold.display-items.enabled";
            case "launch-power" -> "mechanics.launch.power";
            case "momentum-enabled" -> "mechanics.release.momentum.enabled";
            case "momentum-multiplier" -> "mechanics.release.momentum.multiplier";
            case "momentum-max-speed" -> "mechanics.release.momentum.max-speed";
            case "allow-entities" -> "limits.entities.allow-grab";
            case "allow-players" -> "limits.entities.allow-grab-players";
            case "entity-list-mode" -> "limits.entities.list-mode";
            case "entity-list" -> "limits.entities.list";
            case "allow-blocks" -> "limits.blocks.allow-grab";
            case "block-list-mode" -> "limits.blocks.list-mode";
            case "block-list" -> "limits.blocks.list";
            case "effects" -> "effects.enabled";
            case "language" -> "language";
            case "debug" -> "debug";
            case "rotation.mode-label" -> "mechanics.hold.rotation.mode";
            case "rotation.sensitivity" -> "mechanics.hold.rotation.sensitivity";
            case "rotation.lock-interval" -> "mechanics.hold.rotation.camera-lock-interval";
            case "rotation.gizmo" -> "mechanics.hold.rotation.gizmo.enabled";
            default -> null;
        };
    }

    private String formatValue(Object value) {
        if (value instanceof List<?> list) {
            return list.isEmpty() ? "[]" : String.join(", ", list.stream().map(String::valueOf).toList());
        }
        if (value instanceof Number number) return formatNumber(number.doubleValue());
        return String.valueOf(value);
    }

    private String formatSettingValue(Player player, String key, Object value) {
        if (value instanceof Boolean enabled) {
            return plain(player, enabled ? "lore.enabled" : "lore.disabled", enabled ? "on" : "off");
        }
        String text = formatValue(value);
        if (key.endsWith("-list-mode")) {
            return switch (text.toUpperCase(java.util.Locale.ROOT)) {
                case "DISABLED" -> plain(player, "dialog.list.disabled", "Disabled");
                case "BLACKLIST" -> plain(player, "dialog.list.blacklist", "Blacklist");
                case "WHITELIST" -> plain(player, "dialog.list.whitelist", "Whitelist");
                default -> text;
            };
        }
        if (key.equals("rotation.mode-label")) {
            return modeLabel(player, GravityGunSettings.RotationMode.safeValueOf(
                    text, GravityGunSettings.RotationMode.LOCKED));
        }
        return text;
    }

    private String formatNumber(double value) {
        if (value == Math.rint(value)) return Long.toString((long) value);
        return java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private Component message(Player player, String key, String fallback) {
        return GravityGun.langManager.getMessage(player, key, fallback);
    }

    private ClickCallback.Options callbackOptions() {
        return ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(10)).build();
    }

    private static void setNumber(YamlConfiguration config, String key, Float value, double min, double max) {
        if (value != null) config.set(key, GravityGunSettings.clamp(value, min, max));
    }

    private static void setBoolean(YamlConfiguration config, String key, Boolean value) {
        if (value != null) config.set(key, value);
    }

    private static void setTextOption(YamlConfiguration config, String key, String value) {
        if (value == null) return;
        String normalized = value.trim().toUpperCase(java.util.Locale.ROOT);
        if (Arrays.asList("DISABLED", "BLACKLIST", "WHITELIST").contains(normalized)) {
            config.set(key, normalized);
        }
    }

    private static void setStringList(YamlConfiguration config, String key, String value) {
        if (value == null) return;
        List<String> values = Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(s -> s.toUpperCase(java.util.Locale.ROOT))
                .distinct()
                .toList();
        config.set(key, values);
    }

    private static void setConfigBoolean(YamlConfiguration config, String key, Boolean value) {
        if (value != null) config.set(key, value);
    }

    private static void setConfigText(YamlConfiguration config, String key, String value) {
        if (value == null) return;
        String normalized = value.trim().toUpperCase(java.util.Locale.ROOT);
        if (Arrays.asList("DISABLED", "BLACKLIST", "WHITELIST").contains(normalized)) {
            config.set(key, normalized);
        }
    }

    private static void setConfigList(YamlConfiguration config, String key, String value) {
        setStringList(config, key, value);
    }

    private static void setConfigNumber(YamlConfiguration config, String key, Float value, double min, double max) {
        setNumber(config, key, value, min, max);
    }

    private static String cleanText(String value, String fallback) {
        if (value == null || value.trim().isEmpty()) return fallback;
        return value.trim();
    }
}

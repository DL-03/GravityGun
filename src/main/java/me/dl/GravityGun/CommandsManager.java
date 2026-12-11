package me.dl.GravityGun;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

public class CommandsManager {
    private final GravityGun plugin;
    private final LanguageManager lang;

    public CommandsManager(GravityGun plugin) {
        this.plugin = plugin;
        this.lang = GravityGun.langManager;
        new PaperCommandsManager(plugin, this);
    }

    public void execute(CommandSender sender, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            sender.sendMessage(lang.getMessage(sender, "message.gg.help",
                    "[GG] help | reload (gravity-gun.reload) | give [player] (gravity-gun.give) | "
                            + "fix [player] (gravity-gun.fix) | edit [key value] (gravity-gun.edit) | "
                            + "config [key value] (gravity-gun.config) | debug ... (gravity-gun.debug)"));
            return;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                if (!sender.hasPermission("gravity-gun.reload")) { noPermission(sender); return; }
                plugin.reload();
                sender.sendMessage(lang.getMessage(sender, "message.config-reloaded", "[GG] Config reloaded"));
            }
            case "give" -> {
                if (!sender.hasPermission("gravity-gun.give")) { noPermission(sender); return; }
                if (args.length > 1) {
                    List<Player> targets = resolvePlayers(sender, args[1]);
                    if (targets.isEmpty()) {
                        sender.sendMessage(lang.getMessage(sender, "message.players-not-found", "Players not found"));
                        return;
                    }
                    for (Player target : targets) {
                        GravityGun.manager.giveTool(target);
                        sender.sendMessage(lang.getMessage(sender, "message.gg.give.success",
                                "Gravity Gun given: <player>", Placeholder.parsed("player", target.getName())));
                    }
                } else if (sender instanceof Player player) {
                    GravityGun.manager.giveTool(player);
                    sender.sendMessage(lang.getMessage(sender, "message.gg.give.success",
                            "Gravity Gun given: <player>", Placeholder.parsed("player", player.getName())));
                } else {
                    sender.sendMessage(lang.getMessage(lang.serverLanguage, "message.console-cant-use-command",
                            "[GG] Console can't use this command"));
                }
            }
            case "fix" -> {
                if (!sender.hasPermission("gravity-gun.fix")) { noPermission(sender); return; }
                List<Player> targets = args.length > 1 ? resolvePlayers(sender, args[1])
                        : sender instanceof Player player ? List.of(player) : List.of();
                if (targets.isEmpty()) {
                    sender.sendMessage(lang.getMessage(sender, "message.players-not-found", "Players not found"));
                    return;
                }
                for (Player target : targets) {
                    target.setGravity(true);
                    target.setCollidable(true);
                    sender.sendMessage(lang.getMessage(sender, "message.gg.fix.success",
                            "[GG] <player> fixed!", Placeholder.parsed("player", target.getName())));
                }
            }
            case "edit" -> {
                if (!sender.hasPermission("gravity-gun.edit")) { noPermission(sender); return; }
                if (sender instanceof Player player) {
                    if (args.length == 1) {
                        GravityGun.dialogManager.openEdit(player);
                    } else {
                        applyEditText(player, Arrays.copyOfRange(args, 1, args.length));
                    }
                } else {
                    if (args.length < 2) {
                        sender.sendMessage("Usage: /gg edit <player> <key> [value]");
                        return;
                    }
                    Player target = Bukkit.getPlayerExact(args[1]);
                    if (target == null) {
                        sender.sendMessage(lang.getMessage(sender, "message.players-not-found", "Players not found"));
                        return;
                    }
                    applyEditText(sender, target, Arrays.copyOfRange(args, 2, args.length));
                }
            }
            case "config" -> {
                if (!sender.hasPermission("gravity-gun.config")) { noPermission(sender); return; }
                if (sender instanceof Player player
                        && args.length == 1) {
                    GravityGun.dialogManager.openConfig(player);
                } else if (args.length == 1) {
                    printConfigHelp(sender);
                } else if (args.length == 2) {
                    readConfig(sender, args[1]);
                } else if (args.length == 3) {
                    writeConfig(sender, args[1], args[2]);
                } else {
                    printConfigHelp(sender);
                }
            }
            case "debug" -> handleDebug(sender, args);
            default -> sender.sendMessage(lang.getMessage(sender, "message.gg.help",
                    "[GG] Unknown subcommand. Use /gg help."));
        }
    }

    private void noPermission(CommandSender sender) {
        sender.sendMessage(lang.getMessage(sender, "message.no-permission",
                "<red>You do not have permission to use this command."));
    }

    private List<Player> resolvePlayers(CommandSender sender, String selector) {
        try {
            return Bukkit.selectEntities(sender, selector).stream()
                    .filter(Player.class::isInstance)
                    .map(Player.class::cast)
                    .toList();
        } catch (IllegalArgumentException exception) {
            sender.sendMessage("Invalid player selector: " + selector);
            return List.of();
        }
    }

    private void handleDebug(CommandSender sender, String[] args) {
        if (!sender.hasPermission("gravity-gun.debug")) {
            noPermission(sender);
            return;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(lang.getMessage(lang.serverLanguage, "message.console-cant-use-command",
                    "[GG] Console can't use this command"));
            return;
        }
        if (args.length < 2) return;
        if (args[1].equalsIgnoreCase("place_all_rotation_blocks")) {
            List<org.bukkit.Material> placed = GravityGun.manager.placeAllRotationBlocks(player);
            sender.sendMessage(lang.getMessage(sender, "debug.rotation.placed",
                    "<gray>[<gold>GG</gold>]</gray> Placed <count> rotation-capable block samples.",
                    Placeholder.unparsed("count", Integer.toString(placed.size()))));
            sendMaterialNames(sender, placed);
        } else if (args[1].equalsIgnoreCase("place_all_falling_visual_blocks")) {
            List<org.bukkit.Material> placed = GravityGun.manager.placeAllFallingVisualBlocks(player);
            sender.sendMessage(lang.getMessage(sender, "debug.falling.placed",
                    "<gray>[<gold>GG</gold>]</gray> Placed <count> falling visual samples.",
                    Placeholder.unparsed("count", Integer.toString(placed.size()))));
            sendMaterialNames(sender, placed);
        }
    }

    private void sendMaterialNames(CommandSender sender, List<org.bukkit.Material> materials) {
        for (int start = 0; start < materials.size(); start += 8) {
            sender.sendMessage(String.join(", ", materials.subList(start, Math.min(start + 8, materials.size()))
                    .stream().map(Enum::name).toList()));
        }
    }

    private static final Map<String, SettingSpec> EDIT_SPECS = editSpecs();

    private static Map<String, SettingSpec> editSpecs() {
        Map<String, SettingSpec> specs = new LinkedHashMap<>();
        specs.put("grab-range", SettingSpec.number("grab-range", 1.0, 64.0));
        specs.put("grab-cooldown", SettingSpec.number("grab-cooldown", 0.0, 10.0));
        specs.put("pull-range", SettingSpec.number("pull-range", 1.0, 64.0));
        specs.put("pull-force", SettingSpec.number("pull-force", 0.0, 5.0));
        specs.put("hold-min", SettingSpec.number("hold-min", 0.5, 32.0));
        specs.put("hold-max", SettingSpec.number("hold-max", 1.0, 32.0));
        specs.put("hold-step", SettingSpec.number("hold-step", 0.1, 5.0));
        specs.put("hold-max-time", SettingSpec.number("hold-max-time", 0.0, 3600.0));
        specs.put("hold-interpolation", SettingSpec.number("hold-interpolation", 0.0, 59.0));
        specs.put("rotation-sensitivity", SettingSpec.number("rotation-sensitivity", 0.1, 2.0));
        specs.put("rotation-camera-lock-interval", SettingSpec.number("rotation-camera-lock-interval", 1.0, 5.0));
        specs.put("rotation-mode", SettingSpec.choice("rotation-mode", "LOCKED", "FREE_LOOK", "DISABLED"));
        specs.put("rotation-gizmo", SettingSpec.bool("rotation-gizmo"));
        specs.put("display-items", SettingSpec.bool("display-items"));
        specs.put("launch-power", SettingSpec.number("launch-power", 0.0, 10.0));
        specs.put("momentum-enabled", SettingSpec.bool("momentum-enabled"));
        specs.put("momentum-multiplier", SettingSpec.number("momentum-multiplier", 0.0, 3.0));
        specs.put("momentum-max-speed", SettingSpec.number("momentum-max-speed", 0.0, 4.0));
        specs.put("effects", SettingSpec.bool("effects"));
        specs.put("allow-entities", SettingSpec.bool("allow-entities"));
        specs.put("allow-players", SettingSpec.bool("allow-players"));
        specs.put("allow-blocks", SettingSpec.bool("allow-blocks"));
        return specs;
    }

    private void applyEditText(Player player, String[] args) {
        applyEditText(player, player, args);
    }

    private void applyEditText(CommandSender sender, Player target, String[] args) {
        ItemStack item = target.getInventory().getItemInMainHand();
        if (!GravityGun.manager.isGravityGun(item)) {
            sender.sendMessage(lang.getMessage(sender, "message.edit.hold-gun",
                    "<gray>[<gold>GG</gold>]</gray> <red>Hold a Gravity Gun in your main hand"));
            return;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reset")) {
            GravityGun.gravityGunSettings.write(item, new YamlConfiguration());
            sender.sendMessage(lang.getMessage(sender, "message.edit.reset",
                    "<gray>[<gold>GG</gold>]</gray> Per-gun overrides reset"));
            GravityGun.manager.updateGravityGun(item, target);
            return;
        }
        if (args.length == 0) {
            sender.sendMessage("Usage: /gg edit <key> [value]");
            return;
        }
        SettingSpec spec = EDIT_SPECS.get(args[0].toLowerCase(Locale.ROOT));
        if (spec == null) {
            sender.sendMessage("Unknown setting '" + args[0] + "'. Available: "
                    + String.join(", ", EDIT_SPECS.keySet()));
            return;
        }
        if (args.length == 1) {
            sender.sendMessage("[GG] " + target.getName() + " " + args[0].toLowerCase(Locale.ROOT) + ": "
                    + readEditValue(item, args[0].toLowerCase(Locale.ROOT)));
            return;
        }
        if (args.length != 2) {
            sender.sendMessage("Usage: /gg edit <key> [value]");
            return;
        }
        YamlConfiguration overrides = GravityGun.gravityGunSettings.readOverrides(item);
        if (!setYamlValue(sender, overrides, spec, args[1])) return;
        GravityGun.gravityGunSettings.write(item, overrides);
        sender.sendMessage("[GG] " + target.getName() + " " + args[0].toLowerCase(Locale.ROOT)
                + " set to " + readEditValue(item, args[0].toLowerCase(Locale.ROOT)));
        GravityGun.manager.updateGravityGun(item, target);
    }

    private String readEditValue(ItemStack item, String key) {
        GravityGunSettings.Values values = GravityGun.gravityGunSettings.read(item);
        return switch (key) {
            case "grab-range" -> Double.toString(values.grabRange());
            case "grab-cooldown" -> Double.toString(values.grabCooldown());
            case "pull-range" -> Double.toString(values.pullRange());
            case "pull-force" -> Double.toString(values.pullForce());
            case "hold-min" -> Double.toString(values.holdMin());
            case "hold-max" -> Double.toString(values.holdMax());
            case "hold-step" -> Double.toString(values.holdStep());
            case "hold-max-time" -> Double.toString(values.holdMaxTime());
            case "hold-interpolation" -> Integer.toString(values.holdInterpolation());
            case "rotation-sensitivity" -> Double.toString(values.rotationSensitivity());
            case "rotation-camera-lock-interval" -> Integer.toString(values.rotationLockInterval());
            case "rotation-mode" -> values.rotationMode().name();
            case "rotation-gizmo" -> Boolean.toString(values.rotationGizmoEnabled());
            case "display-items" -> Boolean.toString(values.displayItems());
            case "launch-power" -> Double.toString(values.launchPower());
            case "momentum-enabled" -> Boolean.toString(values.momentumEnabled());
            case "momentum-multiplier" -> Double.toString(values.momentumMultiplier());
            case "momentum-max-speed" -> Double.toString(values.momentumMaxSpeed());
            case "effects" -> Boolean.toString(values.effects());
            case "allow-entities" -> Boolean.toString(values.allowEntities());
            case "allow-players" -> Boolean.toString(values.allowPlayers());
            case "allow-blocks" -> Boolean.toString(values.allowBlocks());
            default -> "unknown";
        };
    }

    private void printConfigHelp(CommandSender sender) {
        sender.sendMessage("<gold>Gravity Gun configuration:</gold>");
        sender.sendMessage("/gg config <key> [value]");
        sender.sendMessage("Keys: " + String.join(", ", configSpecs().keySet()));
        sender.sendMessage("Use /gg reload to reload config.yml.");
    }

    private Map<String, SettingSpec> configSpecs() {
        Map<String, SettingSpec> specs = new LinkedHashMap<>();
        specs.put("grab-range", SettingSpec.number("mechanics.grab.range", 1.0, 64.0));
        specs.put("grab-cooldown", SettingSpec.number("mechanics.grab.cooldown", 0.0, 10.0));
        specs.put("pull-range", SettingSpec.number("mechanics.pull.range", 1.0, 64.0));
        specs.put("pull-force", SettingSpec.number("mechanics.pull.force", 0.0, 5.0));
        specs.put("hold-min", SettingSpec.number("mechanics.hold.distance.min", 0.5, 32.0));
        specs.put("hold-max", SettingSpec.number("mechanics.hold.distance.max", 1.0, 32.0));
        specs.put("hold-step", SettingSpec.number("mechanics.hold.distance.step", 0.1, 5.0));
        specs.put("hold-max-time", SettingSpec.number("mechanics.hold.max-time", 0.0, 3600.0));
        specs.put("hold-interpolation", SettingSpec.number("mechanics.hold.display-interpolation-duration", 0.0, 59.0));
        specs.put("rotation-mode", SettingSpec.choice("mechanics.hold.rotation.mode", "LOCKED", "FREE_LOOK", "DISABLED"));
        specs.put("rotation-sensitivity", SettingSpec.number("mechanics.hold.rotation.sensitivity", 0.1, 2.0));
        specs.put("rotation-camera-lock-interval", SettingSpec.number("mechanics.hold.rotation.camera-lock-interval", 1.0, 5.0));
        specs.put("rotation-gizmo", SettingSpec.bool("mechanics.hold.rotation.gizmo.enabled"));
        specs.put("display-items", SettingSpec.bool("mechanics.hold.display-items.enabled"));
        specs.put("launch-power", SettingSpec.number("mechanics.launch.power", 0.0, 10.0));
        specs.put("momentum-enabled", SettingSpec.bool("mechanics.release.momentum.enabled"));
        specs.put("momentum-multiplier", SettingSpec.number("mechanics.release.momentum.multiplier", 0.0, 3.0));
        specs.put("momentum-max-speed", SettingSpec.number("mechanics.release.momentum.max-speed", 0.0, 4.0));
        specs.put("effects", SettingSpec.bool("effects.enabled"));
        specs.put("allow-entities", SettingSpec.bool("limits.entities.allow-grab"));
        specs.put("allow-players", SettingSpec.bool("limits.entities.allow-grab-players"));
        specs.put("allow-blocks", SettingSpec.bool("limits.blocks.allow-grab"));
        specs.put("attachments-blocks", SettingSpec.bool("mechanics.attachments.blocks.enabled"));
        specs.put("attachments-chests", SettingSpec.bool("mechanics.attachments.chests.enabled"));
        specs.put("language", SettingSpec.string("language"));
        return specs;
    }

    private void readConfig(CommandSender sender, String key) {
        SettingSpec spec = configSpecs().get(key.toLowerCase(Locale.ROOT));
        if (spec == null) {
            sender.sendMessage("Unknown setting '" + key + "'. Available: "
                    + String.join(", ", configSpecs().keySet()));
            return;
        }
        Object value = plugin.getConfig().get(spec.path);
        sender.sendMessage("[GG] " + key.toLowerCase(Locale.ROOT) + ": "
                + (value == null ? "<unset>" : value));
    }

    private void writeConfig(CommandSender sender, String key, String rawValue) {
        SettingSpec spec = configSpecs().get(key.toLowerCase(Locale.ROOT));
        if (spec == null) {
            sender.sendMessage("Unknown setting '" + key + "'. Available: "
                    + String.join(", ", configSpecs().keySet()));
            return;
        }
        if (!setYamlValue(sender, (YamlConfiguration) plugin.getConfig(), spec, rawValue)) return;
        plugin.saveConfig();
        plugin.reload();
        sender.sendMessage("[GG] " + key.toLowerCase(Locale.ROOT) + " set to "
                + plugin.getConfig().get(spec.path));
    }

    private boolean setYamlValue(CommandSender sender, YamlConfiguration config, SettingSpec spec, String raw) {
        if (spec.choices != null) {
            String value = raw.toUpperCase(Locale.ROOT);
            if (!Arrays.asList(spec.choices).contains(value)) {
                sender.sendMessage("Valid values: " + String.join(", ", spec.choices));
                return false;
            }
            config.set(spec.path, value);
            return true;
        }
        if (spec.numeric) {
            try {
                double value = Double.parseDouble(raw);
                if (!Double.isFinite(value) || value < spec.min || value > spec.max) {
                    sender.sendMessage("Value must be between " + spec.min + " and " + spec.max);
                    return false;
                }
                config.set(spec.path, value);
                return true;
            } catch (NumberFormatException exception) {
                sender.sendMessage("Invalid number: " + raw);
                return false;
            }
        }
        if (spec.bool && (raw.equalsIgnoreCase("true") || raw.equalsIgnoreCase("false"))) {
            config.set(spec.path, Boolean.parseBoolean(raw));
            return true;
        }
        if (spec.bool) {
            sender.sendMessage("Use true or false.");
            return false;
        }
        if (raw.isBlank() || !raw.matches("[a-zA-Z0-9_-]+")) {
            sender.sendMessage("Value must contain only letters, numbers, underscores, and hyphens.");
            return false;
        }
        config.set(spec.path, raw.toLowerCase(Locale.ROOT));
        return true;
    }

    public List<String> suggest(CommandSender sender, String[] args) {
        if (args.length == 1) {
            return filter(List.of("help", "reload", "give", "fix", "edit", "config", "debug"), args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("edit") && !(sender instanceof Player)) {
            return filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("edit")) {
            List<String> keys = new ArrayList<>(EDIT_SPECS.keySet());
            keys.add("reset");
            return filter(keys, args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("edit") && !(sender instanceof Player)) {
            return filter(new ArrayList<>(EDIT_SPECS.keySet()), args[2]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("config")) {
            return filter(new ArrayList<>(configSpecs().keySet()), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            return filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("fix")) {
            return filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("debug")) {
            return filter(List.of("place_all_rotation_blocks", "place_all_falling_visual_blocks"), args[1]);
        }
        return List.of();
    }

    private List<String> filter(List<String> values, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        return values.stream().filter(value -> value.toLowerCase(Locale.ROOT).startsWith(lower)).collect(Collectors.toList());
    }

    private record SettingSpec(String path, boolean numeric, double min, double max, boolean bool,
                               String[] choices) {
        static SettingSpec number(String path, double min, double max) {
            return new SettingSpec(path, true, min, max, false, null);
        }
        static SettingSpec bool(String path) {
            return new SettingSpec(path, false, 0, 0, true, null);
        }
        static SettingSpec choice(String path, String... choices) {
            return new SettingSpec(path, false, 0, 0, false, choices);
        }
        static SettingSpec string(String path) {
            return new SettingSpec(path, false, 0, 0, false, null);
        }
    }
}

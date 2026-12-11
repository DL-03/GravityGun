package me.dl.GravityGun;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.CompletableFuture;

public class UpdateChecker implements Listener {
    private final LanguageManager lang;

    private final JavaPlugin plugin;
    private final String currentVersion;
    private final String githubRepo;
    private final GitHubVersionClient githubClient;

    private volatile String latestVersion = null;
    private volatile GitHubVersionClient.Source latestSource = GitHubVersionClient.Source.RELEASE;
    private volatile boolean isUpdateAvailable = false;

    public UpdateChecker(JavaPlugin plugin, String githubRepo) {
        this.plugin = plugin;
        this.plugin.getServer().getPluginManager().registerEvents(this, this.plugin);
        lang = GravityGun.langManager;
        this.currentVersion = plugin.getDescription().getVersion();
        this.githubRepo = githubRepo;
        this.githubClient = new GitHubVersionClient(githubRepo);
    }

    /**
     * Запускает асинхронную проверку версии.
     * Не блокирует основной поток сервера!
     */
    public void checkForUpdates() {
        CompletableFuture.runAsync(() -> {
            try {
                GitHubVersionClient.LatestVersion latest = githubClient.fetchLatestVersion();

                this.latestVersion = latest.version();
                this.latestSource = latest.source();

                // Сравниваем версии
                this.isUpdateAvailable = VersionResolver.isNewerVersion(currentVersion, latestVersion);

                // Выводим результат в консоль
                if (plugin.isEnabled()) {
                    Bukkit.getScheduler().runTask(plugin, this::logResultToConsole);
                }
            } catch (GitHubVersionClient.VersionLookupException e) {
                logLookupError(e);
            } catch (Exception e) {
                logUnexpectedError(e);
            }
        });
    }

    private void logLookupError(GitHubVersionClient.VersionLookupException exception) {
        if (!plugin.isEnabled()) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (exception.tagMissing()) {
                Bukkit.getConsoleSender().sendMessage(lang.getMessage(Bukkit.getConsoleSender(), "message.update-checker.tag-not-found",
                        "[GG] UpdateChecker couldn't find the version tag in the GitHub response."));
            } else {
                Bukkit.getConsoleSender().sendMessage(lang.getMessage(Bukkit.getConsoleSender(), "message.update-checker.unsecceed-tag-check",
                        "[GG] UpdateChecker Unable to check for updates. GitHub response code: <code>",
                        Placeholder.parsed("code", String.valueOf(exception.statusCode()))));
            }
        });
    }

    private void logUnexpectedError(Exception exception) {
        if (!plugin.isEnabled()) return;
        Bukkit.getScheduler().runTask(plugin, () -> Bukkit.getConsoleSender().sendMessage(
                lang.getMessage(Bukkit.getConsoleSender(), "message.update-checker.error-while-checking-updates",
                        "[GG] UpdateChecker Error while checking for updates: <message>",
                        Placeholder.parsed("message",
                                exception.getMessage() == null ? exception.getClass().getSimpleName()
                                        : exception.getMessage()))));
    }

    private void logResultToConsole() {
        if (isUpdateAvailable) {
            Bukkit.getConsoleSender().sendMessage(lang.getMessage(Bukkit.getConsoleSender(), "message.update-checker.update-available", "[GG] Update Available <current-version> -> <new-version> | <link>", Placeholder.parsed("current-version", currentVersion), Placeholder.parsed("new-version", latestVersion), Placeholder.parsed("link", latestLink())));
        } else {
            Bukkit.getConsoleSender().sendMessage(lang.getMessage(Bukkit.getConsoleSender(), "message.update-checker.no-updates", "[GG] No updates available <current-version>", Placeholder.parsed("current-version", currentVersion)));
        }
    }

    private String latestLink() {
        String section = latestSource == GitHubVersionClient.Source.TAG ? "tags" : "releases";
        return "https://github.com/" + githubRepo + "/" + section;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        // Если доступно обновление и зашедший игрок имеет права администратора или является оператором сервера
        if (isUpdateAvailable && (player.hasPermission("gravity-gun.admin") || player.isOp())) {
            // Отправляем красивое сообщение в чат через 3 секунды после входа

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline()) return;
                player.sendMessage(lang.getMessage(player, "message.update-checker.update-available", "[GG] Update Available <current-version> -> <new-version> | <link>", Placeholder.parsed("current-version", currentVersion), Placeholder.parsed("new-version", latestVersion), Placeholder.parsed("link", latestLink())));
            }, 60L); // 60 тиков = 3 секунды delay
        }
    }
}
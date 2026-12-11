package net.okocraft.zihou;

import com.google.inject.Inject;
import com.mojang.brigadier.Command;
import com.velocitypowered.api.command.BrigadierCommand;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

public class ZihouVelocity {

    private final ProxyServer server;
    private final Logger logger;
    private final Path dataDirectory;

    private static final Duration ANNOUNCE_WINDOW = Duration.ofMinutes(1);

    private final AtomicReference<Zihou> zihouRef = new AtomicReference<>(Zihou.create(ZihouConfig.DEFAULT));
    // The start of the latest hour seen by tick(). Each hour is announced at most once.
    private final AtomicReference<Instant> lastHourRef = new AtomicReference<>();

    @Inject
    public ZihouVelocity(@NotNull ProxyServer server, @NotNull Logger logger,
                         @DataDirectory Path dataDirectory) {
        this.server = server;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
    }

    @Subscribe
    public void onEnable(ProxyInitializeEvent ignored) {
        ZihouConfig config = ZihouConfig.DEFAULT;
        try {
            config = ZihouConfig.loadFromYaml(this.dataDirectory.resolve("config.yml"));
        } catch (IOException e) {
            this.logger.error("Could not load config.yml: {}", e.getMessage());
        }

        if (config.tryParseTimezoneId() == null) {
            this.logger.warn("Could not parse timezone id: {}", config.timezoneId());
        }

        this.zihouRef.set(Zihou.create(config));
        this.server.getScheduler().buildTask(this, this::tick).repeat(Duration.ofSeconds(1)).schedule();
        this.registerCommand();
    }

    @Subscribe
    public void onDisable(ProxyShutdownEvent ignored) {
        this.server.getScheduler().tasksByPlugin(this).forEach(ScheduledTask::cancel);
    }

    private void registerCommand() {
        BrigadierCommand command = this.createCommand();
        CommandMeta meta = this.server.getCommandManager().metaBuilder(command).plugin(this).build();
        this.server.getCommandManager().register(meta, command);
    }

    private BrigadierCommand createCommand() {
        return new BrigadierCommand(
            BrigadierCommand.literalArgumentBuilder("zihou")
                .requires(source -> source.hasPermission("zihou.command"))
                .then(
                    BrigadierCommand.literalArgumentBuilder("reload")
                        .executes(context -> {
                            ZihouConfig config;
                            try {
                                config = ZihouConfig.loadFromYaml(this.dataDirectory.resolve("config.yml"));
                            } catch (IOException e) {
                                context.getSource().sendMessage(Component.text("Zihou: Failed to reload config.yml: " + e.getMessage(), NamedTextColor.RED));
                                return 0;
                            }

                            if (config.tryParseTimezoneId() == null) {
                                context.getSource().sendMessage(Component.text("Zihou: Could not parse timezone id: " + config.timezoneId(), NamedTextColor.YELLOW));
                                return 0;
                            }

                            this.zihouRef.set(Zihou.create(config));
                            context.getSource().sendMessage(Component.text("Zihou: config.yml reloaded", NamedTextColor.GRAY));
                            return Command.SINGLE_SUCCESS;
                        })
                )
                .then(
                    BrigadierCommand.literalArgumentBuilder("test")
                        .executes(context -> {
                            this.zihouRef.get().announceNow(context.getSource());
                            return Command.SINGLE_SUCCESS;
                        })
                )
                .executes(context -> {
                    context.getSource().sendMessage(Component.text("Usage: /zihou reload | /zihou test", NamedTextColor.GRAY));
                    return Command.SINGLE_SUCCESS;
                })
        );
    }

    private void tick() {
        Zihou zihou = this.zihouRef.get();
        Instant hour = zihou.currentHourStart();
        if (hour == null) {
            return;
        }

        Instant last = this.lastHourRef.getAndAccumulate(hour, (prev, cur) -> prev == null || cur.isAfter(prev) ? cur : prev);
        boolean isNewHour = last == null || hour.isAfter(last);
        // Do not announce an hour that began long ago (e.g. right after startup or a timezone change).
        boolean justStarted = Duration.between(hour, zihou.clock().instant()).compareTo(ANNOUNCE_WINDOW) < 0;
        if (isNewHour && justStarted) {
            zihou.announce(this.server, hour);
        }
    }
}

package net.okocraft.zihou;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.Nullable;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAccessor;
import java.util.function.Function;

public record Zihou(Clock clock, Function<TemporalAccessor, Component> toMessage) {

    public static Zihou create(ZihouConfig config) {
        ZoneId zoneId = config.tryParseTimezoneId();
        return new Zihou(
            zoneId == null ? Clock.systemDefaultZone() : Clock.system(zoneId),
            config::createMessageComponent
        );
    }

    /**
     * Returns the instant at which the current local hour started.
     *
     * @return the start of the current hour, or {@code null} if this hour did not start on the hour
     * because of a DST transition (e.g. local 02:30 right after a 02:00 -> 02:30 shift)
     */
    public @Nullable Instant currentHourStart() {
        ZonedDateTime now = ZonedDateTime.now(this.clock);
        LocalDateTime hour = now.toLocalDateTime().truncatedTo(ChronoUnit.HOURS);
        return now.getZone().getRules().isValidOffset(hour, now.getOffset()) ? hour.toInstant(now.getOffset()) : null;
    }

    public void announce(Audience audience, Instant hourStart) {
        audience.sendMessage(this.toMessage.apply(LocalDateTime.ofInstant(hourStart, this.clock.getZone())));
    }

    public void announceNow(Audience audience) {
        audience.sendMessage(this.toMessage.apply(LocalDateTime.now(this.clock)));
    }
}

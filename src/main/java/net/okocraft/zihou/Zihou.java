package net.okocraft.zihou;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAccessor;
import java.time.zone.ZoneRules;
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
     * Sends the announcement for the given hour boundary.
     *
     * @param audience the audience to send to
     * @param target   the instant this announcement is for, as returned by {@link #nextAnnouncementAfter(Instant)}
     */
    public void announce(Audience audience, Instant target) {
        audience.sendMessage(this.toMessage.apply(LocalDateTime.ofInstant(target, this.clock.getZone())));
    }

    public void announceNow(Audience audience) {
        audience.sendMessage(this.toMessage.apply(LocalDateTime.now(this.clock)));
    }

    public Instant now() {
        return this.clock.instant();
    }

    public Duration calculateTaskDelay() {
        Instant now = this.clock.instant();
        return Duration.between(now, this.nextAnnouncementAfter(now));
    }

    /**
     * Returns the first local hour boundary strictly after {@code after}.
     *
     * @param after the instant to search from
     * @return the next instant to announce
     */
    public Instant nextAnnouncementAfter(Instant after) {
        ZoneId zone = this.clock.getZone();
        ZoneRules rules = zone.getRules();

        LocalDateTime candidate = LocalDateTime.ofInstant(after, zone).truncatedTo(ChronoUnit.HOURS);

        while (true) {
            for (ZoneOffset offset : rules.getValidOffsets(candidate)) { // empty if the local hour is in a DST gap
                Instant instant = candidate.toInstant(offset);
                if (instant.isAfter(after)) {
                    return instant;
                }
            }
            candidate = candidate.plusHours(1);
        }
    }

}

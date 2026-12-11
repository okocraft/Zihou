package net.okocraft.zihou;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAccessor;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

class ZihouTest {

    @ParameterizedTest
    @MethodSource("currentHourStartTestCases")
    void currentHourStart(CurrentHourStartTestCase testCase) {
        Zihou zihou = new Zihou(Clock.fixed(testCase.now, testCase.zone), _ -> Component.empty());
        Assertions.assertEquals(testCase.expected, zihou.currentHourStart());
    }

    private record CurrentHourStartTestCase(ZoneId zone, Instant now, Instant expected) {
        @Override
        public String toString() {
            return this.zone + " " + this.now.atZone(this.zone) + " -> " + (this.expected == null ? null : this.expected.atZone(this.zone));
        }
    }

    private static Stream<CurrentHourStartTestCase> currentHourStartTestCases() {
        return Stream.concat(fixedOffsetTestCases(), dstTestCases());
    }

    private static Stream<CurrentHourStartTestCase> fixedOffsetTestCases() {
        return Stream.of(
                ZoneOffset.UTC,
                ZoneId.of("Australia/Adelaide"),
                ZoneId.of("Asia/Kathmandu"),
                ZoneId.of("Asia/Tokyo")
            )
            .flatMap(zone -> {
                Instant three = LocalDateTime.of(2025, 1, 2, 3, 0, 0).atZone(zone).toInstant();
                return Stream.of(
                    new CurrentHourStartTestCase(zone, three.minusSeconds(1), three.minusSeconds(3600)),
                    new CurrentHourStartTestCase(zone, three, three),
                    new CurrentHourStartTestCase(zone, three.plusSeconds(1), three),
                    new CurrentHourStartTestCase(zone, three.plusSeconds(3599), three)
                );
            });
    }

    private static Stream<CurrentHourStartTestCase> dstTestCases() {
        ZoneId lordHowe = ZoneId.of("Australia/Lord_Howe");
        ZoneId newYork = ZoneId.of("America/New_York");
        return Stream.of(
            // Australia/Lord_Howe: 2026-10-04 02:00 +10:30 -> 02:30 +11:00 (local 02:00 does not exist)
            new CurrentHourStartTestCase(lordHowe, Instant.parse("2026-10-03T15:29:00Z"), Instant.parse("2026-10-03T14:30:00Z")), // local 01:59 +10:30 -> 01:00 +10:30
            new CurrentHourStartTestCase(lordHowe, Instant.parse("2026-10-03T15:30:00Z"), null), // local 02:30 +11:00: the hour did not start on the hour
            new CurrentHourStartTestCase(lordHowe, Instant.parse("2026-10-03T16:00:00Z"), Instant.parse("2026-10-03T16:00:00Z")), // local 03:00 +11:00
            // Australia/Lord_Howe: 2026-04-05 02:00 +11:00 -> 01:30 +10:30 (local 01:30-01:59 occurs twice)
            new CurrentHourStartTestCase(lordHowe, Instant.parse("2026-04-04T14:45:00Z"), Instant.parse("2026-04-04T14:00:00Z")), // local 01:45 +11:00 -> 01:00 +11:00
            new CurrentHourStartTestCase(lordHowe, Instant.parse("2026-04-04T15:15:00Z"), null), // local 01:45 +10:30: local 01:00 +10:30 never existed
            // America/New_York: 2026-11-01 02:00 -04:00 -> 01:00 -05:00 (local 01:00 occurs twice)
            new CurrentHourStartTestCase(newYork, Instant.parse("2026-11-01T05:30:00Z"), Instant.parse("2026-11-01T05:00:00Z")), // local 01:30 -04:00 -> 01:00 -04:00
            new CurrentHourStartTestCase(newYork, Instant.parse("2026-11-01T06:30:00Z"), Instant.parse("2026-11-01T06:00:00Z")) // local 01:30 -05:00 -> 01:00 -05:00
        );
    }

    @Test
    void announceUsesHourStart() {
        ZoneId zone = ZoneId.of("Asia/Tokyo");
        Instant hourStart = LocalDateTime.of(2025, 1, 2, 3, 0, 0).atZone(zone).toInstant();
        // The clock is past the hour start, as when the tick runs slightly late.
        Clock clock = Clock.fixed(hourStart.plusMillis(900), zone);
        AtomicReference<TemporalAccessor> rendered = new AtomicReference<>();
        Zihou zihou = new Zihou(clock, time -> {
            rendered.set(time);
            return Component.empty();
        });

        zihou.announce(Audience.empty(), hourStart);

        Assertions.assertEquals(LocalDateTime.of(2025, 1, 2, 3, 0, 0), rendered.get());
    }
}

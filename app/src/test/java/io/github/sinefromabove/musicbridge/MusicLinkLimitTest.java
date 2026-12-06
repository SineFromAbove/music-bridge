package io.github.sinefromabove.musicbridge;

import java.time.Instant;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class MusicLinkLimitTest {
    @Test public void monthlyQuotaResumesOnFirstOfNextMonth() {
        Instant now = Instant.parse("2026-12-30T21:15:00Z");
        assertEquals(Instant.parse("2027-01-01T00:00:00Z").toEpochMilli(), PersonalKey.retryTime(now, null));
    }

    @Test public void shortRateLimitDoesNotBlockForTheMonth() {
        Instant now = Instant.parse("2026-12-30T21:15:00Z");
        assertEquals(now.plusSeconds(60).toEpochMilli(), PersonalKey.retryTime(now, "60"));
        assertEquals(now.plusSeconds(1).toEpochMilli(), PersonalKey.retryTime(now, "1"));
    }
}

package io.github.sinefromabove.musicbridge;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static io.github.sinefromabove.musicbridge.SetupState.Step.*;

public class SetupStateTest {
    @Test public void revokedAccessReturnsToAndroidPermission() {
        assertEquals(ACCESS, SetupState.next(true, false, true, true, true));
    }
    @Test public void previousOptInOffersExpandedRecognitionOnce() {
        assertEquals(METADATA, SetupState.next(true, true, true, true, false));
        assertEquals(METADATA, SetupState.next(true, true, true, false, false));
        assertEquals(READY, SetupState.next(true, true, true, true, true));
    }
    @Test public void decliningMetadataDoesNotTrapUserInSetup() {
        assertEquals(READY, SetupState.next(true, true, false, true, true));
        assertEquals(METADATA, SetupState.next(true, true, false, false, true));
    }
    @Test public void previousOptOutIsRespectedAfterUpgrade() {
        assertEquals(READY, SetupState.next(true, true, false, true, false));
    }
    @Test public void removedAmazonAppOverridesPreviousSetup() {
        assertEquals(INSTALL, SetupState.next(false, true, true, true, true));
    }
}

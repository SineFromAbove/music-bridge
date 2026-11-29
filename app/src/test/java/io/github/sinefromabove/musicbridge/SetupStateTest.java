package io.github.sinefromabove.musicbridge;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static io.github.sinefromabove.musicbridge.SetupState.Step.*;

public class SetupStateTest {
    @Test public void revokedAccessOverridesAnOldConnectedSession() {
        assertEquals(ACCESS, SetupState.next(true, false, true, true, true));
    }
    @Test public void upgradePreservesExistingExplicitMetadataConsent() {
        assertEquals(READY, SetupState.next(true, true, true, false, true));
    }
    @Test public void decliningMetadataDoesNotTrapUserInSetup() {
        assertEquals(READY, SetupState.next(true, true, false, true, true));
        assertEquals(METADATA, SetupState.next(true, true, false, false, true));
    }
    @Test public void lostAmazonSessionRequiresANewStartRatherThanStaleReady() {
        assertEquals(AMAZON, SetupState.next(true, true, true, true, false));
    }
    @Test public void removedAmazonAppOverridesPreviousSetup() {
        assertEquals(INSTALL, SetupState.next(false, true, true, true, true));
    }
}

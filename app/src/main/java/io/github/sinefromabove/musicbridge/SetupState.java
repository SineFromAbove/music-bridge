package io.github.sinefromabove.musicbridge;

/** The next useful action, derived from real prerequisites rather than a saved "ready" flag. */
final class SetupState {
    enum Step { INSTALL, ACCESS, METADATA, AMAZON, READY }

    static Step next(boolean installed, boolean access, boolean metadataEnabled,
                     boolean metadataChoiceMade, boolean sessionAvailable) {
        if (!installed) return Step.INSTALL;
        if (!access) return Step.ACCESS;
        // Preserve an existing explicit opt-in when upgrading from the earlier beta.
        if (!metadataEnabled && !metadataChoiceMade) return Step.METADATA;
        if (!sessionAvailable) return Step.AMAZON;
        return Step.READY;
    }
}

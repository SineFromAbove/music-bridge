package io.github.sinefromabove.musicbridge;

/** The next useful action, derived from real prerequisites rather than a saved "ready" flag. */
final class SetupState {
    enum Step { INSTALL, ACCESS, METADATA, READY }

    static Step next(boolean installed, boolean access, boolean metadataEnabled,
                     boolean metadataChoiceMade, boolean structuredChoiceMade) {
        if (!installed) return Step.INSTALL;
        if (!access) return Step.ACCESS;
        // A previous opt-in covered incomplete searches only. Offer the expanded scope once.
        if (metadataEnabled ? !structuredChoiceMade : !metadataChoiceMade) return Step.METADATA;
        return Step.READY;
    }
}

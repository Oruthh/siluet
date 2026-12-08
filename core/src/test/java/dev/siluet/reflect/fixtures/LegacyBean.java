package dev.siluet.reflect.fixtures;

import dev.siluet.security.annotation.SiluetModel;

/**
 * Badly named Java bean: the field is called {@code isEnabled} and so is its getter.
 * Before #7 it was reachable as {@code isEnabled} (field rule); that name must keep working,
 * and the same method must NOT additionally become reachable as {@code enabled}.
 */
@SiluetModel
public class LegacyBean {
    private final boolean isEnabled = true;

    public boolean isEnabled() { return isEnabled; }
}

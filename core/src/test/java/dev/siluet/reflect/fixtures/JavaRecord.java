package dev.siluet.reflect.fixtures;

import dev.siluet.security.annotation.SiluetModel;

/**
 * Record components are exposed through their accessors; other methods are not.
 */
@SiluetModel
public record JavaRecord(String title, int quantity) {
    public String summary() { return title + " x" + quantity; }
}

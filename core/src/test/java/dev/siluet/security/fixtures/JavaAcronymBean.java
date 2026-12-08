package dev.siluet.security.fixtures;

import dev.siluet.security.annotation.SiluetIgnore;
import dev.siluet.security.annotation.SiluetModel;

@SiluetModel
public class JavaAcronymBean {
    @SiluetIgnore
    private final String url = "https://internal.example/admin";

    @SiluetIgnore
    private final boolean xSecret = true;

    public String getURL() { return url; }

    public boolean isXSecret() { return xSecret; }
}

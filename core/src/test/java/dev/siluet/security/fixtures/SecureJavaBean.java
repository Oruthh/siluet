package dev.siluet.security.fixtures;

import dev.siluet.security.annotation.SiluetIgnore;
import dev.siluet.security.annotation.SiluetModel;

@SiluetModel
public class SecureJavaBean {
    public String getLogin() { return "john"; }

    @SiluetIgnore
    public String getApiKey() { return "api-key"; }
}

package dev.siluet.security.fixtures;

import dev.siluet.security.annotation.SiluetIgnore;
import dev.siluet.security.annotation.SiluetModel;

@SiluetModel
public record JavaAccount(String login, @SiluetIgnore String token) {
}

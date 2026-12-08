package dev.siluet.global

import dev.siluet.security.annotation.SiluetModel

@SiluetModel
internal class GlobalObjects(
    val localization: LocalizationInfo
) {
    override fun toString(): String {
        return ""
    }
}

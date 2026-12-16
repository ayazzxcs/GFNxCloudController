package com.example.controller

enum class CloudService(
    val id: String,
    val displayName: String,
    val shortName: String,
    val homeUrl: String,
    val pingUrl: String,
    val requiresDesktopMode: Boolean,
    val hideControllerByDefault: Boolean = false,
    val injectVirtualGamepad: Boolean = true
) {
    XBOX_CLOUD(
        id = "xbox",
        displayName = "Xbox Cloud Gaming",
        shortName = "xCloud",
        homeUrl = "https://www.xbox.com/play",
        pingUrl = "https://www.xbox.com",
        requiresDesktopMode = false,
        hideControllerByDefault = false,
        injectVirtualGamepad = true
    ),
    WARPLAY_CLOUD(
        id = "warplay",
        displayName = "Warplay Cloud",
        shortName = "Warplay",
        homeUrl = "https://warplay.cloud",
        pingUrl = "https://warplay.cloud",
        requiresDesktopMode = true,
        hideControllerByDefault = false,
        injectVirtualGamepad = true
    ),
    GEFORCE_NOW_PC(
        id = "gfn_pc",
        displayName = "GeForce NOW (PC)",
        shortName = "GFN PC",
        homeUrl = "https://play.geforcenow.com",
        pingUrl = "https://play.geforcenow.com",
        requiresDesktopMode = true,
        hideControllerByDefault = false,
        injectVirtualGamepad = true
    );

    companion object {
        fun fromId(id: String?): CloudService {
            return entries.firstOrNull { it.id == id } ?: XBOX_CLOUD
        }
    }
}

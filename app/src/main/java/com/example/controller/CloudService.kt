package com.example.controller

enum class CloudService(
    val id: String,
    val displayName: String,
    val shortName: String,
    val homeUrl: String,
    val pingUrl: String,
    val requiresDesktopMode: Boolean
) {
    XBOX_CLOUD(
        id = "xbox",
        displayName = "Xbox Cloud Gaming",
        shortName = "xCloud",
        homeUrl = "https://www.xbox.com/play",
        pingUrl = "https://www.xbox.com",
        requiresDesktopMode = false
    ),
    WARPLAY_CLOUD(
        id = "warplay",
        displayName = "Warplay Cloud",
        shortName = "Warplay",
        homeUrl = "https://warplay.cloud",
        pingUrl = "https://warplay.cloud",
        requiresDesktopMode = true
    );

    companion object {
        fun fromId(id: String?): CloudService {
            return entries.firstOrNull { it.id == id } ?: XBOX_CLOUD
        }
    }
}

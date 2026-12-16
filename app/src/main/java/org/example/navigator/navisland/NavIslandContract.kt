package org.example.navigator.navisland

object NavIslandContract {
    const val ISLAND_PACKAGE = "com.example.navlive"

    const val ACTION_UPDATE          = "dev.liveactivity.NAV_UPDATE"
    const val ACTION_STOP_FROM_NAV   = "dev.liveactivity.NAV_STOP_FROM_NAV"
    const val ACTION_NAV_FOREGROUND  = "dev.liveactivity.NAV_FOREGROUND"
    const val ACTION_NAV_BACKGROUND  = "dev.liveactivity.NAV_BACKGROUND"

    const val ACTION_MUTE_FROM_ISLAND = "dev.liveactivity.NAV_MUTE"
    const val ACTION_STOP_FROM_ISLAND = "dev.liveactivity.NAV_STOP"
    const val ACTION_MUTED_ACK        = "dev.liveactivity.NAV_MUTED_STATE"

    const val PREFS     = "nav_controls"
    const val KEY_MUTED = "muted"
}
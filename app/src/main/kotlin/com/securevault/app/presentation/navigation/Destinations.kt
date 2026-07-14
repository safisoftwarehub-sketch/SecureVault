package com.securevault.app.presentation.navigation

object Destinations {
    const val AUTH = "auth"
    const val PIN_SETUP = "pin_setup"
    const val DECOY_PIN_SETUP = "decoy_pin_setup"
    const val VAULT = "vault"
    const val SETTINGS = "settings"
    const val VIEWER = "viewer/{mediaId}"
    fun viewer(mediaId: Long) = "viewer/$mediaId"
}

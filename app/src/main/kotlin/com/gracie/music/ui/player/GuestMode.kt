/**
 * Gracie Music
 * Invitado de Escuchar juntos: no controla la reproducción, solo puede silenciar.
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.gracie.music.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.gracie.music.LocalListenTogetherManager
import com.gracie.music.listentogether.RoomRole

@Composable
fun rememberIsListenTogetherGuest(): Boolean {
    val manager = LocalListenTogetherManager.current ?: return false
    val role by manager.role.collectAsState()
    return role == RoomRole.GUEST
}

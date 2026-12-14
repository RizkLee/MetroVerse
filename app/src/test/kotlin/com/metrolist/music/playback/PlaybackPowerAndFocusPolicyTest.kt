/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.playback

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.media3.common.Player
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackPowerAndFocusPolicyTest {
    @Test
    fun `cast wakelocks stay held only while casting is playing or buffering`() {
        assertFalse(shouldHoldCastWakeLocks(isCasting = false, isPlaying = true, isBuffering = false))
        assertFalse(shouldHoldCastWakeLocks(isCasting = true, isPlaying = false, isBuffering = false))
        assertTrue(shouldHoldCastWakeLocks(isCasting = true, isPlaying = true, isBuffering = false))
        assertTrue(shouldHoldCastWakeLocks(isCasting = true, isPlaying = false, isBuffering = true))
        assertTrue(shouldHoldCastWakeLocks(isCasting = true, isPlaying = true, isBuffering = true))
    }

    @Test
    fun `bluetooth output device detection respects SDK capabilities`() {
        assertTrue(isBluetoothAudioOutputType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, Build.VERSION_CODES.O))
        assertTrue(isBluetoothAudioOutputType(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, Build.VERSION_CODES.O))
        assertFalse(isBluetoothAudioOutputType(AudioDeviceInfo.TYPE_WIRED_HEADSET, Build.VERSION_CODES.UPSIDE_DOWN_CAKE))

        assertFalse(isBluetoothAudioOutputType(AudioDeviceInfo.TYPE_HEARING_AID, Build.VERSION_CODES.O_MR1))
        assertTrue(isBluetoothAudioOutputType(AudioDeviceInfo.TYPE_HEARING_AID, Build.VERSION_CODES.P))

        assertFalse(isBluetoothAudioOutputType(AudioDeviceInfo.TYPE_BLE_HEADSET, Build.VERSION_CODES.R))
        assertTrue(isBluetoothAudioOutputType(AudioDeviceInfo.TYPE_BLE_HEADSET, Build.VERSION_CODES.S))
        assertTrue(isBluetoothAudioOutputType(AudioDeviceInfo.TYPE_BLE_SPEAKER, Build.VERSION_CODES.S))

        assertFalse(isBluetoothAudioOutputType(AudioDeviceInfo.TYPE_BLE_BROADCAST, Build.VERSION_CODES.S_V2))
        assertTrue(isBluetoothAudioOutputType(AudioDeviceInfo.TYPE_BLE_BROADCAST, Build.VERSION_CODES.TIRAMISU))
    }

    @Test
    fun `bluetooth connect resume requires paused local ready playback with setting enabled`() {
        assertTrue(
            shouldResumeOnBluetoothConnect(
                isRunning = true,
                settingEnabled = true,
                playbackState = Player.STATE_READY,
                playWhenReady = false,
                hasCurrentMediaItem = true,
                isCastingOrConnecting = false,
                isListenTogetherGuestLocked = false,
            ),
        )
        assertFalse(
            shouldResumeOnBluetoothConnect(
                isRunning = false,
                settingEnabled = true,
                playbackState = Player.STATE_READY,
                playWhenReady = false,
                hasCurrentMediaItem = true,
                isCastingOrConnecting = false,
                isListenTogetherGuestLocked = false,
            ),
        )
        assertFalse(
            shouldResumeOnBluetoothConnect(
                isRunning = true,
                settingEnabled = false,
                playbackState = Player.STATE_READY,
                playWhenReady = false,
                hasCurrentMediaItem = true,
                isCastingOrConnecting = false,
                isListenTogetherGuestLocked = false,
            ),
        )
        assertFalse(
            shouldResumeOnBluetoothConnect(
                isRunning = true,
                settingEnabled = true,
                playbackState = Player.STATE_BUFFERING,
                playWhenReady = false,
                hasCurrentMediaItem = true,
                isCastingOrConnecting = false,
                isListenTogetherGuestLocked = false,
            ),
        )
        assertFalse(
            shouldResumeOnBluetoothConnect(
                isRunning = true,
                settingEnabled = true,
                playbackState = Player.STATE_READY,
                playWhenReady = true,
                hasCurrentMediaItem = true,
                isCastingOrConnecting = false,
                isListenTogetherGuestLocked = false,
            ),
        )
        assertFalse(
            shouldResumeOnBluetoothConnect(
                isRunning = true,
                settingEnabled = true,
                playbackState = Player.STATE_READY,
                playWhenReady = false,
                hasCurrentMediaItem = false,
                isCastingOrConnecting = false,
                isListenTogetherGuestLocked = false,
            ),
        )
        assertFalse(
            shouldResumeOnBluetoothConnect(
                isRunning = true,
                settingEnabled = true,
                playbackState = Player.STATE_READY,
                playWhenReady = false,
                hasCurrentMediaItem = true,
                isCastingOrConnecting = true,
                isListenTogetherGuestLocked = false,
            ),
        )
        assertFalse(
            shouldResumeOnBluetoothConnect(
                isRunning = true,
                settingEnabled = true,
                playbackState = Player.STATE_READY,
                playWhenReady = false,
                hasCurrentMediaItem = true,
                isCastingOrConnecting = false,
                isListenTogetherGuestLocked = true,
            ),
        )
    }

    @Test
    fun `permanent audio focus loss clears auto resume intent while transient loss keeps it`() {
        assertFalse(shouldAutoResumeAfterAudioFocusLoss(AudioManager.AUDIOFOCUS_LOSS, wasPlaying = true))
        assertFalse(shouldAutoResumeAfterAudioFocusLoss(AudioManager.AUDIOFOCUS_LOSS, wasPlaying = false))
        assertTrue(shouldAutoResumeAfterAudioFocusLoss(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, wasPlaying = true))
        assertFalse(shouldAutoResumeAfterAudioFocusLoss(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, wasPlaying = false))
        assertTrue(shouldAutoResumeAfterAudioFocusLoss(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK, wasPlaying = true))
        assertFalse(shouldAutoResumeAfterAudioFocusLoss(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK, wasPlaying = false))
    }
}

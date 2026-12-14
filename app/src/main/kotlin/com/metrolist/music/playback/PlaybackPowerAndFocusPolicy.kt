/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.playback

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.media3.common.Player

internal fun shouldHoldCastWakeLocks(
    isCasting: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
): Boolean = isCasting && (isPlaying || isBuffering)

internal fun isBluetoothAudioOutputType(
    deviceType: Int,
    sdkInt: Int = Build.VERSION.SDK_INT,
): Boolean =
    deviceType == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
        deviceType == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
        (sdkInt >= Build.VERSION_CODES.P && deviceType == AudioDeviceInfo.TYPE_HEARING_AID) ||
        (
            sdkInt >= Build.VERSION_CODES.S &&
                (deviceType == AudioDeviceInfo.TYPE_BLE_HEADSET || deviceType == AudioDeviceInfo.TYPE_BLE_SPEAKER)
        ) ||
        (sdkInt >= Build.VERSION_CODES.TIRAMISU && deviceType == AudioDeviceInfo.TYPE_BLE_BROADCAST)

internal fun shouldResumeOnBluetoothConnect(
    isRunning: Boolean,
    settingEnabled: Boolean,
    playbackState: Int,
    playWhenReady: Boolean,
    hasCurrentMediaItem: Boolean,
    isCastingOrConnecting: Boolean,
    isListenTogetherGuestLocked: Boolean,
): Boolean =
    isRunning &&
        settingEnabled &&
        playbackState == Player.STATE_READY &&
        !playWhenReady &&
        hasCurrentMediaItem &&
        !isCastingOrConnecting &&
        !isListenTogetherGuestLocked

internal fun shouldAutoResumeAfterAudioFocusLoss(
    focusChange: Int,
    wasPlaying: Boolean,
): Boolean =
    when (focusChange) {
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK,
        -> wasPlaying
        else -> false
    }

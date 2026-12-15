package com.example.solar_alarm.broadcastReceiver

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import com.example.solar_alarm.R

class MusicControl private constructor(private var context: Context) {
    private var mediaPlayer: MediaPlayer? = null

    companion object {
        @Volatile
        private var INSTANCE: MusicControl? = null

        fun getInstance(context: Context): MusicControl {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: MusicControl(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    fun playMusic(context: Context) {
        stopMusic() // Stop any current playback first

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val player = MediaPlayer()
        try {
            val afd = context.resources.openRawResourceFd(R.raw.alarm)
            afd.use { descriptor ->
                player.setAudioAttributes(audioAttributes)
                player.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
            }
            player.isLooping = true
            player.prepare()
            player.start()
            mediaPlayer = player
        } catch (e: Exception) {
            Log.e("MusicControl", "Error playing alarm music", e)
            try {
                player.release()
            } catch (_: Exception) {}
            mediaPlayer = null
        }
    }

    fun stopMusic() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (e: Exception) {
            Log.e("MusicControl", "Error stopping music", e)
        } finally {
            mediaPlayer = null
        }
    }
}

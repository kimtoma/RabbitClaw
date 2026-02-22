package com.rabbitclaw.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

class AudioPlayer {

    private var audioTrack: AudioTrack? = null
    private var playbackThread: Thread? = null
    @Volatile
    private var isPlaying = false

    fun play(wavBytes: ByteArray, onComplete: () -> Unit) {
        stop()

        if (wavBytes.size < 44) {
            onComplete()
            return
        }

        val sampleRate = parseSampleRate(wavBytes)
        val channels = parseChannels(wavBytes)
        val bitsPerSample = parseBitsPerSample(wavBytes)
        val pcmData = wavBytes.copyOfRange(44, wavBytes.size)

        val channelConfig = if (channels == 2)
            AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val audioFormat = if (bitsPerSample == 8)
            AudioFormat.ENCODING_PCM_8BIT else AudioFormat.ENCODING_PCM_16BIT

        val bufferSize = AudioTrack.getMinBufferSize(sampleRate, channelConfig, audioFormat)

        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setChannelMask(channelConfig)
                    .setEncoding(audioFormat)
                    .build()
            )
            .setBufferSizeInBytes(bufferSize.coerceAtLeast(pcmData.size))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        audioTrack?.write(pcmData, 0, pcmData.size)
        audioTrack?.setNotificationMarkerPosition(pcmData.size / (bitsPerSample / 8 * channels))
        audioTrack?.setPlaybackPositionUpdateListener(
            object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(track: AudioTrack?) {
                    isPlaying = false
                    onComplete()
                }

                override fun onPeriodicNotification(track: AudioTrack?) {}
            }
        )

        isPlaying = true
        audioTrack?.play()
    }

    fun stop() {
        isPlaying = false
        try {
            audioTrack?.stop()
        } catch (_: IllegalStateException) {
        }
        audioTrack?.release()
        audioTrack = null
    }

    fun release() {
        stop()
    }

    private fun parseSampleRate(wav: ByteArray): Int {
        return readInt(wav, 24)
    }

    private fun parseChannels(wav: ByteArray): Int {
        return readShort(wav, 22)
    }

    private fun parseBitsPerSample(wav: ByteArray): Int {
        return readShort(wav, 34)
    }

    private fun readInt(data: ByteArray, offset: Int): Int {
        return (data[offset].toInt() and 0xFF) or
                ((data[offset + 1].toInt() and 0xFF) shl 8) or
                ((data[offset + 2].toInt() and 0xFF) shl 16) or
                ((data[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun readShort(data: ByteArray, offset: Int): Int {
        return (data[offset].toInt() and 0xFF) or
                ((data[offset + 1].toInt() and 0xFF) shl 8)
    }
}

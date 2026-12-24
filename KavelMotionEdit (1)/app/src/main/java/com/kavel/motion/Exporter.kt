package com.kavel.motion

import android.content.ContentValues
import android.content.Context
import android.media.*
import android.provider.MediaStore
import java.io.File

fun exportVideo(ctx: Context, scene: PreviewView, height: Int, fps: Int, seconds: Int) {
    val width = (height * 16 / 9 + 1) / 2 * 2
    val format = MediaFormat.createVideoFormat("video/avc", width, height).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        setInteger(MediaFormat.KEY_BIT_RATE, (width * height * maxOf(fps, 15) / 8).coerceIn(1_000_000, 60_000_000))
        setInteger(MediaFormat.KEY_FRAME_RATE, fps)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
    }
    val file = File(ctx.cacheDir, "out.mp4")
    val codec = MediaCodec.createEncoderByType("video/avc")
    var muxer: MediaMuxer? = null
    try {
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surface = codec.createInputSurface()
        codec.start()
        val mux = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        muxer = mux
        val info = MediaCodec.BufferInfo()
        var track = -1
        var written = 0L
        fun drain(end: Boolean) {
            while (true) {
                val i = codec.dequeueOutputBuffer(info, 10_000)
                if (i == MediaCodec.INFO_TRY_AGAIN_LATER) { if (end) continue else return }
                if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = mux.addTrack(codec.outputFormat); mux.start()
                }
                if (i < 0) continue
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
                    info.presentationTimeUs = written++ * 1_000_000 / fps   // đúng fps đã chọn
                    mux.writeSampleData(track, codec.getOutputBuffer(i)!!, info)
                }
                codec.releaseOutputBuffer(i, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            }
        }
        for (n in 0 until fps * seconds) {
            val c = surface.lockHardwareCanvas()
            scene.render(c, width, height, n * 1000L / fps)
            surface.unlockCanvasAndPost(c)
            drain(false)
        }
        codec.signalEndOfInputStream()
        drain(true)
        mux.stop()
        surface.release()
    } finally {
        muxer?.release()
        codec.release()
    }
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, "kavel_${System.currentTimeMillis()}.mp4")
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Kavel")
    }
    val uri = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)!!
    ctx.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
}

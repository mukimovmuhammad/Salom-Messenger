package com.mukimov.salom.conversation

import com.mukimov.salom.data.MediaFiles

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recording
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.camera.view.video.AudioConfig
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import java.io.File

/** Owned by one hold gesture. All calls and CameraX events run on the main thread. */
internal class VideoNoteCapture(
    context: Context,
    private val file: File,
    private val onFinished: (Long?, String?) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private val startupTimeout = Runnable {
        stop(send = false, failure = "Камера не успела включиться. Попробуй ещё раз")
    }
    private val executor = ContextCompat.getMainExecutor(context)
    private val controller = LifecycleCameraController(context)
    private var recording: Recording? = null
    private var previewView: PreviewView? = null
    private var streamObserver: Observer<PreviewView.StreamState>? = null
    private var completed = false
    private var stopping = false
    private var deliver = false
    private var stopError: String? = null
    var startedAt by mutableLongStateOf(0L)
        private set
    var finalizing by mutableStateOf(false)
        private set
    var cappedDuration by mutableLongStateOf(0L)
        private set

    fun attach(preview: PreviewView, owner: LifecycleOwner) {
        if (previewView != null || completed) return
        previewView = preview
        handler.postDelayed(startupTimeout, 7_000)
        try {
            controller.setEnabledUseCases(CameraController.VIDEO_CAPTURE)
            controller.setVideoCaptureQualitySelector(
                QualitySelector.from(Quality.SD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD))
            )
            controller.getInitializationFuture().addListener({
                if (!completed) {
                    try {
                        controller.getInitializationFuture().get()
                        controller.setCameraSelector(if (controller.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA))
                            CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA)
                        preview.controller = controller
                        controller.bindToLifecycle(owner)
                        val observer = Observer<PreviewView.StreamState> { state ->
                            if (state == PreviewView.StreamState.STREAMING && recording == null && !stopping && !completed) record()
                        }
                        streamObserver = observer
                        preview.previewStreamState.observe(owner, observer)
                    } catch (_: Exception) {
                        complete(null, "Не удалось начать запись. Проверь доступ к камере и микрофону")
                    }
                }
            }, executor)
        } catch (_: Exception) {
            complete(null, "Не удалось открыть камеру")
        }
    }

    private fun record() {
        try {
            val output = FileOutputOptions.Builder(file).setDurationLimitMillis(60_000)
                .setFileSizeLimit(MediaFiles.MAX_FILE - 128 * 1024).build()
            recording = controller.startRecording(output, AudioConfig.create(true), executor, ::handleEvent)
        } catch (_: Exception) {
            complete(null, "Не удалось начать запись. Проверь доступ к камере и микрофону")
        }
    }

    private fun handleEvent(event: VideoRecordEvent) {
        if (completed) return
        when (event) {
            is VideoRecordEvent.Start -> if (!stopping) {
                handler.removeCallbacks(startupTimeout)
                startedAt = SystemClock.elapsedRealtime()
            }
            is VideoRecordEvent.Finalize -> {
                val overflow = event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED ||
                    event.error == VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED
                val duration = event.recordingStats.recordedDurationNanos / 1_000_000
                when {
                    overflow && !stopping && duration >= 1_000 && file.length() > 0 -> {
                        cappedDuration = duration
                        releaseCamera()
                    }
                    deliver && (!event.hasError() || overflow) && duration >= 1_000 && file.length() > 0 ->
                        complete(duration, null)
                    stopping && !deliver -> complete(null, stopError)
                    duration in 0L..999L && !event.hasError() -> complete(null, "Запиши хотя бы одну секунду")
                    else -> complete(null, "Не удалось сохранить видеокружок")
                }
            }
        }
    }

    fun stop(send: Boolean, failure: String? = null) {
        if (completed) return
        if (stopping) {
            if (!send) { deliver = false; stopError = null }
            return
        }
        stopping = true
        handler.removeCallbacks(startupTimeout)
        if (cappedDuration > 0L) {
            complete(cappedDuration.takeIf { send }, failure)
            return
        }
        deliver = send && startedAt != 0L
        stopError = failure ?: if (send && !deliver) "Запиши хотя бы одну секунду" else null
        val active = recording
        if (active == null) {
            complete(null, stopError)
        } else {
            finalizing = true
            try { active.stop() }
            catch (_: IllegalStateException) { complete(null, "Не удалось остановить запись") }
        }
    }

    private fun complete(duration: Long?, error: String?) {
        if (completed) return
        completed = true
        releaseCamera()
        if (duration == null) file.delete()
        onFinished(duration, error)
    }

    private fun releaseCamera() {
        recording = null
        handler.removeCallbacks(startupTimeout)
        previewView?.let { preview ->
            streamObserver?.let { preview.previewStreamState.removeObserver(it) }
            preview.controller = null
        }
        previewView = null
        streamObserver = null
        controller.unbind()
    }
}

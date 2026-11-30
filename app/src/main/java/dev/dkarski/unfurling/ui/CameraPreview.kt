package dev.dkarski.unfurling.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.os.SystemClock
import android.util.Size
import android.view.Surface
import android.view.TextureView
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.LifecycleOwner
import com.google.zxing.PlanarYUVLuminanceSource
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** CameraX preview without camera-view's AppCompat dependency. Texture ownership stays with the system view. */
private class CameraTexture(context: Context, private val targetRotation: Int) : TextureView(context), Preview.SurfaceProvider, TextureView.SurfaceTextureListener {
    private var pending: SurfaceRequest? = null
    private var current: SurfaceRequest? = null
    private var resolution = Size(1, 1)
    private var info: SurfaceRequest.TransformationInfo? = null
    private val usingTextures = mutableMapOf<SurfaceTexture, Int>()
    private val retiredTextures = mutableSetOf<SurfaceTexture>()
    init { surfaceTextureListener = this }
    override fun onSurfaceRequested(next: SurfaceRequest) {
        pending?.willNotProvideSurface()
        current?.clearTransformationInfoListener()
        current = next
        pending = next
        resolution = next.resolution
        info = null
        next.setTransformationInfoListener(context.mainExecutor) {
            if (current === next) { info = it; transform() }
        }
        next.addRequestCancellationListener(context.mainExecutor) {
            if (current === next) {
                next.clearTransformationInfoListener()
                pending = null; current = null; info = null
            }
        }
        if (isAvailable) provide(checkNotNull(surfaceTexture))
    }
    private fun provide(texture: SurfaceTexture) {
        val next = pending ?: return
        pending = null
        texture.setDefaultBufferSize(resolution.width, resolution.height)
        val surface = Surface(texture)
        usingTextures[texture] = (usingTextures[texture] ?: 0) + 1
        next.provideSurface(surface, context.mainExecutor) {
            surface.release()
            val remaining = checkNotNull(usingTextures[texture]) - 1
            if (remaining == 0) {
                usingTextures.remove(texture)
                if (retiredTextures.remove(texture)) texture.release()
            } else usingTextures[texture] = remaining
        }
        transform()
    }
    private fun transform() {
        val transformation = info ?: return
        if (width == 0 || height == 0) return
        val crop = transformation.cropRect
        val displayDegrees = when (targetRotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        val mapping = previewMapping(resolution.width, resolution.height,
            crop.left, crop.top, crop.right, crop.bottom,
            transformation.rotationDegrees, displayDegrees, transformation.hasCameraTransform(),
            transformation.isMirroring, width, height)
        setTransform(Matrix().apply { check(setPolyToPoly(mapping.source, 0, mapping.destination, 0, 4)) })
    }
    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) { provide(surface) }
    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) { transform() }
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        current?.clearTransformationInfoListener()
        current?.invalidate()
        pending = null; current = null; info = null
        // CameraX owns its Surface until provideSurface's result callback, even after the view detaches.
        if ((usingTextures[surface] ?: 0) > 0) {
            retiredTextures.add(surface)
            return false
        }
        return true
    }
    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
}

/** Permission is checked on entering and again before binding; every frame is closed, including skipped frames. */
@SuppressLint("MissingPermission")
@Composable
fun CameraPreview(modifier: Modifier, onFrame: (QrReading) -> Unit, onFailure: () -> Unit) {
    val context = LocalContext.current
    val owner = context as LifecycleOwner
    val frame by rememberUpdatedState(onFrame)
    val failure by rememberUpdatedState(onFailure)
    // Activity display exists before TextureView attaches; a new view's display may still be null here.
    val targetRotation = context.display?.rotation ?: Surface.ROTATION_0
    val view = remember(context, targetRotation) { CameraTexture(context, targetRotation) }
    DisposableEffect(owner, view) {
        val disposed = AtomicBoolean(false)
        val executor = Executors.newSingleThreadExecutor()
        val reader = QrReader()
        var previous = 0L
        var pixels = byteArrayOf()
        var provider: ProcessCameraProvider? = null
        val preview = Preview.Builder().setTargetRotation(targetRotation).build()
        preview.setSurfaceProvider(context.mainExecutor, view)
        @Suppress("DEPRECATION")
        val analysis = ImageAnalysis.Builder().setTargetRotation(targetRotation).setTargetResolution(Size(1280, 720))
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        analysis.setAnalyzer(executor) { image ->
            try {
                val now = SystemClock.elapsedRealtime()
                if (!disposed.get() && now - previous >= 120) {
                    previous = now
                    if (pixels.size != image.width * image.height) pixels = ByteArray(image.width * image.height)
                    val plane = image.planes[0]
                    copyYPlane(plane.buffer, image.width, image.height, plane.rowStride, plane.pixelStride, pixels)
                    frame(reader.read(PlanarYUVLuminanceSource(pixels, image.width, image.height, 0, 0, image.width, image.height, false)))
                }
            } catch (_: Exception) {
                if (!disposed.get()) context.mainExecutor.execute { failure() }
            } finally { image.close() }
        }
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (!disposed.get()) {
                try {
                    check(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
                    provider = future.get()
                    provider!!.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                } catch (_: Exception) { failure() }
            }
        }, context.mainExecutor)
        onDispose {
            disposed.set(true)
            analysis.clearAnalyzer()
            provider?.unbind(preview, analysis)
            executor.shutdown()
        }
    }
    AndroidView(factory = { view }, modifier = modifier)
}

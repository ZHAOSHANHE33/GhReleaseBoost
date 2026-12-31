package com.whale.releaseboost.ui

import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 全屏扫码：CameraX 预览 + 后台线程用 ZXing 解码，扫到第一个二维码就回调 [onResult]。
 * 相机权限由调用方在打开本界面前申请。
 */
@Composable
fun QrScanner(
    onResult: (String) -> Unit,
    onClose: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor: ExecutorService = remember { Executors.newSingleThreadExecutor() }
    val handled = remember { AtomicBoolean(false) }

    DisposableEffect(Unit) {
        onDispose { executor.shutdown() }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                providerFuture.addListener({
                    // 相机被占用/无可用摄像头时绑定会抛异常，兜底避免直接闪退；用户仍可手动关闭。
                    runCatching {
                        val provider = providerFuture.get()
                        val preview = Preview.Builder().build().also { p ->
                            p.setSurfaceProvider(previewView.surfaceProvider)
                        }
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        analysis.setAnalyzer(executor) { image ->
                            if (handled.get()) {
                                image.close()
                                return@setAnalyzer
                            }
                            val text = decodeQr(image)
                            image.close()
                            if (text != null && handled.compareAndSet(false, true)) {
                                android.os.Handler(android.os.Looper.getMainLooper()).post {
                                    onResult(text)
                                }
                            }
                        }
                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis,
                        )
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxSize(),
        )

        // 取景框（四角）与提示
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val side = kotlin.math.min(w, h) * 0.62f
            val left = (w - side) / 2
            val top = (h - side) / 2
            val right = left + side
            val bottom = top + side
            val arm = side * 0.12f
            val color = Color.White
            // 左上
            drawLine(color, Offset(left, top), Offset(left + arm, top), 3.dp.toPx())
            drawLine(color, Offset(left, top), Offset(left, top + arm), 3.dp.toPx())
            // 右上
            drawLine(color, Offset(right, top), Offset(right - arm, top), 3.dp.toPx())
            drawLine(color, Offset(right, top), Offset(right, top + arm), 3.dp.toPx())
            // 左下
            drawLine(color, Offset(left, bottom), Offset(left + arm, bottom), 3.dp.toPx())
            drawLine(color, Offset(left, bottom), Offset(left, bottom - arm), 3.dp.toPx())
            // 右下
            drawLine(color, Offset(right, bottom), Offset(right - arm, bottom), 3.dp.toPx())
            drawLine(color, Offset(right, bottom), Offset(right, bottom - arm), 3.dp.toPx())
            // 细边框
            drawRect(
                color,
                Offset(left, top),
                androidx.compose.ui.geometry.Size(side, side),
                style = Stroke(width = 1.dp.toPx()),
            )
        }

        Text(
            "把二维码放进框内",
            color = Color.White,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp),
        )

        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
        ) {
            Icon(Icons.Default.Close, contentDescription = "关闭扫码", tint = Color.White)
        }
    }
}

/** 取 Y 平面交给 ZXing。YUV_420_888 的 Y 在 planes[0]。 */
private fun decodeQr(image: ImageProxy): String? {
    val plane = image.planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    val data = ByteArray(buffer.remaining())
    buffer.get(data)
    val source = PlanarYUVLuminanceSource(
        data,
        plane.rowStride,
        image.height,
        0,
        0,
        image.width,
        image.height,
        false,
    )
    val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                DecodeHintType.TRY_HARDER to true,
            )
        )
    }
    return try {
        reader.decode(BinaryBitmap(HybridBinarizer(source))).text
    } catch (_: Exception) {
        null
    }
}

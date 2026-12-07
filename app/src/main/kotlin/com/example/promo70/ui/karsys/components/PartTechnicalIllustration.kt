package com.example.promo70.ui.karsys.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.promo70.model.PartCategory
import com.example.promo70.model.PartItem
import com.example.promo70.ui.theme.KarsysBlack
import com.example.promo70.ui.theme.KarsysBorderStrong
import com.example.promo70.ui.theme.KarsysBurgundy
import com.example.promo70.ui.theme.KarsysSilverGray
import com.example.promo70.ui.theme.KarsysSurfaceSubtle
import com.example.promo70.ui.theme.KarsysTurquoise
import com.example.promo70.ui.theme.KarsysWhite
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Cargador ligero con caché en memoria para imágenes remotas de productos provenientes
 * del backend. No dibuja respaldos vectoriales cuando no existe imagen válida.
 */
private object ProductImageLoader {
    private const val MAX_DECODED_DIMENSION_PX = 1080

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private val cache = LruCache<String, ImageBitmap>(32)

    fun normalizeUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val parsed = trimmed.toHttpUrlOrNull() ?: return null
        return if ((parsed.scheme == "http") || (parsed.scheme == "https")) {
            parsed.toString()
        } else {
            null
        }
    }

    fun getCached(url: String): ImageBitmap? = synchronized(cache) { cache[url] }

    suspend fun load(url: String): ImageBitmap? {
        getCached(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder().url(url).get().build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val bytes = response.body.bytes()
                    if (bytes.isEmpty()) return@withContext null
                    val decoded = decodeSampledBitmap(bytes)?.asImageBitmap() ?: return@withContext null
                    synchronized(cache) { cache.put(url, decoded) }
                    decoded
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun decodeSampledBitmap(bytes: ByteArray): android.graphics.Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (
            bounds.outWidth / sampleSize > MAX_DECODED_DIMENSION_PX ||
            bounds.outHeight / sampleSize > MAX_DECODED_DIMENSION_PX
        ) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
    }
}

/**
 * Contenedor de imagen para tarjetas y detalle de repuesto.
 *
 * - Si [PartItem.imageUrl] contiene una URL válida desde el backend, descarga y muestra la imagen.
 * - Si el backend no devuelve imagen (`null` o vacío) o no puede cargarse, mantiene el espacio
 *   completamente limpio en blanco sin ilustraciones vectoriales ni íconos de respaldo.
 */
@Composable
fun PartMediaStage(
    part: PartItem,
    modifier: Modifier = Modifier,
) {
    val validUrl = ProductImageLoader.normalizeUrl(part.imageUrl)
    val isPreview = LocalInspectionMode.current
    val loadedBitmap by produceState(
        initialValue = validUrl?.let { ProductImageLoader.getCached(it) },
        key1 = validUrl,
        key2 = isPreview
    ) {
        value = if (validUrl != null && !isPreview) {
            ProductImageLoader.load(validUrl)
        } else {
            null
        }
    }

    Box(
        modifier = modifier.background(KarsysWhite),
        contentAlignment = Alignment.Center
    ) {
        loadedBitmap?.let { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = part.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (part.isAvailable) 1f else 0.55f)
            )
        }
    }
}

@Composable
fun PartTechnicalArtwork(
    part: PartItem,
    modifier: Modifier = Modifier
) {
    val normalizedName = part.name.lowercase()
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            when {
                part.category == PartCategory.BRAKES ||
                    normalizedName.contains("freno") ||
                    normalizedName.contains("pastilla") ||
                    normalizedName.contains("disco") -> drawBrakeDiscAndPads()
                part.id == "p-corolla-2" || normalizedName.contains("buj") -> drawSparkPlugsSet()
                part.id == "p-aveo-3" || normalizedName.contains("bomba") -> drawWaterPump()
                part.id == "p-elantra-2" || normalizedName.contains("filtro de aire") -> drawPanelAirFilter()
                part.category == PartCategory.FILTERS || normalizedName.contains("filtro") -> drawOilFilterCanister()
                part.category == PartCategory.ENGINE -> drawTimingBeltKit()
                part.category == PartCategory.SUSPENSION ||
                    part.category == PartCategory.TRANSMISSION -> drawTransmissionMount()
                part.category == PartCategory.ELECTRICAL -> drawSparkPlugsSet()
                else -> drawBrakeFluidBottle()
            }
        }

        if (part.category == PartCategory.UNIVERSAL || part.category == PartCategory.LUBRICANTS) {
            Text(
                text = if (normalizedName.contains("aceite")) "SAE" else "DOT 4",
                color = KarsysWhite,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(top = 14.dp)
            )
        }
    }
}

private fun DrawScope.drawBrakeDiscAndPads() {
    val cx = size.width * 0.38f
    val cy = size.height * 0.52f
    val outerR = size.minDimension * 0.40f

    drawCircle(KarsysSurfaceSubtle, radius = outerR, center = Offset(cx, cy))
    drawCircle(
        color = KarsysSilverGray,
        radius = outerR,
        center = Offset(cx, cy),
        style = Stroke(width = 2.6.dp.toPx())
    )
    drawCircle(
        color = KarsysBorderStrong,
        radius = outerR * 0.72f,
        center = Offset(cx, cy),
        style = Stroke(
            width = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f))
        )
    )
    drawCircle(KarsysWhite, radius = outerR * 0.36f, center = Offset(cx, cy))
    drawCircle(
        color = KarsysBlack,
        radius = outerR * 0.36f,
        center = Offset(cx, cy),
        style = Stroke(width = 2.2.dp.toPx())
    )

    // Pastilla delantera superior e inferior
    val padTop = Path().apply {
        moveTo(size.width * 0.45f, size.height * 0.24f)
        cubicTo(
            size.width * 0.58f, size.height * 0.20f,
            size.width * 0.73f, size.height * 0.28f,
            size.width * 0.80f, size.height * 0.45f
        )
        lineTo(size.width * 0.69f, size.height * 0.58f)
        cubicTo(
            size.width * 0.63f, size.height * 0.46f,
            size.width * 0.54f, size.height * 0.40f,
            size.width * 0.43f, size.height * 0.39f
        )
        close()
    }
    drawPath(padTop, color = KarsysBlack)
    drawPath(
        Path().apply {
            moveTo(size.width * 0.48f, size.height * 0.29f)
            lineTo(size.width * 0.75f, size.height * 0.45f)
            lineTo(size.width * 0.67f, size.height * 0.53f)
            lineTo(size.width * 0.46f, size.height * 0.36f)
            close()
        },
        color = KarsysTurquoise
    )

    val padBottom = Path().apply {
        moveTo(size.width * 0.50f, size.height * 0.54f)
        cubicTo(
            size.width * 0.63f, size.height * 0.51f,
            size.width * 0.77f, size.height * 0.59f,
            size.width * 0.85f, size.height * 0.75f
        )
        lineTo(size.width * 0.74f, size.height * 0.88f)
        cubicTo(
            size.width * 0.68f, size.height * 0.76f,
            size.width * 0.59f, size.height * 0.70f,
            size.width * 0.48f, size.height * 0.69f
        )
        close()
    }
    drawPath(padBottom, color = KarsysWhite)
    drawPath(padBottom, color = KarsysBlack, style = Stroke(width = 2.2.dp.toPx()))
    drawPath(
        Path().apply {
            moveTo(size.width * 0.53f, size.height * 0.60f)
            lineTo(size.width * 0.80f, size.height * 0.75f)
            lineTo(size.width * 0.72f, size.height * 0.83f)
            lineTo(size.width * 0.51f, size.height * 0.66f)
            close()
        },
        color = KarsysTurquoise.copy(alpha = 0.88f)
    )
}

private fun DrawScope.drawSparkPlugsSet() {
    val fractions = listOf(0.22f, 0.41f, 0.59f, 0.78f)
    val bodyW = size.width * 0.08f
    fractions.forEach { fx ->
        val cx = size.width * fx
        // Terminal superior
        drawRoundRect(
            color = KarsysSilverGray,
            topLeft = Offset(cx - bodyW * 0.28f, size.height * 0.12f),
            size = Size(bodyW * 0.56f, size.height * 0.09f),
            cornerRadius = CornerRadius(4f, 4f)
        )
        // Aislador cerámico
        drawRoundRect(
            color = KarsysWhite,
            topLeft = Offset(cx - bodyW * 0.5f, size.height * 0.21f),
            size = Size(bodyW, size.height * 0.30f),
            cornerRadius = CornerRadius(6f, 6f)
        )
        drawRoundRect(
            color = KarsysBlack,
            topLeft = Offset(cx - bodyW * 0.5f, size.height * 0.21f),
            size = Size(bodyW, size.height * 0.30f),
            cornerRadius = CornerRadius(6f, 6f),
            style = Stroke(width = 1.8.dp.toPx())
        )
        // Anillos turquesa Iridium
        drawLine(
            color = KarsysTurquoise,
            start = Offset(cx - bodyW * 0.45f, size.height * 0.29f),
            end = Offset(cx + bodyW * 0.45f, size.height * 0.29f),
            strokeWidth = 2.2.dp.toPx()
        )
        drawLine(
            color = KarsysTurquoise,
            start = Offset(cx - bodyW * 0.45f, size.height * 0.35f),
            end = Offset(cx + bodyW * 0.45f, size.height * 0.35f),
            strokeWidth = 2.2.dp.toPx()
        )
        // Hexágono metálico y rosca
        drawRoundRect(
            color = KarsysSurfaceSubtle,
            topLeft = Offset(cx - bodyW * 0.68f, size.height * 0.51f),
            size = Size(bodyW * 1.36f, size.height * 0.12f),
            cornerRadius = CornerRadius(4f, 4f)
        )
        drawRoundRect(
            color = KarsysBlack,
            topLeft = Offset(cx - bodyW * 0.68f, size.height * 0.51f),
            size = Size(bodyW * 1.36f, size.height * 0.12f),
            cornerRadius = CornerRadius(4f, 4f),
            style = Stroke(width = 1.8.dp.toPx())
        )
        drawRect(
            color = KarsysSilverGray,
            topLeft = Offset(cx - bodyW * 0.48f, size.height * 0.63f),
            size = Size(bodyW * 0.96f, size.height * 0.18f)
        )
        drawRect(
            color = KarsysBlack,
            topLeft = Offset(cx - bodyW * 0.48f, size.height * 0.63f),
            size = Size(bodyW * 0.96f, size.height * 0.18f),
            style = Stroke(width = 1.6.dp.toPx())
        )
        // Electrodo fino de iridio
        drawLine(
            color = KarsysTurquoise,
            start = Offset(cx, size.height * 0.81f),
            end = Offset(cx, size.height * 0.89f),
            strokeWidth = 2.2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawWaterPump() {
    val cx = size.width * 0.47f
    val cy = size.height * 0.52f
    val r = size.minDimension * 0.36f

    // Carcasa fundida con brazo lateral
    drawRoundRect(
        color = KarsysSurfaceSubtle,
        topLeft = Offset(cx, cy - r * 0.36f),
        size = Size(r * 1.65f, r * 0.72f),
        cornerRadius = CornerRadius(24f, 24f)
    )
    drawRoundRect(
        color = KarsysBlack,
        topLeft = Offset(cx, cy - r * 0.36f),
        size = Size(r * 1.65f, r * 0.72f),
        cornerRadius = CornerRadius(24f, 24f),
        style = Stroke(width = 2.4.dp.toPx())
    )
    drawCircle(KarsysSurfaceSubtle, radius = r, center = Offset(cx, cy))
    drawCircle(KarsysBlack, radius = r, center = Offset(cx, cy), style = Stroke(width = 2.4.dp.toPx()))

    // Impulsor central turquesa
    val impR = r * 0.68f
    drawCircle(KarsysWhite, radius = impR, center = Offset(cx, cy))
    drawCircle(KarsysTurquoise, radius = impR, center = Offset(cx, cy), style = Stroke(width = 2.6.dp.toPx()))
    for (angleDeg in 0 until 360 step 45) {
        val rad = Math.toRadians(angleDeg.toDouble())
        drawLine(
            color = KarsysTurquoise,
            start = Offset(
                cx + (impR * 0.32f * cos(rad)).toFloat(),
                cy + (impR * 0.32f * sin(rad)).toFloat()
            ),
            end = Offset(
                cx + (impR * 0.86f * cos(rad)).toFloat(),
                cy + (impR * 0.86f * sin(rad)).toFloat()
            ),
            strokeWidth = 2.8.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
    drawCircle(KarsysTurquoise, radius = impR * 0.30f, center = Offset(cx, cy))
    drawCircle(KarsysBlack, radius = 3.5.dp.toPx(), center = Offset(cx + r * 1.32f, cy))
}

private fun DrawScope.drawTimingBeltKit() {
    val beltLeft = size.width * 0.16f
    val beltTop = size.height * 0.20f
    val beltW = size.width * 0.68f
    val beltH = size.height * 0.62f
    val corner = beltH / 2f

    drawRoundRect(
        color = KarsysBlack,
        topLeft = Offset(beltLeft, beltTop),
        size = Size(beltW, beltH),
        cornerRadius = CornerRadius(corner, corner),
        style = Stroke(width = 7.dp.toPx())
    )
    drawRoundRect(
        color = KarsysTurquoise,
        topLeft = Offset(beltLeft + 5.dp.toPx(), beltTop + 5.dp.toPx()),
        size = Size(beltW - 10.dp.toPx(), beltH - 10.dp.toPx()),
        cornerRadius = CornerRadius(corner, corner),
        style = Stroke(
            width = 2.4.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 11f))
        )
    )

    val leftCenter = Offset(size.width * 0.34f, size.height * 0.51f)
    val rightCenter = Offset(size.width * 0.67f, size.height * 0.51f)
    val tensionerCenter = Offset(size.width * 0.51f, size.height * 0.36f)

    drawCircle(KarsysWhite, radius = size.minDimension * 0.20f, center = leftCenter)
    drawCircle(KarsysBlack, radius = size.minDimension * 0.20f, center = leftCenter, style = Stroke(2.4.dp.toPx()))
    drawCircle(KarsysTurquoise, radius = size.minDimension * 0.075f, center = leftCenter)

    drawCircle(KarsysWhite, radius = size.minDimension * 0.165f, center = rightCenter)
    drawCircle(KarsysBlack, radius = size.minDimension * 0.165f, center = rightCenter, style = Stroke(2.4.dp.toPx()))
    drawCircle(KarsysTurquoise, radius = size.minDimension * 0.06f, center = rightCenter)

    drawCircle(KarsysSurfaceSubtle, radius = size.minDimension * 0.095f, center = tensionerCenter)
    drawCircle(KarsysBurgundy, radius = size.minDimension * 0.095f, center = tensionerCenter, style = Stroke(2.4.dp.toPx()))
    drawCircle(KarsysBurgundy, radius = size.minDimension * 0.032f, center = tensionerCenter)
}

private fun DrawScope.drawPanelAirFilter() {
    val outerLeft = size.width * 0.18f
    val outerTop = size.height * 0.20f
    val outerW = size.width * 0.64f
    val outerH = size.height * 0.60f

    drawRoundRect(
        color = KarsysBlack,
        topLeft = Offset(outerLeft, outerTop),
        size = Size(outerW, outerH),
        cornerRadius = CornerRadius(18f, 18f)
    )
    val innerPad = 8.dp.toPx()
    val innerLeft = outerLeft + innerPad
    val innerTop = outerTop + innerPad
    val innerW = outerW - innerPad * 2f
    val innerH = outerH - innerPad * 2f

    drawRoundRect(
        color = KarsysWhite,
        topLeft = Offset(innerLeft, innerTop),
        size = Size(innerW, innerH),
        cornerRadius = CornerRadius(10f, 10f)
    )
    drawRoundRect(
        color = KarsysTurquoise,
        topLeft = Offset(innerLeft, innerTop),
        size = Size(innerW, innerH),
        cornerRadius = CornerRadius(10f, 10f),
        style = Stroke(width = 2.dp.toPx())
    )

    val pleats = 9
    val step = innerW / (pleats + 1)
    for (i in 1..pleats) {
        val x = innerLeft + step * i
        drawLine(
            color = KarsysTurquoise,
            start = Offset(x, innerTop + 3.dp.toPx()),
            end = Offset(x, innerTop + innerH - 3.dp.toPx()),
            strokeWidth = 2.2.dp.toPx()
        )
    }
}

private fun DrawScope.drawOilFilterCanister() {
    val canW = size.width * 0.34f
    val canH = size.height * 0.66f
    val left = (size.width - canW) / 2f
    val top = (size.height - canH) / 2f + 4.dp.toPx()

    drawRoundRect(
        color = KarsysTurquoise,
        topLeft = Offset(left, top),
        size = Size(canW, canH),
        cornerRadius = CornerRadius(18f, 18f)
    )
    drawRoundRect(
        color = KarsysBlack,
        topLeft = Offset(left, top),
        size = Size(canW, canH),
        cornerRadius = CornerRadius(18f, 18f),
        style = Stroke(width = 2.2.dp.toPx())
    )
    drawLine(
        color = KarsysWhite.copy(alpha = 0.55f),
        start = Offset(left + 4.dp.toPx(), top + canH * 0.34f),
        end = Offset(left + canW - 4.dp.toPx(), top + canH * 0.34f),
        strokeWidth = 2.dp.toPx()
    )
    // Tapa superior sellada
    drawOval(
        color = KarsysWhite,
        topLeft = Offset(left + canW * 0.08f, top - 6.dp.toPx()),
        size = Size(canW * 0.84f, 15.dp.toPx())
    )
    drawOval(
        color = KarsysBlack,
        topLeft = Offset(left + canW * 0.08f, top - 6.dp.toPx()),
        size = Size(canW * 0.84f, 15.dp.toPx()),
        style = Stroke(width = 2.dp.toPx())
    )
    drawCircle(
        color = KarsysBlack,
        radius = 4.5.dp.toPx(),
        center = Offset(size.width / 2f, top + 1.5.dp.toPx())
    )
}

private fun DrawScope.drawTransmissionMount() {
    val cx = size.width * 0.50f
    val bracket = Path().apply {
        moveTo(size.width * 0.18f, size.height * 0.78f)
        lineTo(size.width * 0.82f, size.height * 0.78f)
        lineTo(size.width * 0.75f, size.height * 0.64f)
        lineTo(size.width * 0.65f, size.height * 0.64f)
        lineTo(size.width * 0.59f, size.height * 0.28f)
        lineTo(size.width * 0.41f, size.height * 0.28f)
        lineTo(size.width * 0.35f, size.height * 0.64f)
        lineTo(size.width * 0.25f, size.height * 0.64f)
        close()
    }
    drawPath(bracket, color = KarsysSurfaceSubtle)
    drawPath(
        bracket,
        color = KarsysBlack,
        style = Stroke(width = 2.4.dp.toPx(), join = StrokeJoin.Round)
    )

    val bushCenter = Offset(cx, size.height * 0.48f)
    drawCircle(KarsysBlack, radius = size.minDimension * 0.20f, center = bushCenter)
    drawCircle(KarsysWhite, radius = size.minDimension * 0.095f, center = bushCenter)
    drawCircle(
        color = KarsysTurquoise,
        radius = size.minDimension * 0.095f,
        center = bushCenter,
        style = Stroke(width = 3.dp.toPx())
    )
}

private fun DrawScope.drawBrakeFluidBottle() {
    val cx = size.width * 0.50f
    val bottleW = size.width * 0.30f
    val left = cx - bottleW / 2f

    // Tapa vinotinto de seguridad
    drawRoundRect(
        color = KarsysBurgundy,
        topLeft = Offset(cx - bottleW * 0.24f, size.height * 0.10f),
        size = Size(bottleW * 0.48f, size.height * 0.10f),
        cornerRadius = CornerRadius(6f, 6f)
    )
    drawRoundRect(
        color = KarsysBlack,
        topLeft = Offset(cx - bottleW * 0.24f, size.height * 0.10f),
        size = Size(bottleW * 0.48f, size.height * 0.10f),
        cornerRadius = CornerRadius(6f, 6f),
        style = Stroke(width = 1.8.dp.toPx())
    )

    val body = Path().apply {
        moveTo(cx - bottleW * 0.28f, size.height * 0.20f)
        lineTo(cx + bottleW * 0.28f, size.height * 0.20f)
        lineTo(left + bottleW, size.height * 0.35f)
        lineTo(left + bottleW, size.height * 0.88f)
        lineTo(left, size.height * 0.88f)
        lineTo(left, size.height * 0.35f)
        close()
    }
    drawPath(body, color = KarsysWhite)
    drawPath(body, color = KarsysBlack, style = Stroke(width = 2.4.dp.toPx(), join = StrokeJoin.Round))

    // Etiqueta central turquesa
    drawRoundRect(
        color = KarsysTurquoise,
        topLeft = Offset(left + bottleW * 0.13f, size.height * 0.43f),
        size = Size(bottleW * 0.74f, size.height * 0.34f),
        cornerRadius = CornerRadius(12f, 12f)
    )
}

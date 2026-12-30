package com.example.promo70.ui.karsys.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Iconografía vectorial nítida dibujada en Compose Canvas siguiendo fielmente los trazos
 * del prototipo de clientes de Karsys Motriz.
 */
@Composable
fun CarVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val bodyPath = Path().apply {
            moveTo(w * 0.08f, h * 0.66f)
            lineTo(w * 0.08f, h * 0.50f)
            lineTo(w * 0.22f, h * 0.30f)
            lineTo(w * 0.56f, h * 0.30f)
            lineTo(w * 0.70f, h * 0.46f)
            lineTo(w * 0.90f, h * 0.51f)
            lineTo(w * 0.92f, h * 0.66f)
            lineTo(w * 0.79f, h * 0.66f)
        }
        drawPath(path = bodyPath, color = tint, style = stroke)
        drawLine(
            color = tint,
            start = Offset(w * 0.38f, h * 0.66f),
            end = Offset(w * 0.58f, h * 0.66f),
            strokeWidth = w * 0.09f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = tint,
            radius = w * 0.105f,
            center = Offset(w * 0.27f, h * 0.69f),
            style = stroke
        )
        drawCircle(
            color = tint,
            radius = w * 0.105f,
            center = Offset(w * 0.69f, h * 0.69f),
            style = stroke
        )
    }
}

@Composable
fun CatalogGridIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.095f)
        val boxW = w * 0.31f
        val boxH = h * 0.31f
        val r = CornerRadius(w * 0.07f, w * 0.07f)

        drawRoundRect(tint, Offset(w * 0.12f, h * 0.12f), Size(boxW, boxH), r, stroke)
        drawRoundRect(tint, Offset(w * 0.57f, h * 0.12f), Size(boxW, boxH), r, stroke)
        drawRoundRect(tint, Offset(w * 0.57f, h * 0.57f), Size(boxW, boxH), r, stroke)
        drawRoundRect(tint, Offset(w * 0.12f, h * 0.57f), Size(boxW, boxH), r, stroke)
    }
}

@Composable
fun RepeatCycleIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val topPath = Path().apply {
            moveTo(w * 0.15f, h * 0.45f)
            lineTo(w * 0.15f, h * 0.32f)
            lineTo(w * 0.85f, h * 0.32f)
        }
        drawPath(topPath, tint, style = stroke)
        val topArrow = Path().apply {
            moveTo(w * 0.70f, h * 0.16f)
            lineTo(w * 0.87f, h * 0.32f)
            lineTo(w * 0.70f, h * 0.48f)
        }
        drawPath(topArrow, tint, style = stroke)

        val bottomPath = Path().apply {
            moveTo(w * 0.85f, h * 0.55f)
            lineTo(w * 0.85f, h * 0.68f)
            lineTo(w * 0.15f, h * 0.68f)
        }
        drawPath(bottomPath, tint, style = stroke)
        val bottomArrow = Path().apply {
            moveTo(w * 0.30f, h * 0.52f)
            lineTo(w * 0.13f, h * 0.68f)
            lineTo(w * 0.30f, h * 0.84f)
        }
        drawPath(bottomArrow, tint, style = stroke)
    }
}

@Composable
fun OrdersBagIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val bagPath = Path().apply {
            moveTo(w * 0.24f, h * 0.12f)
            lineTo(w * 0.14f, h * 0.28f)
            lineTo(w * 0.14f, h * 0.86f)
            lineTo(w * 0.86f, h * 0.86f)
            lineTo(w * 0.86f, h * 0.28f)
            lineTo(w * 0.76f, h * 0.12f)
            close()
        }
        drawPath(bagPath, tint, style = stroke)
        drawLine(tint, Offset(w * 0.14f, h * 0.28f), Offset(w * 0.86f, h * 0.28f), strokeWidth = w * 0.09f)
        drawArc(
            color = tint,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.34f, h * 0.30f),
            size = Size(w * 0.32f, h * 0.28f),
            style = stroke
        )
    }
}

@Composable
fun MicrophoneVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.36f, h * 0.08f),
            size = Size(w * 0.28f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = stroke
        )
        drawArc(
            color = tint,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.22f, h * 0.28f),
            size = Size(w * 0.56f, h * 0.44f),
            style = stroke
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.50f, h * 0.74f),
            end = Offset(w * 0.50f, h * 0.92f),
            strokeWidth = w * 0.10f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun CameraVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val camPath = Path().apply {
            moveTo(w * 0.10f, h * 0.32f)
            lineTo(w * 0.28f, h * 0.32f)
            lineTo(w * 0.36f, h * 0.18f)
            lineTo(w * 0.64f, h * 0.18f)
            lineTo(w * 0.72f, h * 0.32f)
            lineTo(w * 0.90f, h * 0.32f)
            lineTo(w * 0.90f, h * 0.82f)
            lineTo(w * 0.10f, h * 0.82f)
            close()
        }
        drawPath(camPath, tint, style = stroke)
        drawCircle(
            color = tint,
            radius = w * 0.16f,
            center = Offset(w * 0.50f, h * 0.56f),
            style = stroke
        )
    }
}

@Composable
fun VerifiedShieldIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 14.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val shield = Path().apply {
            moveTo(w * 0.50f, h * 0.08f)
            lineTo(w * 0.84f, h * 0.22f)
            lineTo(w * 0.84f, h * 0.52f)
            cubicTo(w * 0.84f, h * 0.74f, w * 0.66f, h * 0.86f, w * 0.50f, h * 0.92f)
            cubicTo(w * 0.34f, h * 0.86f, w * 0.16f, h * 0.74f, w * 0.16f, h * 0.52f)
            lineTo(w * 0.16f, h * 0.22f)
            close()
        }
        drawPath(shield, tint, style = stroke)

        val check = Path().apply {
            moveTo(w * 0.36f, h * 0.51f)
            lineTo(w * 0.46f, h * 0.61f)
            lineTo(w * 0.65f, h * 0.41f)
        }
        drawPath(check, tint, style = stroke)
    }
}

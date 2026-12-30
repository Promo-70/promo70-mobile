package com.example.promo70.ui.karsys.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.promo70.ui.theme.KarsysBorderSecondary
import com.example.promo70.ui.theme.KarsysBurgundy
import com.example.promo70.ui.theme.KarsysSurfaceSecondarySoft

/**
 * Tono visual del aviso flotante superior para distinguir de forma inequívoca
 * confirmaciones de errores operativos o de validación.
 */
enum class ToastTone {
    INFO,
    SUCCESS,
    ERROR
}

/**
 * Mensaje de validación inline homologado que se muestra directamente debajo de un campo inválido.
 */
@Composable
fun KarsysFieldErrorText(
    error: String?,
    modifier: Modifier = Modifier
) {
    if (error.isNullOrBlank()) return
    Text(
        text = error,
        color = KarsysBurgundy,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 15.sp,
        modifier = modifier.padding(top = 4.dp)
    )
}

/**
 * Banner de error homologado para rechazos del servidor, falta de conexión o fallos generales
 * dentro de modales y formularios.
 */
@Composable
fun KarsysErrorBanner(
    message: String,
    code: String? = null,
    modifier: Modifier = Modifier
) {
    if (message.isBlank()) return
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = KarsysSurfaceSecondarySoft,
        border = BorderStroke(1.dp, KarsysBorderSecondary)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (!code.isNullOrBlank()) {
                Text(
                    text = code,
                    color = KarsysBurgundy,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.4.sp
                )
            }
            Text(
                text = message,
                color = KarsysBurgundy,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 16.sp
            )
        }
    }
}

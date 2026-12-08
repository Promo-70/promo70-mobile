package com.example.promo70.domain

import java.security.SecureRandom

/**
 * Generador de identificadores únicos `UUIDv7` ordenables en el tiempo (RFC 9562).
 *
 * Utilizado como `public_id` e `Idempotency-Key` generado en el cliente para encolar
 * operaciones críticas sin conexión (RNF-01, RN-17).
 */
object UuidV7Generator {

    private val secureRandom = SecureRandom()

    /**
     * Genera un `UUIDv7` canónico de 36 caracteres (`xxxxxxxx-xxxx-7xxx-yxxx-xxxxxxxxxxxx`).
     */
    fun generate(epochMillis: Long = System.currentTimeMillis()): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)

        // Primeros 48 bits: marca temporal Unix en milisegundos (big-endian)
        bytes[0] = ((epochMillis ushr 40) and 0xFF).toByte()
        bytes[1] = ((epochMillis ushr 32) and 0xFF).toByte()
        bytes[2] = ((epochMillis ushr 24) and 0xFF).toByte()
        bytes[3] = ((epochMillis ushr 16) and 0xFF).toByte()
        bytes[4] = ((epochMillis ushr 8) and 0xFF).toByte()
        bytes[5] = (epochMillis and 0xFF).toByte()

        // Versión 7 (0111xxxx en el octeto 6)
        bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x70).toByte()

        // Variante RFC 9562 / IETF (10xxxxxx en el octeto 8)
        bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()

        return buildString(36) {
            bytes.forEachIndexed { index, byte ->
                if (index == 4 || index == 6 || index == 8 || index == 10) {
                    append('-')
                }
                val unsigned = byte.toInt() and 0xFF
                append(HEX_CHARS[unsigned ushr 4])
                append(HEX_CHARS[unsigned and 0x0F])
            }
        }
    }

    /**
     * Verifica si una cadena cumple el formato estructural de un `UUIDv7`.
     */
    fun isValidUuidV7(value: String): Boolean {
        return UUID_V7_REGEX.matches(value)
    }

    private const val HEX_CHARS = "0123456789abcdef"
    private val UUID_V7_REGEX = Regex(
        pattern = "^[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$",
        option = RegexOption.IGNORE_CASE
    )
}

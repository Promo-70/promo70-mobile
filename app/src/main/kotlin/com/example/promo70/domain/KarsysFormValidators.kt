package com.example.promo70.domain

import com.example.promo70.model.DeliveryMode
import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Validadores puros de formularios para la aplicación móvil de clientes Karsys Motriz.
 *
 * Cada validador devuelve un mapa `campo -> mensaje` en español neutro (vacío cuando todos
 * los datos son válidos) para señalar errores directamente en el campo correspondiente.
 */
object KarsysFormValidators {

    const val FIELD_IDENTIFIER = "identifier"
    const val FIELD_PASSWORD = "password"
    const val FIELD_NAME = "name"
    const val FIELD_TAX_ID = "taxId"
    const val FIELD_EMAIL = "email"
    const val FIELD_PHONE = "phone"
    const val FIELD_ADDRESS = "address"
    const val FIELD_AUTHORIZED_RECEIVER = "authorizedReceiver"
    const val FIELD_VARIANT = "variant"
    const val FIELD_PLATE = "plate"
    const val FIELD_SERVER_URL = "serverUrl"
    const val FIELD_ASSISTANT_TEXT = "text"

    private const val MIN_NAME_LENGTH = 2
    private const val MIN_PASSWORD_LENGTH = 8
    private const val MIN_ADDRESS_LENGTH = 5
    private const val MAX_ADDRESS_LENGTH = 500
    private const val MAX_AUTHORIZED_RECEIVER_LENGTH = 150
    private const val MIN_PHONE_DIGITS = 7
    private const val MAX_PHONE_DIGITS = 15

    private val TAX_ID_REGEX = Regex("^([VEJGPvejgp]-?)?\\d{6,9}(-?\\d)?$")
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}$")
    private val PHONE_ALLOWED_CHARS_REGEX = Regex("^\\+?[0-9\\s()\\-]+$")
    private val PLATE_REGEX = Regex("^[A-Za-z0-9-]{5,10}$")
    private val IPV4_REGEX = Regex("^(\\d{1,3}\\.){3}\\d{1,3}$")
    private val DOMAIN_LABEL_REGEX = Regex("^[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?$")

    /**
     * Valida credenciales obligatorias para el inicio de sesión.
     */
    fun validateLogin(identifier: String, password: String): Map<String, String> = buildMap {
        if (identifier.trim().isEmpty()) {
            put(FIELD_IDENTIFIER, "Ingresa tu correo electrónico o usuario.")
        }
        if (password.isBlank()) {
            put(FIELD_PASSWORD, "Ingresa tu contraseña.")
        }
    }

    /**
     * Valida todos los campos obligatorios y sus formatos para el registro de una cuenta nueva.
     */
    fun validateRegistration(
        name: String,
        documentId: String,
        email: String,
        password: String
    ): Map<String, String> = buildMap {
        val trimmedName = name.trim()
        when {
            trimmedName.isEmpty() -> put(FIELD_NAME, "Ingresa tu nombre o razón social.")
            trimmedName.length < MIN_NAME_LENGTH -> put(
                FIELD_NAME,
                "El nombre debe tener al menos $MIN_NAME_LENGTH caracteres."
            )
        }

        val trimmedDoc = documentId.trim()
        when {
            trimmedDoc.isEmpty() -> put(FIELD_TAX_ID, "Ingresa tu cédula o RIF.")
            !TAX_ID_REGEX.matches(trimmedDoc) -> put(
                FIELD_TAX_ID,
                "Formato inválido. Ejemplo: V-18456789 o J-12345678-9."
            )
        }

        val trimmedEmail = email.trim()
        when {
            trimmedEmail.isEmpty() -> put(FIELD_EMAIL, "Ingresa tu correo electrónico.")
            !EMAIL_REGEX.matches(trimmedEmail) -> put(
                FIELD_EMAIL,
                "Ingresa un correo electrónico válido."
            )
        }

        when {
            password.isBlank() -> put(FIELD_PASSWORD, "Crea una contraseña de al menos $MIN_PASSWORD_LENGTH caracteres.")
            password.trim().length < MIN_PASSWORD_LENGTH -> put(
                FIELD_PASSWORD,
                "La contraseña debe tener al menos $MIN_PASSWORD_LENGTH caracteres."
            )
        }
    }

    /**
     * Valida el correo obligatorio para recuperación de contraseña y reenvío de verificación.
     */
    fun validateEmailRequired(email: String): Map<String, String> = buildMap {
        val trimmed = email.trim()
        when {
            trimmed.isEmpty() -> put(FIELD_EMAIL, "Ingresa el correo electrónico de tu cuenta.")
            !EMAIL_REGEX.matches(trimmed) -> put(FIELD_EMAIL, "Ingresa un correo electrónico válido.")
        }
    }

    /**
     * Valida la edición de datos del perfil del cliente.
     *
     * Nombre y RIF/cédula son obligatorios; correo de contacto y teléfono se validan solo si
     * contienen texto.
     */
    fun validateProfileEdit(
        name: String,
        taxId: String,
        contactEmail: String,
        phone: String
    ): Map<String, String> = buildMap {
        val trimmedName = name.trim()
        when {
            trimmedName.isEmpty() -> put(FIELD_NAME, "Ingresa tu nombre o razón social.")
            trimmedName.length < MIN_NAME_LENGTH -> put(
                FIELD_NAME,
                "El nombre debe tener al menos $MIN_NAME_LENGTH caracteres."
            )
        }

        val trimmedTaxId = taxId.trim()
        when {
            trimmedTaxId.isEmpty() -> put(FIELD_TAX_ID, "Ingresa tu cédula o RIF.")
            !TAX_ID_REGEX.matches(trimmedTaxId) -> put(
                FIELD_TAX_ID,
                "Formato inválido. Ejemplo: V-18456789 o J-12345678-9."
            )
        }

        val trimmedEmail = contactEmail.trim()
        if (trimmedEmail.isNotEmpty() && !EMAIL_REGEX.matches(trimmedEmail)) {
            put(FIELD_EMAIL, "Ingresa un correo de contacto válido.")
        }

        val trimmedPhone = phone.trim()
        if (trimmedPhone.isNotEmpty() && !isValidPhone(trimmedPhone)) {
            put(FIELD_PHONE, "Ingresa un número de teléfono válido (ej. 0414-1234567).")
        }
    }

    /**
     * Valida la dirección de entrega cuando el pedido se solicita bajo modalidad de despacho.
     */
    fun validateDeliveryAddress(
        deliveryMode: DeliveryMode,
        address: String
    ): Map<String, String> = buildMap {
        if (deliveryMode != DeliveryMode.DISPATCH) return@buildMap
        val trimmed = address.trim()
        when {
            trimmed.isEmpty() -> put(FIELD_ADDRESS, "Ingresa la dirección de entrega para continuar.")
            trimmed.length < MIN_ADDRESS_LENGTH -> put(
                FIELD_ADDRESS,
                "La dirección debe tener al menos $MIN_ADDRESS_LENGTH caracteres."
            )
            trimmed.length > MAX_ADDRESS_LENGTH -> put(
                FIELD_ADDRESS,
                "La dirección no puede superar $MAX_ADDRESS_LENGTH caracteres."
            )
        }
    }

    /**
     * Valida dirección y receptor autorizado cuando un pedido en línea (`placeOrder`)
     * se confirma con modalidad de despacho (`DELIVERY`, `GC-05`).
     */
    fun validateDeliveryDetails(
        deliveryMode: DeliveryMode,
        address: String,
        authorizedReceiver: String
    ): Map<String, String> = buildMap {
        if (deliveryMode != DeliveryMode.DISPATCH) return@buildMap
        putAll(validateDeliveryAddress(deliveryMode, address))
        val trimmedReceiver = authorizedReceiver.trim()
        when {
            trimmedReceiver.isEmpty() -> put(
                FIELD_AUTHORIZED_RECEIVER,
                "Indica quién recibirá el pedido."
            )
            trimmedReceiver.length < MIN_NAME_LENGTH -> put(
                FIELD_AUTHORIZED_RECEIVER,
                "Ingresa el nombre completo de quien recibe."
            )
            trimmedReceiver.length > MAX_AUTHORIZED_RECEIVER_LENGTH -> put(
                FIELD_AUTHORIZED_RECEIVER,
                "El nombre del receptor no puede superar $MAX_AUTHORIZED_RECEIVER_LENGTH caracteres."
            )
        }
    }

    /**
     * Valida los datos del vehículo antes de guardarlo en Mis Vehículos.
     */
    fun validateVehicle(
        variantName: String?,
        variantValue: String,
        plate: String
    ): Map<String, String> = buildMap {
        if (!variantName.isNullOrBlank() && variantValue.isBlank()) {
            put(FIELD_VARIANT, "Selecciona $variantName para guardar este vehículo.")
        }
        val trimmedPlate = plate.trim()
        if (trimmedPlate.isNotEmpty() &&
            (!PLATE_REGEX.matches(trimmedPlate) || trimmedPlate.none { it.isLetterOrDigit() })
        ) {
            put(FIELD_PLATE, "La placa debe tener entre 5 y 10 caracteres alfanuméricos.")
        }
    }

    /**
     * Valida que la dirección del servidor esté informada y tenga formato de host/URL válido sin espacios.
     */
    fun validateServerUrl(rawUrl: String): Map<String, String> = buildMap {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            put(FIELD_SERVER_URL, "Ingresa la dirección del servidor.")
            return@buildMap
        }
        if (trimmed.any { it.isWhitespace() }) {
            put(FIELD_SERVER_URL, "La dirección del servidor no debe contener espacios.")
            return@buildMap
        }

        val schemeIndex = trimmed.indexOf("://")
        val candidate = if (schemeIndex >= 0) {
            val scheme = trimmed.substring(0, schemeIndex).lowercase(Locale.ROOT)
            if (scheme != "http" && scheme != "https") {
                put(FIELD_SERVER_URL, "Usa una dirección http:// o https:// válida.")
                return@buildMap
            }
            trimmed
        } else {
            "http://$trimmed"
        }

        val parsed = candidate.toHttpUrlOrNull()
        if (parsed == null || !isValidServerHost(parsed.host)) {
            put(
                FIELD_SERVER_URL,
                "Ingresa una dirección de servidor válida (ej. https://servidor.com)."
            )
        }
    }

    /**
     * Valida el texto de consulta o aclaración para el asistente de repuestos.
     */
    fun validateAssistantText(
        rawText: String,
        maxLength: Int = 1000
    ): Map<String, String> = buildMap {
        when {
            rawText.trim().isEmpty() -> put(FIELD_ASSISTANT_TEXT, "Describe el repuesto que buscas.")
            rawText.length > maxLength -> put(FIELD_ASSISTANT_TEXT, "Máximo $maxLength caracteres.")
        }
    }

    /**
     * Normaliza el nombre de campo devuelto por el servidor hacia la clave usada en formularios
     * de autenticación.
     */
    fun normalizeAuthField(backendField: String?, isRegistration: Boolean): String? {
        return when (backendField?.trim()?.lowercase(Locale.ROOT)) {
            "login", "username", "identifier" -> if (isRegistration) FIELD_EMAIL else FIELD_IDENTIFIER
            "email", "contactemail" -> if (isRegistration) FIELD_EMAIL else FIELD_IDENTIFIER
            "password", "newpassword" -> FIELD_PASSWORD
            "name", "fullname" -> FIELD_NAME
            "taxid", "documentid", "rif", "cedula" -> FIELD_TAX_ID
            else -> null
        }
    }

    /**
     * Normaliza el nombre de campo devuelto por el servidor hacia la clave usada en el formulario
     * de edición de perfil.
     */
    fun normalizeProfileField(backendField: String?): String? {
        return when (backendField?.trim()?.lowercase(Locale.ROOT)) {
            "taxid", "documentid" -> FIELD_TAX_ID
            "name", "fullname" -> FIELD_NAME
            "email", "contactemail" -> FIELD_EMAIL
            "phone", "telephone" -> FIELD_PHONE
            "address" -> FIELD_ADDRESS
            else -> null
        }
    }

    /**
     * Normaliza el nombre de campo devuelto por el servidor en `placeOrder` (`VAL-001`).
     */
    fun normalizeOrderField(backendField: String?): String? {
        return when (backendField?.trim()?.lowercase(Locale.ROOT)) {
            "deliveryaddress", "address" -> FIELD_ADDRESS
            "authorizedreceiver", "receiver" -> FIELD_AUTHORIZED_RECEIVER
            else -> null
        }
    }

    private fun isValidPhone(phone: String): Boolean {
        if (!PHONE_ALLOWED_CHARS_REGEX.matches(phone)) return false
        val digitCount = phone.count { it.isDigit() }
        return digitCount in MIN_PHONE_DIGITS..MAX_PHONE_DIGITS
    }

    private fun isValidServerHost(host: String): Boolean {
        if (host.isBlank()) return false
        if (host.equals("localhost", ignoreCase = true)) return true
        if (IPV4_REGEX.matches(host)) {
            return host.split('.').all { octet -> octet.toIntOrNull() in 0..255 }
        }
        val labels = host.split('.')
        return labels.size >= 2 &&
            labels.all { it.isNotEmpty() && DOMAIN_LABEL_REGEX.matches(it) } &&
            labels.last().length >= 2
    }
}

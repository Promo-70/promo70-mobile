package com.example.promo70.domain

import com.example.promo70.model.DeliveryMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas unitarias para [KarsysFormValidators] cubriendo campos obligatorios, formatos válidos
 * e inválidos en cada formulario de la app móvil.
 */
class KarsysFormValidatorsTest {

    @Test
    fun validateLogin_flagsBlankIdentifierAndPassword_andAcceptsValidCredentials() {
        val emptyErrors = KarsysFormValidators.validateLogin("   ", "")
        assertTrue(emptyErrors.containsKey(KarsysFormValidators.FIELD_IDENTIFIER))
        assertTrue(emptyErrors.containsKey(KarsysFormValidators.FIELD_PASSWORD))

        val validErrors = KarsysFormValidators.validateLogin("ana@example.test", "clave-segura-1")
        assertTrue(validErrors.isEmpty())
    }

    @Test
    fun validateRegistration_flagsAllMissingFieldsAndInvalidFormats() {
        val emptyErrors = KarsysFormValidators.validateRegistration("", "", "", "")
        assertEquals(
            setOf(
                KarsysFormValidators.FIELD_NAME,
                KarsysFormValidators.FIELD_TAX_ID,
                KarsysFormValidators.FIELD_EMAIL,
                KarsysFormValidators.FIELD_PASSWORD
            ),
            emptyErrors.keys
        )

        val invalidErrors = KarsysFormValidators.validateRegistration(
            name = "A",
            documentId = "123",
            email = "correo-invalido",
            password = "1234567"
        )
        assertEquals(
            setOf(
                KarsysFormValidators.FIELD_NAME,
                KarsysFormValidators.FIELD_TAX_ID,
                KarsysFormValidators.FIELD_EMAIL,
                KarsysFormValidators.FIELD_PASSWORD
            ),
            invalidErrors.keys
        )

        val valid = KarsysFormValidators.validateRegistration(
            name = "Juan Pérez",
            documentId = "V-18456789",
            email = "juan.perez@example.test",
            password = "clave-segura-1"
        )
        assertTrue(valid.isEmpty())

        val validRif = KarsysFormValidators.validateRegistration(
            name = "Taller Motriz CA",
            documentId = "J-12345678-9",
            email = "taller@karsys.com",
            password = "password123"
        )
        assertTrue(validRif.isEmpty())
    }

    @Test
    fun validateEmailRequired_flagsEmptyOrMalformedEmail() {
        assertTrue(
            KarsysFormValidators.validateEmailRequired("").containsKey(KarsysFormValidators.FIELD_EMAIL)
        )
        assertTrue(
            KarsysFormValidators.validateEmailRequired("ana.perez").containsKey(KarsysFormValidators.FIELD_EMAIL)
        )
        assertTrue(
            KarsysFormValidators.validateEmailRequired("ana@example.test").isEmpty()
        )
    }

    @Test
    fun validateProfileEdit_validatesRequiredFieldsAndOptionalContactFormats() {
        val invalid = KarsysFormValidators.validateProfileEdit(
            name = "",
            taxId = "XX",
            contactEmail = "no-es-correo",
            phone = "123"
        )
        assertEquals(
            setOf(
                KarsysFormValidators.FIELD_NAME,
                KarsysFormValidators.FIELD_TAX_ID,
                KarsysFormValidators.FIELD_EMAIL,
                KarsysFormValidators.FIELD_PHONE
            ),
            invalid.keys
        )

        // Correo de contacto y teléfono vacíos son opcionales cuando nombre y RIF son válidos
        val minimalValid = KarsysFormValidators.validateProfileEdit(
            name = "Ana Pérez",
            taxId = "V12345678",
            contactEmail = "",
            phone = ""
        )
        assertTrue(minimalValid.isEmpty())

        val fullValid = KarsysFormValidators.validateProfileEdit(
            name = "Ana Pérez",
            taxId = "V-12345678",
            contactEmail = "contacto@example.test",
            phone = "+58 414-1234567"
        )
        assertTrue(fullValid.isEmpty())
    }

    @Test
    fun validateDeliveryAddress_requiresAddressOnlyForDispatch() {
        assertTrue(
            KarsysFormValidators.validateDeliveryAddress(DeliveryMode.STORE_PICKUP, "").isEmpty()
        )
        assertTrue(
            KarsysFormValidators.validateDeliveryAddress(DeliveryMode.DISPATCH, "")
                .containsKey(KarsysFormValidators.FIELD_ADDRESS)
        )
        assertTrue(
            KarsysFormValidators.validateDeliveryAddress(DeliveryMode.DISPATCH, "Av.")
                .containsKey(KarsysFormValidators.FIELD_ADDRESS)
        )
        assertTrue(
            KarsysFormValidators.validateDeliveryAddress(
                DeliveryMode.DISPATCH,
                "Av. Francisco de Miranda, Chacao"
            ).isEmpty()
        )
    }

    @Test
    fun validateVehicle_requiresDeterminantVariantAndValidOptionalPlate() {
        val missingVariantAndBadPlate = KarsysFormValidators.validateVehicle(
            variantName = "Motorización",
            variantValue = "",
            plate = "A1!"
        )
        assertTrue(missingVariantAndBadPlate.containsKey(KarsysFormValidators.FIELD_VARIANT))
        assertTrue(missingVariantAndBadPlate.containsKey(KarsysFormValidators.FIELD_PLATE))

        val validWithoutPlate = KarsysFormValidators.validateVehicle(
            variantName = "Motorización",
            variantValue = "1.6L DOHC",
            plate = ""
        )
        assertTrue(validWithoutPlate.isEmpty())

        val validWithPlate = KarsysFormValidators.validateVehicle(
            variantName = null,
            variantValue = "",
            plate = "AB123CD"
        )
        assertTrue(validWithPlate.isEmpty())
    }

    @Test
    fun validateServerUrl_rejectsBlankSpacesBadSchemesAndInvalidHosts_andAcceptsValidUrls() {
        listOf("", "   ", "https://mi servidor.com", "ftp://servidor.com", "http://bad host", "not_a_host")
            .forEach { badUrl ->
                assertTrue(
                    "Expected error for '$badUrl'",
                    KarsysFormValidators.validateServerUrl(badUrl)
                        .containsKey(KarsysFormValidators.FIELD_SERVER_URL)
                )
            }

        listOf(
            "https://promo70api.example.com",
            "http://10.0.2.2:3000",
            "http://127.0.0.1:3000",
            "localhost:3000",
            "api.karsys.com"
        ).forEach { goodUrl ->
            assertTrue(
                "Expected valid for '$goodUrl'",
                KarsysFormValidators.validateServerUrl(goodUrl).isEmpty()
            )
        }
    }

    @Test
    fun validateAssistantText_enforcesRequiredAndMaxLength() {
        assertEquals(
            "Describe el repuesto que buscas.",
            KarsysFormValidators.validateAssistantText("   ")[KarsysFormValidators.FIELD_ASSISTANT_TEXT]
        )
        assertEquals(
            "Máximo 1000 caracteres.",
            KarsysFormValidators.validateAssistantText("a".repeat(1001))[KarsysFormValidators.FIELD_ASSISTANT_TEXT]
        )
        assertTrue(KarsysFormValidators.validateAssistantText("Pastillas de freno Aveo 2012").isEmpty())
    }

    @Test
    fun fieldNormalizers_mapBackendFieldNamesToFormKeys() {
        assertEquals(
            KarsysFormValidators.FIELD_IDENTIFIER,
            KarsysFormValidators.normalizeAuthField("login", isRegistration = false)
        )
        assertEquals(
            KarsysFormValidators.FIELD_EMAIL,
            KarsysFormValidators.normalizeAuthField("email", isRegistration = true)
        )
        assertEquals(
            KarsysFormValidators.FIELD_TAX_ID,
            KarsysFormValidators.normalizeAuthField("taxId", isRegistration = true)
        )
        assertEquals(
            KarsysFormValidators.FIELD_EMAIL,
            KarsysFormValidators.normalizeProfileField("contactEmail")
        )
        assertEquals(
            KarsysFormValidators.FIELD_PHONE,
            KarsysFormValidators.normalizeProfileField("telephone")
        )
        assertEquals(
            KarsysFormValidators.FIELD_ADDRESS,
            KarsysFormValidators.normalizeOrderField("deliveryAddress")
        )
        assertEquals(
            KarsysFormValidators.FIELD_AUTHORIZED_RECEIVER,
            KarsysFormValidators.normalizeOrderField("authorizedReceiver")
        )
    }

    @Test
    fun validateDeliveryDetails_requiresAddressAndReceiverOnlyForDispatch() {
        assertTrue(
            KarsysFormValidators.validateDeliveryDetails(DeliveryMode.STORE_PICKUP, "", "").isEmpty()
        )

        val missingBoth = KarsysFormValidators.validateDeliveryDetails(DeliveryMode.DISPATCH, "", "")
        assertEquals(
            setOf(
                KarsysFormValidators.FIELD_ADDRESS,
                KarsysFormValidators.FIELD_AUTHORIZED_RECEIVER
            ),
            missingBoth.keys
        )

        val tooLong = KarsysFormValidators.validateDeliveryDetails(
            deliveryMode = DeliveryMode.DISPATCH,
            address = "A".repeat(501),
            authorizedReceiver = "B".repeat(151)
        )
        assertEquals(
            setOf(
                KarsysFormValidators.FIELD_ADDRESS,
                KarsysFormValidators.FIELD_AUTHORIZED_RECEIVER
            ),
            tooLong.keys
        )

        val valid = KarsysFormValidators.validateDeliveryDetails(
            deliveryMode = DeliveryMode.DISPATCH,
            address = "Av. Lara con Calle 5, Barquisimeto",
            authorizedReceiver = "Carlos Mendoza"
        )
        assertTrue(valid.isEmpty())
    }
}

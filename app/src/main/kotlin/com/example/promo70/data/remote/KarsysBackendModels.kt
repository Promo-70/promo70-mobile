package com.example.promo70.data.remote

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.jsonPrimitive

/**
 * Serializer tolerante para escalares `BigInt` / `Decimal` que el servidor puede emitir
 * como texto (`"42"`, `"8.50"`) o número JSON sin comillas.
 */
object FlexibleStringSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleString", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: String) {
        encoder.encodeString(value)
    }

    override fun deserialize(decoder: Decoder): String {
        return if (decoder is JsonDecoder) {
            decoder.decodeJsonElement().jsonPrimitive.content
        } else {
            decoder.decodeString()
        }
    }
}

typealias ScalarString = @Serializable(with = FlexibleStringSerializer::class) String

// =========================================================================
// Vehicles & ClientCars
// =========================================================================

@Serializable
data class EngineDto(
    val id: ScalarString,
    val code: String,
    val displacementL: ScalarString
)

@Serializable
data class CarBrandRefDto(
    val id: ScalarString,
    val name: String
)

@Serializable
data class CarModelRefDto(
    val id: ScalarString,
    val name: String,
    val carBrand: CarBrandRefDto
)

@Serializable
data class CarDto(
    val id: ScalarString,
    val carModelId: ScalarString,
    val yearFrom: Int,
    val yearTo: Int? = null,
    val transmission: String? = null,
    val versionTrim: String? = null,
    val engine: EngineDto,
    val carModel: CarModelRefDto
)

@Serializable
data class ClientCarDto(
    val id: ScalarString,
    val publicId: String,
    val partnerId: ScalarString,
    val carId: ScalarString,
    val alias: String? = null,
    val licensePlate: String? = null,
    val isActive: Boolean = true,
    val car: CarDto
)

@Serializable
data class ClientCarsQueryData(val clientCars: List<ClientCarDto> = emptyList())

@Serializable
data class CreateClientCarData(val createClientCar: ClientCarDto)

@Serializable
data class UpdateClientCarData(val updateClientCar: ClientCarDto)

@Serializable
data class TechnicalSourceRefDto(
    val title: String,
    val version: String
)

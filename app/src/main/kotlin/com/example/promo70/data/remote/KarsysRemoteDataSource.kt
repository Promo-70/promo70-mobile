package com.example.promo70.data.remote

import com.example.promo70.model.SavedVehicle
import java.util.Locale
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Fuente de datos remota GraphQL para el backend NestJS + Prisma de Karsys.
 *
 * Cumple RN-19 y RN-24: nunca solicita ni almacena `costUsd`, márgenes ni ubicaciones de almacén.
 * El CRUD de `clientCars` permanece hasta la fase que deja "Mis Vehículos" solo en el dispositivo.
 */
class KarsysRemoteDataSource(
    private val client: KarsysGraphQlClient = KarsysGraphQlClient()
) {

    suspend fun checkReadiness(baseUrl: String): Boolean = client.checkReadiness(baseUrl)

    suspend fun fetchClientCars(
        baseUrl: String,
        partnerId: String,
        accessToken: String? = null
    ): List<SavedVehicle> {
        val vars = buildJsonObject { put("partnerId", partnerId) }
        val rows = client.execute(
            baseUrl = baseUrl,
            query = CLIENT_CARS_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = ClientCarsQueryData.serializer()
        ).clientCars
        return rows.map { dto ->
            val variantLabel = formatCarVariantLabel(dto.car)
            SavedVehicle(
                publicId = dto.publicId,
                brand = dto.car.carModel.carBrand.name,
                model = dto.car.carModel.name,
                year = dto.car.yearFrom,
                variantName = "Motorización",
                variantValue = variantLabel,
                alias = dto.alias.orEmpty(),
                plate = dto.licensePlate.orEmpty(),
                carId = dto.carId,
                backendId = dto.id
            )
        }
    }

    suspend fun createClientCar(
        baseUrl: String,
        partnerId: String,
        carId: String,
        publicId: String,
        alias: String,
        plate: String,
        accessToken: String? = null
    ): SavedVehicle {
        val vars = buildJsonObject {
            put("data", buildJsonObject {
                put("publicId", publicId)
                put("partnerId", partnerId)
                put("carId", carId)
                put("isActive", true)
                if (alias.isNotBlank()) put("alias", alias.trim())
                if (plate.isNotBlank()) put("licensePlate", plate.trim().uppercase())
            })
        }
        val dto = client.execute(
            baseUrl = baseUrl,
            query = CREATE_CLIENT_CAR_MUTATION,
            variables = vars,
            accessToken = accessToken,
            deserializer = CreateClientCarData.serializer()
        ).createClientCar
        return SavedVehicle(
            publicId = dto.publicId,
            brand = dto.car.carModel.carBrand.name,
            model = dto.car.carModel.name,
            year = dto.car.yearFrom,
            variantName = "Motorización",
            variantValue = formatCarVariantLabel(dto.car),
            alias = dto.alias.orEmpty(),
            plate = dto.licensePlate.orEmpty(),
            carId = dto.carId,
            backendId = dto.id
        )
    }

    suspend fun deactivateClientCar(
        baseUrl: String,
        clientCarBackendId: String,
        accessToken: String? = null
    ) {
        val vars = buildJsonObject { put("id", clientCarBackendId) }
        client.execute(
            baseUrl = baseUrl,
            query = DEACTIVATE_CLIENT_CAR_MUTATION,
            variables = vars,
            accessToken = accessToken,
            deserializer = UpdateClientCarData.serializer()
        )
    }

    companion object {
        private fun formatCarVariantLabel(car: CarDto): String {
            val parts = buildList {
                if (car.engine.displacementL.isNotBlank()) add("${car.engine.displacementL}L")
                if (car.engine.code.isNotBlank()) add(car.engine.code)
                if (!car.transmission.isNullOrBlank()) add(car.transmission)
                if (!car.versionTrim.isNullOrBlank()) add(car.versionTrim)
            }
            return parts.joinToString(" · ")
        }

        private val IMAGE_SPEC_KEYS = setOf("imageurl", "image_url", "image", "photourl", "photo_url")

        internal fun normalizeValidImageUrl(raw: String?): String? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            val parsed = trimmed.toHttpUrlOrNull() ?: return null
            return if (parsed.scheme == "http" || parsed.scheme == "https") {
                parsed.toString()
            } else {
                null
            }
        }

        internal fun extractImageUrlFromTechnicalSpecs(specs: JsonElement?): String? {
            val obj = runCatching { specs?.jsonObject }.getOrNull() ?: return null
            for ((key, value) in obj.entries) {
                if (key.lowercase(Locale.ROOT) in IMAGE_SPEC_KEYS) {
                    val raw = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
                    normalizeValidImageUrl(raw)?.let { return it }
                }
            }
            return null
        }

        private const val CLIENT_CARS_QUERY = """
            query ClientCars(${"$"}partnerId: BigInt!) {
              clientCars(where: { partnerId: ${"$"}partnerId, isActive: true }, take: 100) {
                id
                publicId
                partnerId
                carId
                alias
                licensePlate
                isActive
                car {
                  id
                  carModelId
                  yearFrom
                  yearTo
                  transmission
                  versionTrim
                  engine {
                    id
                    code
                    displacementL
                  }
                  carModel {
                    id
                    name
                    carBrand {
                      id
                      name
                    }
                  }
                }
              }
            }
        """

        private const val CREATE_CLIENT_CAR_MUTATION = """
            mutation CreateClientCar(${"$"}data: ClientCarCreateInput!) {
              createClientCar(data: ${"$"}data) {
                id
                publicId
                partnerId
                carId
                alias
                licensePlate
                isActive
                car {
                  id
                  carModelId
                  yearFrom
                  yearTo
                  transmission
                  versionTrim
                  engine {
                    id
                    code
                    displacementL
                  }
                  carModel {
                    id
                    name
                    carBrand {
                      id
                      name
                    }
                  }
                }
              }
            }
        """

        private const val DEACTIVATE_CLIENT_CAR_MUTATION = """
            mutation DeactivateClientCar(${"$"}id: BigInt!) {
              updateClientCar(id: ${"$"}id, data: { isActive: false }) {
                id
                publicId
                partnerId
                carId
                alias
                licensePlate
                isActive
                car {
                  id
                  carModelId
                  yearFrom
                  yearTo
                  transmission
                  versionTrim
                  engine {
                    id
                    code
                    displacementL
                  }
                  carModel {
                    id
                    name
                    carBrand {
                      id
                      name
                    }
                  }
                }
              }
            }
        """
    }
}

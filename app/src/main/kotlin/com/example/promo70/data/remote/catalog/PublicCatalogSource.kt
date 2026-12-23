package com.example.promo70.data.remote.catalog

import com.example.promo70.BuildConfig
import com.example.promo70.data.remote.KarsysGraphQlClient
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** El catálogo de inicio todavía no está publicado en el backend. */
class FeatureUnavailableException(
    message: String = "Disponible próximamente"
) : Exception(message)

@Serializable
private data class PublicCategoriesData(
    val publicCategories: List<PublicCategoryDto> = emptyList()
)

@Serializable
private data class PublicProductsData(
    val publicProducts: List<PublicProductDto> = emptyList()
)

/**
 * Catálogo de inicio detrás de [BuildConfig.FEATURE_PUBLIC_CATALOG].
 * Con la bandera apagada no toca la red.
 */
class PublicCatalogSource(
    private val client: KarsysGraphQlClient = KarsysGraphQlClient(),
    private val enabled: Boolean = BuildConfig.FEATURE_PUBLIC_CATALOG
) {

    suspend fun categories(baseUrl: String): List<PublicCategoryDto> {
        requireEnabled()
        return client.execute(
            baseUrl = baseUrl,
            query = PUBLIC_CATEGORIES_QUERY,
            deserializer = PublicCategoriesData.serializer()
        ).publicCategories
    }

    suspend fun products(
        baseUrl: String,
        categoryId: String? = null,
        search: String? = null,
        skip: Int = 0,
        take: Int = 100
    ): List<PublicProductDto> {
        requireEnabled()
        val vars = buildJsonObject {
            if (!categoryId.isNullOrBlank()) put("categoryId", categoryId)
            if (!search.isNullOrBlank()) put("search", search.trim())
            put("skip", skip)
            put("take", take)
        }
        return client.execute(
            baseUrl = baseUrl,
            query = PUBLIC_PRODUCTS_QUERY,
            variables = vars,
            deserializer = PublicProductsData.serializer()
        ).publicProducts
    }

    private fun requireEnabled() {
        if (!enabled) throw FeatureUnavailableException()
    }

    companion object {
        /**
         * Contrato provisional pedido al backend (diseño, sección 6).
         * Si el backend publica otros nombres, solo cambian estas constantes.
         */
        private const val PUBLIC_CATEGORIES_QUERY = """
            query PublicCategories {
              publicCategories {
                id
                name
                slug
                parentId
                determinantVariableName
              }
            }
        """

        /** Contrato provisional: mismos campos públicos que la búsqueda (RN-19). */
        private const val PUBLIC_PRODUCTS_QUERY = """
            query PublicProducts(${"$"}categoryId: BigInt, ${"$"}search: String, ${"$"}skip: Int, ${"$"}take: Int) {
              publicProducts(categoryId: ${"$"}categoryId, search: ${"$"}search, skip: ${"$"}skip, take: ${"$"}take) {
                id
                oemCode
                name
                manufacturerBrand
                description
                availability
                category {
                  name
                  slug
                }
                alternateCodes
                technicalSpecs
                price {
                  quoteRequired
                  rateDate
                  rateValue
                  quoteMessage
                  usd
                  ves
                }
                equivalents {
                  id
                  oemCode
                  name
                  manufacturerBrand
                  availability
                  price {
                    quoteRequired
                    rateDate
                    rateValue
                    quoteMessage
                    usd
                    ves
                  }
                }
              }
            }
        """
    }
}

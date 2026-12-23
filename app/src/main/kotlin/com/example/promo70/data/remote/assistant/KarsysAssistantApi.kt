package com.example.promo70.data.remote.assistant

import com.example.promo70.data.remote.KarsysGraphQlClient
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Operaciones públicas del asistente. El token es opcional: un visitante también puede preguntar.
 */
class KarsysAssistantApi(
    private val client: KarsysGraphQlClient = KarsysGraphQlClient()
) {

    suspend fun ask(
        baseUrl: String,
        text: String,
        carId: String?,
        vehicleText: String?,
        accessToken: String?
    ): AssistantAnswerDto {
        val vars = buildJsonObject {
            put(
                "input",
                buildJsonObject {
                    put("text", text)
                    put("channel", "MOBILE")
                    if (!carId.isNullOrBlank()) put("carId", carId)
                    if (!vehicleText.isNullOrBlank()) put("vehicleText", vehicleText)
                }
            )
        }
        return client.execute(
            baseUrl = baseUrl,
            query = ASK_ASSISTANT_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = AskAssistantData.serializer()
        ).askAssistant
    }

    suspend fun confirm(
        baseUrl: String,
        queryId: String,
        productPublicId: String,
        accessToken: String?
    ): AssistantConfirmationDto {
        val vars = buildJsonObject {
            put("queryId", queryId)
            put("productId", productPublicId)
        }
        return client.execute(
            baseUrl = baseUrl,
            query = CONFIRM_MUTATION,
            variables = vars,
            accessToken = accessToken,
            deserializer = ConfirmAssistantData.serializer()
        ).confirmAssistantCandidate
    }

    companion object {
        private val ASK_ASSISTANT_QUERY = """
            query AskAssistant(${'$'}input: AskAssistantInput!) {
              askAssistant(input: ${'$'}input) {
                queryId status clarification message lowConfidence fallback fallbackOperations
                candidates {
                  confidence suggestion
                  product { id oemCode name manufacturerBrand availability price { usd ves quoteRequired } }
                  sources { title version page section }
                }
              }
            }
        """.trimIndent()

        private val CONFIRM_MUTATION = """
            mutation ConfirmAssistantCandidate(${'$'}queryId: ID!, ${'$'}productId: ID!) {
              confirmAssistantCandidate(queryId: ${'$'}queryId, productId: ${'$'}productId) {
                queryId productId confirmed
              }
            }
        """.trimIndent()
    }
}

package com.example.promo70.domain

import kotlinx.serialization.Serializable

/**
 * Permisos efectivos del usuario autenticado (`myPermissions`), con las mismas reglas de comodín
 * que el backend (`src/rbac/wildcards.ts`):
 * - `*` concede todo;
 * - `<modulo>.*` concede todo código bajo `<modulo>.`;
 * - comodín por segmento (`*.*.read` concede la acción `read` en cualquier código de tres segmentos).
 */
@Serializable
data class PermissionSet(val codes: Set<String> = emptySet()) {

    fun allows(code: String): Boolean = codes.any { granted -> matches(granted, code) }

    private fun matches(granted: String, required: String): Boolean {
        if (granted.isEmpty() || required.isEmpty()) return false
        if (granted == "*" || granted == required) return true

        if (granted.endsWith(".*")) {
            val prefix = granted.dropLast(1)
            if (required.startsWith(prefix)) return true
        }

        val grantedParts = granted.split('.')
        val requiredParts = required.split('.')
        if (grantedParts.size != requiredParts.size) return false

        return grantedParts.indices.all { index ->
            grantedParts[index] == "*" || grantedParts[index] == requiredParts[index]
        }
    }

    companion object {
        val NONE = PermissionSet(emptySet())
    }
}

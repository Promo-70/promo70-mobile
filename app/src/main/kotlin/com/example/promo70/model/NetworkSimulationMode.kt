package com.example.promo70.model

/**
 * Modos de conectividad del entorno de demostración móvil (RN-17, RNF-04).
 */
enum class NetworkSimulationMode(val label: String) {
    ONLINE_OK("En línea"),
    OFFLINE("Sin conexión"),
    ONLINE_CONFLICT("Reconectar (Conflicto)")
}

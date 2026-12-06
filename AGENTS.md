# AGENTS.md — Guía de Arquitectura, Desarrollo y Estándares (`promo70-mobile`)

Este repositorio (`promo70-mobile`) forma parte del **Ecosistema inteligente para la gestión de repuestos automotrices — Karsys Motriz** (*"Su aliado en repuestos y soluciones"*, Equipo Promo 70 · UCLA SI-10254).

---

## 1. Stack Tecnológico Móvil Adoptado

Siguiendo el **Manual de Software - Arquitectura y estándares v1.1** con la adaptación acordada para el almacenamiento local en Android:
- **Lenguaje y UI:** Kotlin + Jetpack Compose (Material 3) + Navigation 3.
- **Arquitectura:** MVVM + Unidirectional Data Flow (`StateFlow` inmutable + eventos explícitos).
- **Almacenamiento Local Seguro (Excepción acordada):** Se utiliza el módulo ya implementado sobre **Jetpack DataStore** (`Typed DataStore` cifrado con **AES-256-GCM en Android Keystore** mediante `AndroidKeyStoreCryptoManager` + `Preferences DataStore`), prohibiendo estrictamente `EncryptedSharedPreferences`.
- **Serialización y Aritmética:** `kotlinx.serialization.json` y `BigDecimal` exacto sobre cadenas decimales (`Decimal`) para montos bimonetarios (`USD` / `VES`).

---

## 2. Identidad Visual Oficial (`Karsys Motriz`)

- **Familia tipográfica obligatoria:** `gg sans` (`Regular`, `Medium`, `SemiBold`, `Bold`) en `app/src/main/res/font/`.
- **Tokens centrales de color (`ui/theme/Color.kt`):**
  - `KarsysTurquoise` (`#007A93`) — Primario de marca, CTAs principales y estados activos.
  - `KarsysBurgundy` (`#6B0F1A`) — Secundario/acento, modo sin conexión, conflictos y acciones destructivas.
  - `KarsysSilverGray` (`#9BA3AB`) — Bordes, divisores, iconos inactivos y superficies sutiles.
  - `KarsysWhite` (`#FFFFFF`) — Superficies elevadas y texto sobre acentos oscuros.
  - `KarsysBlack` (`#0A0A0A`) — Texto principal de alto contraste, barra simuladora y cápsula de carrito.
  - *Prohibido dispersar literales hexadecimales fuera de `Color.kt`.*

---

## 3. Convenciones de Código y Reglas de Negocio

1. **Idioma:**
   - Código, clases, funciones, propiedades y enumeraciones en **inglés** (`PascalCase`, `camelCase`, `UPPER_SNAKE_CASE`).
   - Textos visibles al usuario y mensajes de error (`ÁREA-NNN`) en **español neutro**.
   - Documentación `KDoc` y comentarios en **español**.
2. **Reglas de Negocio Inquebrantables:**
   - **RN-01 / RN-02 / RN-03:** Exigir variable técnica determinante cuando el modelo la requiera; citar siempre fuente técnica verificada; el asistente IA propone candidatos con nivel de confianza y el usuario decide.
   - **RN-04 / RN-05:** USD como moneda base y conversión exacta en VES con tasa oficial BCV (`decimal(18,6)`), congelando `rateSnapshot` en el pedido.
   - **RN-17 / RNF-01 / RNF-04:** Operación sin conexión con indicación de antigüedad de stock, generación local de `UUIDv7` (`Idempotency-Key`) y conciliación de discrepancias (`PENDING_CONFLICT` / `SE-002`).
   - **RN-19 / RN-24:** Jamás exponer costos, márgenes ni ubicaciones físicas de almacén en la aplicación de clientes.
3. **Calidad y Pruebas (QA):**
   - Cobertura mínima $\ge 70\%$ en pruebas unitarias sobre toda lógica de negocio nueva o modificada (`./gradlew testDebugUnitTest`).

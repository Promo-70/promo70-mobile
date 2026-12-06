# Karsys Mobile (Clientes) · Promo 70

Aplicación móvil Android nativa para clientes de **Karsys Motriz** (*"Su aliado en repuestos y soluciones"*), implementada sobre el prototipo interactivo de clientes y alineada a las métricas del **Manual de Software - Arquitectura y estándares v1.1** (UCLA · SI-10254).

---

## 🎨 Identidad Visual y Estándares Aplicados

- **Tipografía Oficial:** Familia **`gg sans`** (`Regular`, `Medium`, `SemiBold`, `Bold`) integrada en `app/src/main/res/font/`.
- **Paleta Oficial Centralizada (`Color.kt`):**
  - `KarsysTurquoise` (`#007A93`), `KarsysBurgundy` (`#6B0F1A`), `KarsysSilverGray` (`#9BA3AB`), `KarsysWhite` (`#FFFFFF`), `KarsysBlack` (`#0A0A0A`) y tokens semánticos derivados sin colores hexadecimales dispersos.
- **Nomenclatura e Idioma:** Código y símbolos estrictamente en **inglés**, interfaz de usuario y catálogo de errores normalizados (`ÁREA-NNN`) en **español neutro**, y documentación `KDoc` en **español**.
- **Persistencia Local con Jetpack DataStore + Android Keystore:**
  - Sesión y credenciales cifradas con `AES-256-GCM` en hardware (`AndroidKeyStoreCryptoManager` + `EncryptedAuthSessionSerializer` + `DataStoreSessionRepository`).
  - Vehículos guardados, historial de recompra y cola local de pedidos offline persistidos en `userPreferencesDataStore`.

---

## 🧩 Módulos y Reglas de Negocio Implementadas

1. **Catálogo Abierto y Compatibilidad Vehicular (`RN-01`, `RN-02`, `RN-19`, `RN-24`):**
   - Navegación sin exigir inicio de sesión, filtro rápido por Marca/Modelo/Año/Variante o desde **Mis Vehículos**.
   - Validación inline obligatoria de **variable técnica determinante** (`Motorización`, `Tipo de caja`) antes de permitir agregar al carrito (`[CAT-001]`).
   - Ilustraciones vectoriales técnicas en Compose `Canvas`, grilla `OEM / Alterno / Equivalente` y cita de fuente técnica documentada (`Catálogo Brembo 2025`, `Gates`, `Aisin`, `Denso`, etc.).
2. **Economía Bimonetaria Exacta (`RN-04`, `RN-05`):**
   - Cálculo exacto con `BigDecimal` (`BimonetaryCalculator`) sobre montos `Decimal` en texto (`USD` + `VES` a tasa oficial BCV) y congelamiento de `rateSnapshot` en cada pedido.
3. **Asistente IA Multimodal (`RN-03`, `RNF-09`):**
   - Simulación interactiva de consulta por **Voz** y reconocimiento por **Foto de pieza**, con indicadores de confianza (`% match`), advertencia preventiva en rango `[0.50, 0.70)`, cita de fuente y degradación limpia cuando no hay red (`[IA-001]`).
4. **Continuidad Sin Conexión e Idempotencia (`RN-17`, `RNF-01`, `RNF-04`):**
   - Detección real de conectividad mediante `ConnectivityManager` (`AndroidNetworkConnectivityObserver`) y estado del servidor (`/ready`).
   - Encolamiento local de pedidos como `Pendiente de envío` con identificador **`UUIDv7`** (`UuidV7Generator`) y sincronización automática idempotente contra el backend GraphQL (`Unidades reservadas` o `En revisión por cambio` `[SE-002]` ante conflictos reales).
5. **Flujo Completo de 4 Pestañas + Auth Gate:**
   - **Catálogo**, **Mis Vehículos**, **Repetir** (recompra rápida en un toque) y **Pedidos** (con badge de atención y cancelación), incluyendo perfiles rápidos de demostración (*María Gómez · Particular* y *Taller Mecánico Carlos · Flota*).

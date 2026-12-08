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

---

## ⚙️ Configuración de Entorno y Conexión al Backend

Este proyecto es colaborativo; cada desarrollador mantiene su configuración local fuera de Git usando `.env`:

1. **Seleccionar Product Flavor (`environment`):**
   La aplicación define dos sabores en `app/build.gradle.kts` (instalables en paralelo en el mismo dispositivo):
   - **`remote`** (predeterminado, `com.example.promo70`, app *Karsys*): consume directamente el backend desplegado en `https://promo70api.amoreno.online` (`GET /health`, `GET /ready`, `POST /graphql`). Sobrescribible con `KARSYS_REMOTE_API_BASE_URL`.
   - **`local`** (`com.example.promo70.local`, app *Karsys Local*): consume tu backend local usando `KARSYS_API_BASE_URL` en `.env` (por defecto `http://10.0.2.2:3000`).

   Variantes disponibles: `remoteDebug`, `remoteRelease`, `localDebug`, `localRelease`.
   Pruebas unitarias: `./gradlew testRemoteDebugUnitTest testLocalDebugUnitTest`.

2. **Crear el archivo `.env` local en `promo70-mobile` (opcional para flavor `local`):**
   ```bash
   cp .env.example .env
   ```
   Ajusta `KARSYS_API_BASE_URL` según tu dispositivo (`http://10.0.2.2:3000` para emulador Android o `http://<TU_IP_LOCAL>:3000` para teléfono físico). Gradle lee `.env` (o `local.properties`) automáticamente al compilar `BuildConfig`.

2. **Levantar el backend (`promo70-backend`):**
   Usa las variables de referencia incluidas en [`.env.example`](.env.example) dentro de `promo70-backend/.env` (generando tu propio `AUTH_ACCESS_TOKEN_KEY` con `openssl rand -base64 48`):
   ```bash
   # Opción A: Docker Compose (PostgreSQL 18 + pgvector + API)
   docker compose up -d
   docker compose exec api pnpm db:seed

   # Opción B: Solo DB en Docker + API local
   docker compose up -d db
   pnpm install
   pnpm db:migrate:deploy
   pnpm db:seed
   pnpm start:dev
   ```
   También puedes cambiar la URL del backend en tiempo de ejecución tocando la franja superior de estado dentro de la app (`GET /ready`).

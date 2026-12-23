# Integración de la app móvil con la API GraphQL de Dev — Diseño

**Fecha:** 2026-12-22
**Repositorio:** `promo70-mobile` (rama base sugerida: `origin/dev`)
**Backend de referencia:** `promo70-backend`, rama `Dev`, commit `e80e85c` (`schema.gql` y `docs/bruno/`)

## 1. Intención

El backend anunció que ya se pueden integrar en Dev: autenticación completa, permisos, búsqueda de repuestos, precios bimonetarios, perfil de partner, cotizaciones y el asistente (en contingencia). La app móvil hoy funciona contra el backend usando el CRUD genérico (`users`, `partners`, `products`, `cars`, `sales`, `rates`…), que desde el RBAC (commit `95c25db`, 8 dic) exige permisos que un cliente registrado por sí mismo **no tiene** (no tiene roles). Resultado: con un cliente real, casi todas las llamadas actuales responden `FORBIDDEN`.

El objetivo es que la app funcione de punta a punta con un cliente sin roles usando solo las operaciones públicas o `ANY_AUTHENTICATED`, y que adopte el ciclo de sesión nuevo (refresh con rotación, logout, verificación de correo).

## 2. Objetivos

1. Autenticación y sesión con el contrato nuevo: `register` sin token + verificación de correo, `login` con `client: MOBILE`, `refreshToken` con rotación, `logout`, `logoutAll`, recuperación de contraseña.
2. Perfil de cliente desde `me { partnerId }`, `myPartner` y `updateMyPartner`; permisos desde `myPermissions`.
3. Búsqueda por código y por vehículo con `vehicleBrands` / `vehicleModels` / `vehicleYears` + `searchByVehicle`; tasa con `currentRate`; precio del cliente con `productPrice`.
4. Cotizaciones: solicitar, listar (`myQuotes`), convertir y recotizar.
5. Asistente con entrada de texto contra `askAssistant` / `confirmAssistantCandidate`, mostrando la contingencia.

## 3. No objetivos

- **Pedidos online** (GC-05: reserva de stock, pagos reportados). Se deja para después; la pestaña Pedidos no se rediseña en esta tanda.
- Importaciones masivas (no aplican a mobile).
- Backoffice (`client: BACKOFFICE`, expiración por inactividad): no aplica a la app de clientes.
- Verificar el correo o restablecer la contraseña **dentro** de la app: los enlaces del correo apuntan a la web (`WEB_PUBLIC_URL` + `/confirmar-correo?token=…`), no a la app. No se implementan deep links ni App Links.
- Sincronizar "Mis Vehículos" con el backend.

## 4. Anti-objetivos (sería un fracaso aunque "funcione")

- Exponer costos, márgenes, cantidades de stock o ubicaciones (RN-19 / RN-24).
- Calcular en el cliente los precios de una cotización: el servidor siempre pone los precios (`RequestQuoteInput` no acepta precios).
- Cerrar la sesión del usuario por una carrera entre dos refrescos: el refresh token es de un solo uso y reutilizarlo revoca toda la familia (`reason: REUSED`).
- Guardar el refresh token fuera del DataStore cifrado (AES-256-GCM en Android Keystore). Prohibido `EncryptedSharedPreferences`.
- Seguir llamando operaciones del CRUD genérico que ya sabemos que responden `FORBIDDEN` para un cliente.

## 5. Decisiones tomadas con el usuario

| Tema | Decisión |
|---|---|
| `requestQuote` exige `lines[].productId: BigInt` (id interno) y la app solo conoce el UUID público | **Pedir al backend** que acepte el UUID público en `QuoteLineInput`. La app se programa contra el UUID. |
| Catálogo de inicio (`products`, `productCategories` exigen `catalog.*.read`) | **Pedir al backend** versiones públicas de catálogo y categorías, sin costo, cantidades ni ubicaciones. La app mantiene el listado. |
| Pestaña Pedidos y carrito | **Se deja para después** (llega con GC-05). El carrito queda **solo local**: confirmar guarda el pedido como pendiente en el dispositivo y **no** intenta enviarlo (`createSale`, `createSaleLine`, `updateSale` y `sales` dejan de llamarse). |
| Convertir cotización | **Entra en la fase 4.** El pedido resultante (`CONFIRMED`) se muestra en "Mis cotizaciones" con estado "Confirmada"; la pestaña Pedidos no se toca. |
| "Mis Vehículos" (`clientCars` exige `vehicles.clientCar.read`) | **Solo en el dispositivo** (DataStore) hasta que el backend lo habilite. |
| Organización | **Un plan por fase**, en este orden: 1) Auth y sesión, 2) Perfil y permisos, 3) Búsqueda y precios, 4) Cotizaciones, 5) Asistente. |

## 6. Solicitudes al backend (bloqueantes de fases concretas)

Se entregan como un mensaje al equipo de backend antes de empezar la fase correspondiente:

1. **Fase 4:** `QuoteLineInput.productId` debe aceptar el id público (UUID) del producto, el mismo que devuelven `searchByCode`, `searchByVehicle` y `productPrice`. Alternativa aceptable: un campo nuevo `productPublicId: ID`.
2. **Fase 3:** una query pública de catálogo paginado que devuelva `PublicProduct` (los mismos campos que la búsqueda, RN-19) con filtro opcional por categoría y texto, y una query pública de categorías activas que devuelva `id`, `name`, `slug`, `parentId` y `determinantVariableName`. El `id` de categoría es el que espera `VehicleSearchInput.categoryId`.

Mientras una solicitud no esté resuelta, la fase que depende de ella programa contra el contrato pedido y deja la funcionalidad apagada con un mensaje "Disponible próximamente" en lugar de fallar.

## 7. Contrato del backend que se adopta (resumen)

- Endpoint único `POST {baseUrl}/graphql`. Errores con HTTP 200 en `errors[]`, `extensions.code` (`VAL-001`, `CONFLICT`, `NOT_FOUND`, `UNAUTHENTICATED`, `FORBIDDEN`, `ACCOUNT_LOCKED`, `EMAIL_NOT_VERIFIED`, `INVALID_VERIFICATION_TOKEN`, `TRANSACTION_BUSY`), `extensions.details { field, reason, requote }`, `extensions.reason` (`REUSED`, `SESSION_IDLE`, `RESET_LINK_INVALID`), `extensions.lockedUntil`, `extensions.traceId`.
- Idioma: la app ya envía `x-lang: es`; los mensajes del servidor llegan en español y se muestran tal cual.
- Escalares: `BigInt` y `Decimal` como texto; `DateTime` ISO 8601.
- `AuthPayload { accessToken, expiresIn, refreshToken, refreshExpiresIn, user: Me }`; `Me { id, username, email, fullName, emailVerified, roles, partnerId }`.
- `RegisterResult { user, verificationSent }`: **no** devuelve tokens; el login falla hasta confirmar el correo.
- Operaciones públicas: `register`, `login`, `refreshToken`, `verifyEmail`, `resendVerificationEmail`, `requestPasswordReset`, `resetPassword`, `searchByCode`, `searchByVehicle`, `vehicleBrands`, `vehicleModels`, `vehicleYears`, `currentRate`, `productPrice` (token opcional), `askAssistant` y `confirmAssistantCandidate` (token opcional).
- `ANY_AUTHENTICATED`: `me`, `myPermissions`, `logout`, `logoutAll`, `myPartner`, `updateMyPartner`, `myQuotes`, `quote`, `requestQuote`, `convertQuoteToOrder`, `requote`.
- Cotización vencida al convertir: `CONFLICT` en `validUntil` con `details.requote = true`.
- Asistente: hoy siempre `fallback = true`, `fallbackOperations = [searchByCode, searchByVehicle]`. Estados `ANSWER`, `CLARIFY` (el asistente pregunta primero, sin piezas) y `ABSTAIN`; la banda de confianza 0,50–0,70 se indica con `lowConfidence`, no con `CLARIFY`.

## 8. Diseño por fase

### Fase 1 — Autenticación y sesión
- `AuthSession` incorpora `refreshToken` real y `refreshExpiresAtEpochMillis`; se guarda en el DataStore cifrado existente.
- `login` envía `client: "MOBILE"`.
- **Refresco:** un único punto de refresco serializado (single-flight). Se refresca antes de que expire el access token y, como respaldo, al recibir `UNAUTHENTICATED` se refresca una vez y se reintenta la operación una vez. Si el refresco falla (incluido `REUSED`), se limpia la sesión y se pide iniciar sesión otra vez. No se reintenta en bucle.
- **Registro:** tras `register` se muestra "Revisa tu correo para confirmar la cuenta" con botón "Reenviar correo" (`resendVerificationEmail`). No hay sesión hasta que el usuario confirme en la web e inicie sesión.
- **Login sin verificar:** el backend responde `EMAIL_NOT_VERIFIED` (solo cuando la contraseña es correcta); se muestra el mensaje del servidor y la opción de reenviar.
- **Recuperar contraseña:** "¿Olvidaste tu contraseña?" llama a `requestPasswordReset` y muestra que llegará un enlace al correo (siempre responde `true`).
- **Cerrar sesión:** `logout(refreshToken)` y luego limpiar la sesión local aunque la llamada falle. Opción "Cerrar sesión en todos los dispositivos" con `logoutAll`.
- `ACCOUNT_LOCKED`: mostrar hasta cuándo (`lockedUntil`, hora local).
- El registro deja de crear/vincular partner con el CRUD genérico: el backend lo crea solo.
- **Cuentas demo:** dejan de auto-registrarse (el registro ya no da sesión). Se intenta `login`; si falla por cualquier motivo (red, credenciales, `EMAIL_NOT_VERIFIED`), se usa el modo demo local existente. *(Decisión del implementador del diseño.)*
- **Pedidos sin envío remoto:** `submitQuickOrder` y `syncPendingOrdersAndRefresh` dejan de llamar al CRUD de ventas; el pedido se guarda como `PENDING_OFFLINE` en el workspace local y el texto de estado aclara "Se enviará cuando los pedidos en línea estén disponibles". La cancelación de un pedido local solo cambia el estado local.

### Fase 2 — Perfil y permisos
- Tras login o refresco se cargan `me`, `myPartner` y `myPermissions`.
- `CustomerProfile` toma `partnerId`, `taxId`, `customerCategory`, teléfono y dirección de `myPartner`. `accountType` se deriva de `customerCategory` (`WORKSHOP_MECHANIC` y `FLEET` → Taller; `PARTICULAR` o nulo → Particular).
- Pantalla de perfil (modal `AccountProfile` existente) permite editar RIF/cédula, nombre, correo de contacto, teléfono y dirección con `updateMyPartner`. No se editan crédito, lista de precios ni tipo.
- **Dos correos distintos:** el correo de la cuenta (`Me.email`, usado para iniciar sesión, verificación y recuperación) se muestra solo lectura; el editable es el "Correo de contacto" del partner (`Partner.email`). *(Decisión del implementador del diseño.)*
- Los permisos se guardan en el estado como `Set<String>` y se exponen con una función de consulta que respeta los comodines (`*`, `<módulo>.*`, `*.*.<acción>`). En esta tanda ninguna opción de la app de clientes depende de permisos de personal; el mecanismo queda listo para ocultar opciones.
- Se eliminan del flujo `findUserByPublicId`, `findPartnerByEmail`, `findPartnerByTaxId`, `createPartner`, `linkUserToPartner` y `ensurePartnerForAuthenticatedUser`.

### Fase 3 — Búsqueda y precios
- Selector de vehículo con `vehicleBrands` → `vehicleModels(brandId)` → `vehicleYears(modelId)`, y motorización vía `VariantRequired` (`kind: VEHICLE`, `field: carId`). Sustituye la consulta de `carBrands` / `carModels` / `cars`.
- `searchByVehicle` y `searchByCode` se mantienen (contrato sin cambios); `emptyMessage.text` se muestra cuando `total = 0`.
- Tasa: `currentRate` reemplaza `rates` + `currencies`. Si es `null`, no se muestran montos en VES (no se inventa tasa).
- Precio del cliente: en el detalle de producto se consulta `productPrice(productId, quantity)` con token si hay sesión. `quoteRequired` muestra `quoteMessage`.
- Catálogo de inicio y categorías contra las queries públicas pedidas en la sección 6. Mientras no existan, el inicio muestra la búsqueda y el aviso "Catálogo disponible próximamente".
- "Mis Vehículos" se guarda solo en el DataStore; desaparecen las llamadas a `clientCars`, `createClientCar` y `updateClientCar`.

### Fase 4 — Cotizaciones
- "Solicitar cotización" desde el detalle de un producto (con cantidad), con `requestQuote({ publicId: UUIDv7, channel: "MOBILE", lines })`. El `publicId` se genera al armar la cotización y se reutiliza en cada reintento de red. El carrito no cambia (sigue solo local). Requiere sesión y conexión: sin conexión el botón se deshabilita con aviso, porque los precios los pone el servidor.
- Lista "Mis cotizaciones" con `myQuotes`: número, estado (`QUOTATION` → "Vigente" o "Vencida" según `quoteExpired`; `CONFIRMED` → "Confirmada"; `CANCELLED` → "Cancelada"), vigencia (`validUntil`), total USD y VES con la tasa congelada (`exchangeRateVes`).
- Detalle de cotización con sus líneas: `saleLines { qty unitPriceUsd unitPriceVes subtotalUsd subtotalVes product { publicId name oemCode } }`. **Nunca** se pide `costUsd` ni otro campo interno de `Product` (RN-19). El RBAC solo protege operaciones raíz, así que los campos anidados son legibles; verificarlo con un cliente real al empezar la fase. *(Decisión del implementador del diseño.)*
- Convertir con `convertQuoteToOrder(publicId)`; la cotización pasa a "Confirmada" dentro de la misma lista. Si responde `CONFLICT` con `requote = true`, ofrecer "Recotizar a precios de hoy" con `requote(publicId, newPublicId)`.
- Dónde vive la lista en la navegación lo decide el plan de la fase 4 sin rediseñar la pestaña Pedidos (por ejemplo, una sección dentro del perfil o una pestaña nueva).

### Sin conexión (aplica a las fases 2–4)
- Se guardan en caché, con la fecha de la última actualización visible, en el `Preferences DataStore` existente: `currentRate`, `myPartner` y `myQuotes`. Sin conexión se muestran con "Actualizado: <fecha>" (RN-17).
- Las búsquedas no se guardan en caché nuevo en esta tanda; sin conexión se mantiene el comportamiento actual de la app.
- No se encolan operaciones de escritura nuevas (`requestQuote`, `convertQuoteToOrder`, `requote`, `updateMyPartner`): requieren conexión. *(Decisión del implementador del diseño.)*

### Fase 5 — Asistente
- El modal del asistente agrega entrada de texto (hasta 1000 caracteres) y vehículo opcional (`carId` del vehículo activo o `vehicleText`).
- Respuestas:
  - `fallback = true` → mensaje del servidor + botones "Buscar por código" y "Buscar por vehículo".
  - `CLARIFY` → mostrar `clarification` y permitir responder.
  - `ABSTAIN` → mostrar `message`, sin piezas.
  - `ANSWER` → hasta 5 candidatos marcados como sugerencia, con confianza y fuentes; aviso si `lowConfidence`.
- Elegir un candidato llama a `confirmAssistantCandidate(queryId, productId)` antes de agregarlo o cotizarlo.
- Voz y foto quedan como están (sintéticas) hasta que el equipo de IA las entregue.

## 9. Restricciones (de `AGENTS.md`)

- Kotlin + Jetpack Compose (Material 3) + Navigation 3; MVVM con `StateFlow` inmutable y eventos explícitos.
- Código en inglés; textos visibles y mensajes de error en español neutro; KDoc y comentarios en español.
- Colores solo desde `ui/theme/Color.kt`; tipografía gg sans.
- `BigDecimal` sobre cadenas para montos; `UUIDv7` para `publicId`.
- Cobertura ≥ 70 % en lógica nueva o modificada; `./gradlew testDebugUnitTest` debe pasar.

## 10. Estado actual relevante de la app

- Red: `KarsysGraphQlClient` (OkHttp + kotlinx.serialization) y `KarsysRemoteDataSource` (~1700 líneas, todas las queries como constantes).
- Sesión: `AuthSession` en DataStore cifrado (`EncryptedAuthSessionSerializer`), `SessionRepository`; `refreshToken` hoy se guarda como `null`.
- Orquestación: `DefaultKarsysClientRepository` y `KarsysClientViewModel` (~1470 líneas, un único `StateFlow`).
- `origin/dev` tiene un commit (`0059615`, campo `manufacturer`) que la rama local `fix/karsys-modals-merge` no tiene: el trabajo debe partir de `origin/dev`.

## 11. Lo que queda a criterio del implementador

- Cómo partir `KarsysRemoteDataSource` (por ejemplo, un archivo por dominio: auth, perfil, búsqueda, precios, cotizaciones, asistente).
- Dónde vive el refresco single-flight (cliente GraphQL, interceptor de OkHttp o repositorio de sesión), siempre que cumpla la sección 8, fase 1.
- Textos exactos de la UI, respetando el español neutro.
- Retirar el código del CRUD genérico que quede sin uso en cada fase.

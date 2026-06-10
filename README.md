# InventoryScanner

App Android en Kotlin para gestión básica de inventario con lectura de códigos de barras.

## Funcionamiento

1. Escanea una sala. Formato por defecto: `SALA:<id>` o `ROOM:<id>`.
2. Escanea un objeto. Formatos por defecto: `OBJ:<id>`, `ITEM:<id>`, `ASSET:<id>` o un código numérico EAN/UPC de 8 a 14 dígitos.
3. La app guarda la relación `objeto -> sala` en SQLite local.
4. Cada registro guarda `timestamp` en milisegundos y lo muestra como fecha/hora local.
5. Si el objeto ya existe en la tabla, la app muestra el registro existente y permite actualizar su sala/timestamp o ignorarlo.

## Archivos principales

- `MainActivity.kt`: interfaz, cámara, flujo de escaneo y gestión de duplicados.
- `scanner/BarcodeAnalyzer.kt`: análisis de imagen con ML Kit.
- `scanner/BarcodeClassifier.kt`: reglas para distinguir códigos de sala y objeto.
- `data/InventoryDbHelper.kt`: tabla SQLite local y operaciones CRUD básicas.

## Cambiar los formatos de código

Edita `BarcodeClassifier.kt`:

```kotlin
private val roomRegex = Regex("^(SALA|ROOM)[:_-][A-Za-z0-9._-]+$", RegexOption.IGNORE_CASE)
private val objectRegex = Regex("^((OBJ|ITEM|ASSET)[:_-][A-Za-z0-9._-]+|[0-9]{8,14})$", RegexOption.IGNORE_CASE)
```

Ejemplos válidos:

- Sala: `SALA:A101`, `ROOM-ALMACEN_2`
- Objeto: `OBJ:12345`, `ITEM-ABC999`, `ASSET:PORTATIL-17`, `8412345678901`

## Abrir en Android Studio

1. Descomprime el ZIP.
2. Abre la carpeta `InventoryScanner` desde Android Studio.
3. Sincroniza Gradle.
4. Ejecuta en un dispositivo físico con cámara.

El emulador puede no ser práctico para probar escaneo real de códigos. Para producción, conviene añadir exportación CSV, autenticación, sincronización con servidor y migraciones de base de datos.

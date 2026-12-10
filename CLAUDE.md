# Calculos_Ventas

App móvil **local (offline) para Android** que apoya al productor en la venta de cultivos: registra sacos, muestras y castigo, calcula el ingreso y comparte informes por WhatsApp.

Archivos de referencia: `Machote.xlsx` (hoja "Ingresos", tabla "Ingresos por venta de fruto") y `PROMT.docx`.

## Cultivos
Tiquisque, ayote, camote y ñame. Cada uno tiene forma de venta distinta, pero todos requieren un registro trazable. Primer paso en la app: **seleccionar el cultivo**.
Prioridad inmediata: **ñame** (venta la próxima semana); el **camote usa la misma fórmula**.

## Modelo de la tabla Excel (fila 2 = atributos, fila 3 = ejemplo)
| Col | Atributo | Cálculo |
|---|---|---|
| A | ID venta | consecutivo |
| B | Precio (por kilo) | ingresado |
| C | Kilos netos | suma de los pesos redondeados de sacos + muestras |
| D | Kilos de muestra | suma del peso de los sacos de muestra |
| E | Kilos castigados | suma de los kilos castigados de cada muestra |
| F | Porcentaje de castigo | `E * 100 / D` |
| G | Kilos totales | `C - C * F / 100` |
| H | Ingreso | `G * B` |
| I | Fecha | automática del sistema |

Ejemplo de verificación: precio 800, netos 3684, muestra 52.95, castigados 2.9 → % = 5.4769 (se muestra 5.48), kilos totales = 3482.2323 (se muestra 3 482.23), ingreso = 2 785 785.84.

## Requisitos funcionales
1. **Sacos**: agregar ingresando solo el peso real (el redondeo se calcula solo); el número de saco se asigna de la lista. Editar y eliminar. La lista se muestra **invertida** (último registro arriba). Kilos netos = sumatoria de los pesos redondeados.
2. **Castigo**: lista de muestras (peso del saco de muestra + kilos castigados de cada una), mismo comportamiento de lista (editar/eliminar, último arriba). Se suman a la lista general.
3. **Fecha** tomada automáticamente del sistema.
4. Botón **Calcular**: genera el informe equivalente a la fila de la tabla Excel.
5. **Compartir por WhatsApp (JSON)**: el informe se envía como texto `.json` para no perder datos y luego pasarlo al Excel en casa.
6. **Informe total simple** compartible por WhatsApp: datos de la tabla de Excel + lista de sacos con sus pesos.

## Convenciones
- Idioma de UI y código de dominio: español (Costa Rica); números con decimales, moneda en colones.
- Todo local: sin backend ni cuenta; persistencia en el dispositivo.
- Usar los nombres de atributos del Excel en el JSON para facilitar la importación.

## Reglas de datos y formato
1. **Decimales:** máximo 2 dígitos decimales en pesos y kilos (ej. 45.34 kg). Separador decimal: punto.
2. **Miles:** separar con espacios (ej. 2 567 000; ₡2 785 785.84).
3. **Redondeo de sacos:** cada saco guarda dos campos, `peso` (digitado) y `redondeo` (entero). Si la parte decimal es >= 0.50 sube al entero siguiente; si es < 0.50 baja. Ej.: 34.42 → 34, 45 → 45, 23.67 → 24. Los kilos netos suman los pesos **redondeados** (coincide con el Excel, que usa enteros). Desde ERS 1.9 (RN-25): la pesa marca kilos con 2 decimales y en el trabajo se redondea de una vez y se dice en voz alta, así que el bulto se digita normalmente con el kilo entero (se aceptan decimales y se redondean solos). NO se muestra la diferencia de redondeo por bulto; lo digitado con decimales sale aparte («Digitado 48.75»), y el peso real total y la diferencia solo se muestran si algo se digitó con decimales (`Reporte.hayDecimales`). Las muestras sí conservan y muestran sus decimales.
3b. **Muestras:** también guardan `peso` real y `redondeo`. El porcentaje de castigo se calcula SIEMPRE con el peso real (ej. 23.34 kg y 2.3 kg castigados → 2.3×100/23.34 = 9.85 %); a la lista general va el peso redondeado (23 kg). Las muestras SÍ se suman a los kilos netos (el comprador siempre las paga): kilos netos = sacos redondeados + muestras redondeadas.
4. Los cálculos internos conservan todos los decimales; el redondeo a 2 decimales es solo de visualización/entrada (pendiente confirmar con el usuario).
5. El JSON de sacos incluye `peso` y `redondeo`, además de `peso_real_sacos` en el informe.

## Diseño
- Paleta de colores: **azul y blanco** únicamente (fondo blanco, azul como color primario/acentos, tonos de azul claro para superficies y estados). Evitar otros colores de marca; usar solo variantes de azul y neutros para texto.

## Módulos adicionales
- **Manual de usuario**: módulo dentro de la app que explica paso a paso la funcionalidad del sistema (elegir cultivo, agregar/editar/eliminar sacos, registrar muestras y castigo, calcular, compartir por WhatsApp en JSON y como informe simple).
- **Justificación del cálculo matemático**: Justificación del cálculo POR VENTA: individual para cada venta, disponible solo después de Calcular (desde el Informe de la venta o Historial), con los números de esa venta (redondeo de sacos, % por muestra, kilos descontados, kilos totales, ingreso) y botón para enviarla por WhatsApp al comprador (Reporte.justificacion). Motivo: hay compradores oportunistas que hacen las cuentas a su favor; la justificación le da al productor con qué desmentirlos y cobrar lo justo. No hay justificación genérica en Inicio.

- Pantalla Compartir: primero el informe simple (el más usado, botón principal), después el JSON de respaldo (botón secundario), para no asustar a usuarios nuevos con datos técnicos.

## Stack
- **Stack decidido:** Kotlin (Android es la plataforma principal) con Jetpack Compose y SQLite local (SQLiteOpenHelper, sin Room/KSP para evitar problemas de versiones). Sin internet. Pantalla extra: historial de ventas (guardado local de ventas, sacos y muestras; tablas `ventas`, `sacos`, `muestras`).
- **iPhone:** versión secundaria, posterior. Mantener la lógica de cálculo (redondeo, castigo, ingreso, formato de números) en un módulo Kotlin puro y sin dependencias de Android, para poder compartirla con iOS vía Kotlin Multiplatform.
- La base local vive solo en el teléfono: el JSON por WhatsApp sigue siendo el respaldo.

## Estructura y comandos
- `core/`: módulo Kotlin puro (JVM) con cálculo, formato y reportes (`Calculo.kt`, `Formato.kt`, `Reporte.kt`). Usa `BigDecimal`: se calcula con precisión completa y se redondea a 2 decimales solo al mostrar/exportar.
- `app/`: app Android (Jetpack Compose + SQLite). `data/VentasDb.kt` (tablas ventas/sacos/muestras, números como TEXT), `VentaViewModel.kt` (navegación por pila de `Pantalla`), `ui/` (pantallas). Cada cambio se guarda al instante en la BD.
- compileSdk 37 / minSdk 26. Compose BOM 2026.09.00 (la 2026.11.01 exige compileSdk 37.1, no instalado).
- APK debug: `.\gradlew.bat :app:assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
- Versiones: Gradle 9.9.3, Kotlin 2.4.21, AGP 9.5.x. Usar el JDK de Android Studio (`C:\Program Files\Android\Android Studio\jbr`, Java 25).
- Pruebas del cálculo: `$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat :core:test`
- **Bulto según cultivo:** el bulto es el conjunto que contiene los kilos del producto y siempre tiene un peso en kilos. Ñame y tiquisque se entregan en **sacos**; ayote y camote en **cajas**. El nombre del bulto cambia en pantallas, informes y justificación (`Bulto.de(cultivo)` en core). En el JSON: clave `"bulto"` (saco/caja) y lista `"bultos"`. En documentos generales (README) decir "bulto" y no nombrar los productos.
- **Reglas por cultivo** (`Reglas` en core/Cultivo.kt):
  | Cultivo | Bulto | Castigo | Precio |
  |---|---|---|---|
  | Ñame | sacos | por muestras (peso real) | por kilo |
  | Camote | cajas | por muestras (igual que ñame) | por kilo |
  | Ayote | cajas | NO aplica (selección manual al pesar) | precio base por kilo |
  | Tiquisque | sacos | kilos por quintal que dice el comprador (ej. 5 kg/qq), sin muestras (desde ERS 1.5; antes % acordado) | por quintal (46 kg) o por kilo; ingreso bajado al millar |
  Sin muestras (ayote, tiquisque) los kilos netos son solo los bultos; los pasos son "1 Bultos · 2 Calcular".
- **Categoría** de cada venta: Primera, Segunda o Tercera (se elige al iniciar). Justifica el precio (ej. tiquisque primera ₡100 000/qq, segunda ₡80 000; ayote primera ₡125/kg, segunda ₡50). Una venta = una categoría; si la entrega trae varias, se registra una venta por categoría.
- BD SQLite versión 2: columnas `precio_quintal`, `castigo_acordado`, `categoria` (migración con ALTER TABLE, sin borrar datos). JSON agrega `categoria`, `castigo`, `precio_quintal`, `kilos_descontados`.
- **Justificación adaptada al cultivo:** cada venta tiene su propia justificación y sus pasos cambian según las reglas del cultivo (`Reporte.pasosJustificacion`): ñame/camote = netos (bultos + muestras) → % por muestra → descontados → totales → ingreso; ayote = netos → totales sin castigo → ingreso; tiquisque = netos → descontados con % acordado → totales → [precio kilo = quintal ÷ 46] → ingreso (con comprobación en quintales). La misma lista alimenta la pantalla y el texto de WhatsApp.
- **Documentación (carpeta Documentacion/):** ERS, Historias de Usuario, Casos de Usos, Modelo de Dominio y Procesos, con sus diagramas en Documentacion/Diagramas/. En todas las portadas: «Elaborado por: Andrés Araya Agüero» y fecha «Noviembre, 2026». Los documentos que el usuario ya editó a mano se corrigen editando el XML del .docx, nunca regenerándolos. Los diagramas se dibujan con scripts propios en Python (Pillow), en estilo PlantUML/draw.io, porque no se permite ejecutar el jar de PlantUML descargado.
- **Revisión de documentación (ERS 1.3, HU v3, CU 1.2, Modelo de Dominio 1.1, Procesos 1.2):** la BD normalizada v3 (cultivos, ventas, castigos_acordados, bultos, muestras, resultados_venta, vista v_bultos) es la OFICIAL; IMPLEMENTADA en la rama Desarrollo: Esquema.kt (SQL v3 + migraciones v1→v2→v3, probadas en JVM con sqlite-jdbc y en el emulador), código renombrado Saco→Bulto y enum Bulto→TipoBulto. Nuevos RF (numeración estable, los nuevos al final): RF-37 corregir categoría siempre y cultivo solo si no hay muestras ni castigo acordado; RF-38 confirmar peso de bulto > 100 kg; RF-39 aviso «No se registraron muestras: el castigo será 0 %» (ñame/camote, permite calcular igual); RF-40 guardar copia del resultado en resultados_venta (registro histórico ante el comprador); RF-41 (ERS 1.3) la barra de pasos del encabezado se puede tocar en Bultos, Castigo y Calcular para ir directo a cualquier paso (VentaViewModel.irAPaso; la flecha volver sigue el orden lógico; el precio, el quintal y el % escritos se guardan en BorradorPrecio hasta tocar Calcular). Reglas: RN-11 la muestra no se registra como bulto; RP-06 nombres «Kilos castigados en muestras» vs «Kilos descontados» (todas las pantallas). RF-37 a RF-41, RN-11 y RP-06 implementados; el campo % castigo dice «Número de 0 a 100». Pruebas: `.\gradlew.bat :core:test :app:testDebugUnitTest`. Machote.xlsx es una copia local de la hoja de trabajo que se mantiene fuera del proyecto; está en Documentacion/ solo durante el desarrollo, fuera de git (.gitignore: *.xlsx y Machote*), y se retira al terminar.
- **Módulo de administración (ERS 1.4, HU v4, CU 1.3, Modelo de Dominio 1.2, Procesos 1.3; IMPLEMENTADO en la rama Desarrollo):** cultivos administrables (nombre, descripción, foto, activo) con reglas de un catálogo fijo de 7 por grupo (bulto y castigo: una; precio: una o varias) en reglas_cultivos; cada venta copia sus reglas en reglas_venta (los cambios solo afectan ventas nuevas); inicio con lista desplegable de cultivos activos; administración con PIN de 4 dígitos (hash PBKDF2 con sal en la tabla seguridad), pregunta de seguridad de un banco de 6 o propia, bloqueo de 5 minutos tras 5 fallos y sin código de recuperación extra (S-09). RF-42 a RF-52, RN-14 a RN-19, RT-07, RNF-09, BD v4 (Apéndice C de la ERS). Código: core/Cultivo.kt (CatalogoReglas, ReglasVenta, Cultivo, AdminCultivos, normalizarTexto), core/Seguridad.kt (PBKDF2, 20 000 iteraciones), data/Esquema.kt (MIGRAR_V3_A_V4), data/Fotos.kt (cámara por FileProvider, galería con el selector de fotos, copia JPEG de 512 px en filesDir/fotos), ui/PantallasAdmin.kt y ui/FotoCultivo.kt. Las migraciones corren con las llaves foráneas apagadas (VentasDb las enciende en onOpen y revisa PRAGMA foreign_key_check). Venta.reglas es obligatoria: el cálculo nunca decide por el nombre del cultivo. La lista de cultivos se ordena con Collator español (Ñ entre N y O).
- **Venta real del tiquisque (ERS 1.5, HU v5, CU 1.4; IMPLEMENTADO en la rama Desarrollo, app 1.3):** guía = hoja Ingresos de su Excel. Castigo «Kilos por quintal» (regla 8, `TipoCastigo.KILOS_QUINTAL`): quintales brutos = brutos ÷ 46; kilos castigados = quintales brutos × castigo; kilos netos = brutos − castigados; quintales netos = netos ÷ 46; total = quintales netos × precio del quintal. Grupo de reglas «ingreso» (`RedondeoIngreso`: 9 exacto, 10 millar = se cortan los cientos, nunca sube). `ResultadoVenta.total` (exacto) e `ingreso` (después de la regla). El tiquisque usa los nombres del Excel en pantallas, informe, JSON y justificación (`Venta.porQuintalExcel`, RP-07); en resultados_venta las columnas genéricas guardan brutos/castigados/netos. BD v5: tabla castigos_quintal, columna resultados_venta.total, migración MIGRAR_V4_A_V5 (todos reciben «exacto»; el Tiquisque con % acordado pasa a kilos por quintal + millar; sus ventas viejas conservan su % acordado). El castigo por quintal viene con el de la venta anterior del mismo cultivo (RF-53). Pruebas: TiquisqueTest reproduce las 9 ventas del Excel (suma ₡1 475 000). Muestras con dos pesadas (peso real y peso limpio; la app resta).
- **Forma de castigo por venta (ERS 1.6, HU v6, CU 1.5; IMPLEMENTADO en la rama Desarrollo, app 1.4):** en las ventas cuyo cultivo lleva castigo (ñame, camote, tiquisque; no el ayote) el productor escoge en «Forma de castigo» (pantallas Castigo y Calcular) entre muestras, % acordado y kilos por quintal (RF-58, RN-23, CU-19). Solo cambia la regla de castigo en reglas_venta (Esquema.CAMBIAR_CASTIGO_VENTA), nunca la del cultivo; se borran los datos de la forma anterior (muestras con confirmación) y la venta queda sin calcular. Sin cambio de BD (sigue v5). Código: `TipoCastigo.DE_VENTA`/`opcion`, `ReglasVenta.castigoElegible`/`conCastigo`, `Venta.conCastigo`, `VentasDb.cambiarCastigo`, `VentaViewModel.cambiarCastigo`, `FormaCastigo` en PantallasVenta. Ejemplo ERS A.5: ñame 201 kg al 6 % y ₡800 → ₡151 152.00 (FormaCastigoTest). El usuario no quiere usar el emulador (su computadora es lenta): validar con pruebas y build; él revisa la app.
- **Tiquisque con los pasos del Excel en cualquier forma de castigo (ERS 1.7, HU v7, CU 1.6; IMPLEMENTADO en la rama Desarrollo, app 1.5):** RF-59. Si el cultivo tiene precio por quintal (o la venta usa kilos por quintal), pantallas, informe, JSON y justificación siguen la hoja Ingresos (kilos brutos → quintales brutos → castigo → kilos castigados → kilos netos → quintales netos → total → ingreso al millar) también con muestras o % acordado. Las muestras se suman a los kilos brutos. `VentaPorQuintal.de(r, forma, castigoPorQuintal)` y `Reporte.filasCastigoExcel`. Ejemplo A.6: 310 kg al 6 % y ₡50 000/qq → ₡316 739.13 / ₡316 000; con muestra 25.80/24.45 → 336 kg, ₡346 107.18 / ₡346 000 (TiquisqueFormasDeCastigoTest).
- **Informe de la venta en PDF (ERS 1.8, HU v8, CU 1.7 con CU-20; IMPLEMENTADO en la rama Desarrollo, app 1.6):** RF-60, RF-61, RN-24, RT-08. Motivo: el texto de WhatsApp se cortaba con más de ~140 sacos. Pantalla Compartir: A informe simple, B informe en PDF («Compartir PDF»), C JSON. El PDF (carta, azul y blanco) trae encabezado, resumen (`Reporte.filasInforme`, la misma lista de la pantalla Informe), ingreso, muestras una por una (peso real, limpio, redondeo, castigados, %), los bultos en listas de 10 con suma y acumulado (sin límite) y un cuadro final que cuadra con el resumen. Contenido en core (`InformePdf.de(venta)`, `InformePdf.bloques`; InformePdfTest); dibujo en app `data/PdfVenta.kt` con PdfDocument, sin bibliotecas. No se guarda en la BD: se escribe en cacheDir/informes (FileProvider `${applicationId}.fotos`, ruta `informes/`) y se borra al armar otro y al abrir la app. Ejemplo de diseño: Documentacion/Informe PDF - ejemplo.pdf.
- **Bultos de 10 en 10 (ERS 1.9, HU v9, CU 1.8 con CU-21; IMPLEMENTADO en la rama Desarrollo, app 1.7):** RF-62, RF-63, RN-24 ampliada, RN-25. En todos los cultivos (sacos o cajas): franja «Bloque 271–280 · 9 de 10 sacos · 432 kg» arriba de «Nuevo saco» (una línea, para no tapar los últimos sacos que se confirman con quienes apuntan), con botón «Sumas de 10 en 10» (pantalla `Pantalla.SUMAS`, ui/PantallasBloques.kt) y aviso al completar un bloque; en la lista, franjas que suman cada bloque terminado; sin título «Registro de sacos (N)». Lógica en core: `Bloques.de/enCurso/cerradoPor`, `Bulto.conDecimales` (BloquesTest). Prototipo aprobado: https://claude.ai/artifact/Xyjmgd7pRSKYgnqoZE2pJv

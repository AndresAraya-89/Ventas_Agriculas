# MEMORY — Calculos_Ventas

## Proyecto
App móvil local (offline) para Android que apoya al productor en la venta de cultivos: tiquisque, ayote, camote y ñame. Cada cultivo se vende distinto, pero todos requieren registro trazable. El ñame se vende la semana siguiente al 2026-11-28; el camote usa la misma fórmula.

## Flujo
1. Seleccionar el cultivo.
2. Lista de sacos: se ingresa solo el peso, el número de saco se asigna de la lista; editar/eliminar; se muestra invertida (último arriba). Kilos netos = sacos + muestras, todo redondeado.
3. Lista de muestras de castigo: peso de cada saco de muestra y sus kilos castigados; editar/eliminar; último arriba.
4. Fecha automática del sistema.
5. Botón Calcular: genera el informe equivalente a la tabla "Ingresos por venta de fruto" del Excel.
6. Compartir por WhatsApp: (a) informe en `.json` como texto, para respaldar y luego pasarlo al Excel en casa; (b) informe total simple con los datos de la tabla y la lista de sacos con sus pesos.

## Fórmulas (Machote.xlsx, hoja Ingresos)
- Porcentaje de castigo = kilos castigados × 100 / kilos de muestra
- Kilos totales = kilos netos − kilos netos × porcentaje / 100
- Ingreso = kilos totales × precio por kilo
- Ejemplo: 800, 3684, 52.95, 2.9 → 5.4769 % (5.48), 3482.2323 kg (3 482.23), ₡2 785 785.84

## Reglas de formato y redondeo
- Máximo 2 decimales (ej. 45.34 kg), punto decimal; miles con espacios (2 567 000).
- Cada saco guarda `peso` real y `redondeo`: parte decimal >= 0.50 sube, < 0.50 baja (34.42→34, 45→45, 23.67→24). Kilos netos = suma de redondeados; se registra la diferencia (ganado/perdido) por saco y total.
- Cálculo interno con todos los decimales; 2 decimales al mostrar (por confirmar).

## Diseño y módulos
- Paleta de colores: solo azul y blanco.
- Módulo de manual de usuario (explica la funcionalidad).
- Justificación del cálculo POR VENTA: individual para cada venta, disponible solo después de Calcular (desde el Informe de la venta o Historial), con los números de esa venta (redondeo de sacos, % por muestra, kilos descontados, kilos totales, ingreso) y botón para enviarla por WhatsApp al comprador (Reporte.justificacion). Motivo: hay compradores oportunistas que hacen las cuentas a su favor; la justificación le da al productor con qué desmentirlos y cobrar lo justo. No hay justificación genérica en Inicio.

## Por qué
Trazabilidad al vender y respaldo de datos por WhatsApp antes de pasarlos al Excel.

Detalle técnico y convenciones: ver CLAUDE.md.
- **Muestras:** también guardan `peso` real y `redondeo`. El porcentaje de castigo se calcula SIEMPRE con el peso real (ej. 23.34 kg y 2.3 kg castigados → 2.3×100/23.34 = 9.85 %); a la lista general va el peso redondeado (23 kg). Las muestras SÍ se suman a los kilos netos (el comprador siempre las paga): kilos netos = sacos redondeados + muestras redondeadas.

- Pantalla Compartir: primero el informe simple (el más usado, botón principal), después el JSON de respaldo (botón secundario), para no asustar a usuarios nuevos con datos técnicos.

## Stack
- **Stack decidido:** Kotlin (Android es la plataforma principal) con Jetpack Compose y SQLite local (SQLiteOpenHelper, sin Room/KSP para evitar problemas de versiones). Sin internet. Pantalla extra: historial de ventas (guardado local de ventas, sacos y muestras; tablas `ventas`, `sacos`, `muestras`).
- **iPhone:** versión secundaria, posterior. Mantener la lógica de cálculo (redondeo, castigo, ingreso, formato de números) en un módulo Kotlin puro y sin dependencias de Android, para poder compartirla con iOS vía Kotlin Multiplatform.
- La base local vive solo en el teléfono: el JSON por WhatsApp sigue siendo el respaldo.
- **Bulto según cultivo:** el bulto es el conjunto que contiene los kilos del producto y siempre tiene un peso en kilos. Ñame y tiquisque se entregan en **sacos**; ayote y camote en **cajas**. El nombre del bulto cambia en pantallas, informes y justificación (`Bulto.de(cultivo)` en core). En el JSON: clave `"bulto"` (saco/caja) y lista `"bultos"`. En documentos generales (README) decir "bulto" y no nombrar los productos.
- **Reglas por cultivo** (`Reglas` en core/Cultivo.kt):
  | Cultivo | Bulto | Castigo | Precio |
  |---|---|---|---|
  | Ñame | sacos | por muestras (peso real) | por kilo |
  | Camote | cajas | por muestras (igual que ñame) | por kilo |
  | Ayote | cajas | NO aplica (selección manual al pesar) | precio base por kilo |
  | Tiquisque | sacos | % acordado que dice el comprador (ej. 5 %), sin muestras | por quintal (46 kg) o por kilo; precio kilo = quintal ÷ 46 con todos los decimales |
  Sin muestras (ayote, tiquisque) los kilos netos son solo los bultos; los pasos son "1 Bultos · 2 Calcular".
- **Categoría** de cada venta: Primera, Segunda o Tercera (se elige al iniciar). Justifica el precio (ej. tiquisque primera ₡100 000/qq, segunda ₡80 000; ayote primera ₡125/kg, segunda ₡50). Una venta = una categoría; si la entrega trae varias, se registra una venta por categoría.
- BD SQLite versión 2: columnas `precio_quintal`, `castigo_acordado`, `categoria` (migración con ALTER TABLE, sin borrar datos). JSON agrega `categoria`, `castigo`, `precio_quintal`, `kilos_descontados`.
- **Justificación adaptada al cultivo:** cada venta tiene su propia justificación y sus pasos cambian según las reglas del cultivo (`Reporte.pasosJustificacion`): ñame/camote = netos (bultos + muestras) → % por muestra → descontados → totales → ingreso; ayote = netos → totales sin castigo → ingreso; tiquisque = netos → descontados con % acordado → totales → [precio kilo = quintal ÷ 46] → ingreso (con comprobación en quintales). La misma lista alimenta la pantalla y el texto de WhatsApp.
- **Documentación (carpeta Documentacion/):** ERS, Historias de Usuario, Casos de Usos, Modelo de Dominio y Procesos, con sus diagramas en Documentacion/Diagramas/. En todas las portadas: «Elaborado por: Andrés Araya Agüero» y fecha «Noviembre, 2026». Los documentos que el usuario ya editó a mano se corrigen editando el XML del .docx, nunca regenerándolos. Los diagramas se dibujan con scripts propios en Python (Pillow), en estilo PlantUML/draw.io, porque no se permite ejecutar el jar de PlantUML descargado.
- **Revisión de documentación (ERS 1.3, HU v3, CU 1.2, Modelo de Dominio 1.1, Procesos 1.2):** la BD normalizada v3 (cultivos, ventas, castigos_acordados, bultos, muestras, resultados_venta, vista v_bultos) es la OFICIAL; IMPLEMENTADA en la rama Desarrollo: Esquema.kt (SQL v3 + migraciones v1→v2→v3, probadas en JVM con sqlite-jdbc y en el emulador), código renombrado Saco→Bulto y enum Bulto→TipoBulto. Nuevos RF (numeración estable, los nuevos al final): RF-37 corregir categoría siempre y cultivo solo si no hay muestras ni castigo acordado; RF-38 confirmar peso de bulto > 100 kg; RF-39 aviso «No se registraron muestras: el castigo será 0 %» (ñame/camote, permite calcular igual); RF-40 guardar copia del resultado en resultados_venta (registro histórico ante el comprador); RF-41 (ERS 1.3) la barra de pasos del encabezado se puede tocar en Bultos, Castigo y Calcular para ir directo a cualquier paso (VentaViewModel.irAPaso; la flecha volver sigue el orden lógico; el precio, el quintal y el % escritos se guardan en BorradorPrecio hasta tocar Calcular). Reglas: RN-11 la muestra no se registra como bulto; RP-06 nombres «Kilos castigados en muestras» vs «Kilos descontados» (todas las pantallas). RF-37 a RF-41, RN-11 y RP-06 implementados; el campo % castigo dice «Número de 0 a 100». Pruebas: `.\gradlew.bat :core:test :app:testDebugUnitTest`. Machote.xlsx es una copia local de la hoja de trabajo que se mantiene fuera del proyecto; está en Documentacion/ solo durante el desarrollo, fuera de git (.gitignore: *.xlsx y Machote*), y se retira al terminar.
- **Módulo de administración (ERS 1.4, HU v4, CU 1.3, Modelo de Dominio 1.2, Procesos 1.3; IMPLEMENTADO en la rama Desarrollo):** cultivos administrables (nombre, descripción, foto, activo) con reglas de un catálogo fijo de 7 por grupo (bulto y castigo: una; precio: una o varias) en reglas_cultivos; cada venta copia sus reglas en reglas_venta (los cambios solo afectan ventas nuevas); inicio con lista desplegable de cultivos activos; administración con PIN de 4 dígitos (hash PBKDF2 con sal en la tabla seguridad), pregunta de seguridad de un banco de 6 o propia, bloqueo de 5 minutos tras 5 fallos y sin código de recuperación extra (S-09). RF-42 a RF-52, RN-14 a RN-19, RT-07, RNF-09, BD v4 (Apéndice C de la ERS). Código: core/Cultivo.kt (CatalogoReglas, ReglasVenta, Cultivo, AdminCultivos, normalizarTexto), core/Seguridad.kt (PBKDF2, 20 000 iteraciones), data/Esquema.kt (MIGRAR_V3_A_V4), data/Fotos.kt (cámara por FileProvider, galería con el selector de fotos, copia JPEG de 512 px en filesDir/fotos), ui/PantallasAdmin.kt y ui/FotoCultivo.kt. Las migraciones corren con las llaves foráneas apagadas (VentasDb las enciende en onOpen y revisa PRAGMA foreign_key_check). Venta.reglas es obligatoria: el cálculo nunca decide por el nombre del cultivo. La lista de cultivos se ordena con Collator español (Ñ entre N y O).

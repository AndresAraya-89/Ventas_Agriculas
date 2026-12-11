# Cálculos de Ventas

App Android **sin internet** para productores agrícolas. Registra el peso de cada bulto (saco, caja u otro, según el producto) y las muestras de castigo, calcula los kilos totales y el ingreso como en el Excel de la finca, guarda el historial en el teléfono y comparte por WhatsApp el informe, el respaldo y la justificación del cálculo.

## Qué hace

- **Bultos:** el producto se entrega en sacos, cajas u otro bulto, y cada uno tiene un peso en kilos. Se escribe solo el peso real. El número se asigna solo, y cada bulto se puede editar o eliminar. El último aparece arriba.
- **Redondeo por bulto:** desde 0.50 kg sube al kilo siguiente y menos de 0.50 baja. Por ejemplo, 34.42 → 34 y 23.67 → 24. La app guarda el peso real y cuánto se ganó o perdió con el redondeo.
- **Categoría:** cada venta es de primera, segunda o tercera, porque cada calidad tiene su precio. Si una entrega trae varias, se registra una venta por categoría.
- **Castigo según el producto:** cada producto tiene su regla.
  - **Por muestras:** se anota el peso real de cada muestra y los kilos castigados en ella. El % se calcula con el **peso real**, y las muestras se suman a los kilos netos porque también se pagan. El bulto de muestra se registra solo como muestra, no también como bulto.
  - **% acordado:** el comprador indica el porcentaje de una vez, sin pesar muestras.
  - **Sin castigo:** cuando el producto se selecciona a mano al pesarlo.
- **Forma de castigo por venta:** si en una venta el comprador negocia otra forma de castigo (por ejemplo, un 6 % en lugar de muestras), se escoge en «Forma de castigo»: con muestras, % acordado o kilos por quintal. Solo cambia esa venta; el producto conserva su regla. Los productos sin castigo no tienen esta opción.
- **Venta por quintal como en su hoja de trabajo:** los productos que se venden por quintal muestran los pasos de su hoja (kilos brutos, quintales brutos, castigo, kilos castigados, kilos netos, quintales netos, total e ingreso al millar) con cualquier forma de castigo. Los bultos de muestra se suman a los kilos brutos.
- **Informe en PDF:** la venta completa en un PDF para enviarlo por WhatsApp, sin límite de bultos: resumen, ingreso, muestras y los bultos en listas de 10 con su suma y el acumulado, para comparar con las cuentas en papel. Se arma en el momento y no se guarda en el teléfono.
- **Bultos de 10 en 10:** mientras se pesa, una franja muestra el bloque de 10 que se está llenando y su suma; la lista suma cada bloque terminado y la pantalla «Sumas de 10 en 10» trae todos, para confirmar las cuentas con quienes apuntan en papel. El peso se digita como se dice al pesar, en kilos enteros; si se escriben decimales, se redondean solos.
- **Precio:** por kilo o, si el comprador lo da así, por quintal de 46 kg (precio por kilo = quintal ÷ 46, con todos los decimales).
- **Cálculo e informe:** da los kilos descontados, los kilos totales y el ingreso final. Si el producto tiene esa regla, los kilos totales después del castigo se pagan en kilos enteros (1 779.04 → 1 779 kg; desde .50 sube). La fecha se pone sola, y el resultado queda guardado como registro de lo que se le mostró al comprador.
- **Compartir por WhatsApp:**
  1. **Informe en PDF**, la primera opción: es el informe formal, con todos los bultos.
  2. **Resumen por WhatsApp**: solo los datos de la venta y el ingreso, sin la lista de bultos, para que el mensaje no se corte.
  3. **Respaldo JSON**, para pasarlo al Excel en casa.
  4. **Justificación del cálculo** de esa venta, para mostrarla al comprador.
- **Navegación entre pasos:** la barra de pasos del encabezado (por ejemplo «1 Sacos · 2 Castigo · 3 Calcular») se puede tocar para ir directo a cualquier paso y revisar un dato, sin perder el precio ni el % escritos.
- **Historial:** todas las ventas quedan guardadas en el teléfono (SQLite).
- **Administración (con PIN):** desde la app se agregan productos nuevos con su foto y descripción, y se escogen sus reglas de venta: el bulto (saco o caja), el castigo (por muestras, % acordado o sin castigo) y el precio (por kilo, por quintal o los dos). Cada venta guarda una copia de sus reglas, así un cambio solo afecta las ventas nuevas. El PIN se recupera con una pregunta de seguridad y se bloquea 5 minutos tras 5 intentos fallidos.
- **Inicio:** una lista desplegable con los productos activos, que trae seleccionado el de la última venta.
- **Ayuda:** incluye un manual de usuario dentro de la app.

## Cómo se calcula

Las fórmulas son las de la hoja *Ingresos*, tabla *Ingresos por venta de fruto*:

| Dato | Fórmula |
|---|---|
| Kilos netos | Σ bultos redondeados (+ Σ muestras redondeadas, si el castigo es por muestras) |
| Porcentaje de castigo | por muestras: kilos castigados × 100 ÷ peso real de las muestras; o el % acordado; o 0 % |
| Kilos descontados | kilos netos × % castigo |
| Kilos totales | kilos netos − kilos descontados |
| Ingreso | kilos totales × precio por kilo |

**Ejemplo:** precio ₡800, 3 684 kg netos, 2.90 kg castigados en 52.95 kg de muestra. Eso da **5.48 %** de castigo, **3 482.23 kg** totales y un ingreso de **₡2 785 785.84**.

Los números se muestran con 2 decimales y los miles separados por espacios (2 567 000). El cálculo interno usa todos los decimales (`BigDecimal`).

## Tecnología

- **Kotlin** con **Jetpack Compose** (Material 3), en una paleta azul y blanco.
- **SQLite** (`SQLiteOpenHelper`) para el historial, sin servicios externos. Base de datos normalizada versión 4 (ERS, Apéndice C), con migración que conserva las ventas guardadas.
- Módulo **`core`** en Kotlin puro: cálculo, formato e informes, con pruebas unitarias. Se mantiene separado de Android para reutilizarlo en una futura versión de iPhone (Kotlin Multiplatform).
- Requiere Android 8.0 o superior (minSdk 26).

```
app/    App Android: pantallas, base de datos y navegación
core/   Lógica de cálculo, formato, informes y pruebas
```

## Compilar y probar

Necesita Android Studio o el JDK que trae Android Studio (JBR).

```powershell
# Pruebas del cálculo, las reglas y el PIN; y de la base de datos y sus migraciones
.\gradlew.bat :core:test :app:testDebugUnitTest

# APK de prueba → app/build/outputs/apk/debug/app-debug.apk
.\gradlew.bat :app:assembleDebug
```

También se puede abrir la carpeta en Android Studio y tocar **▶ Run**.

## Documentación

En `Documentacion/` están la ERS (v1.4), las Historias de Usuario (v4), los Casos de Uso (v1.3), el Modelo de Dominio (v1.2) y los Diagramas de Procesos (v1.3). Los diagramas están en `Documentacion/Diagramas/`: casos de uso, modelo de dominio, procesos, bases de datos y C4.

## Próximamente

- Versión para iPhone, compartiendo el módulo `core`.

# Cálculos de Ventas

App Android **sin internet** para productores agrícolas. Registra el peso de cada bulto (saco, caja u otro, según el producto) y las muestras de castigo, calcula los kilos totales y el ingreso como en el Excel de la finca, guarda el historial en el teléfono y comparte por WhatsApp el informe, el respaldo y la justificación del cálculo.

## Qué hace

- **Bultos:** el producto se entrega en sacos, cajas u otro bulto, y cada uno tiene un peso en kilos. Se escribe solo el peso real. El número se asigna solo, y cada bulto se puede editar o eliminar. El último aparece arriba.
- **Redondeo por bulto:** desde 0.50 kg sube al kilo siguiente y menos de 0.50 baja. Por ejemplo, 34.42 → 34 y 23.67 → 24. La app guarda el peso real y cuánto se ganó o perdió con el redondeo.
- **Muestras de castigo:** se anota el peso de cada muestra y los kilos castigados. El % de castigo se calcula con el **peso real** de las muestras. Las muestras se suman a los kilos netos, porque también se pagan.
- **Cálculo e informe:** con el precio por kilo da el ingreso final. La fecha se pone sola.
- **Compartir por WhatsApp:**
  1. **Informe simple** con la lista de bultos. Es el que más se usa.
  2. **Respaldo JSON**, para pasarlo al Excel en casa.
  3. **Justificación del cálculo** de esa venta, para mostrarla al comprador.
- **Historial:** todas las ventas quedan guardadas en el teléfono (SQLite).
- **Ayuda:** incluye un manual de usuario dentro de la app.

## Cómo se calcula

Las fórmulas son las de la hoja *Ingresos*, tabla *Ingresos por venta de fruto*:

| Dato | Fórmula |
|---|---|
| Kilos netos | Σ bultos redondeados + Σ muestras redondeadas |
| Porcentaje de castigo | kilos castigados × 100 ÷ peso real de las muestras |
| Kilos totales | kilos netos − kilos netos × % castigo |
| Ingreso | kilos totales × precio por kilo |

**Ejemplo:** precio ₡800, 3 684 kg netos, 2.90 kg castigados en 52.95 kg de muestra. Eso da **5.48 %** de castigo, **3 482.23 kg** totales y un ingreso de **₡2 785 785.84**.

Los números se muestran con 2 decimales y los miles separados por espacios (2 567 000). El cálculo interno usa todos los decimales (`BigDecimal`).

## Tecnología

- **Kotlin** con **Jetpack Compose** (Material 3), en una paleta azul y blanco.
- **SQLite** (`SQLiteOpenHelper`) para el historial, sin servicios externos.
- Módulo **`core`** en Kotlin puro: cálculo, formato e informes, con pruebas unitarias. Se mantiene separado de Android para reutilizarlo en una futura versión de iPhone (Kotlin Multiplatform).
- Requiere Android 8.0 o superior (minSdk 26).

```
app/    App Android: pantallas, base de datos y navegación
core/   Lógica de cálculo, formato, informes y pruebas
```

## Compilar y probar

Necesita Android Studio o el JDK que trae Android Studio (JBR).

```powershell
# Pruebas del cálculo
.\gradlew.bat :core:test

# APK de prueba → app/build/outputs/apk/debug/app-debug.apk
.\gradlew.bat :app:assembleDebug
```

También se puede abrir la carpeta en Android Studio y tocar **▶ Run**.

## Próximamente

- Versión para iPhone, compartiendo el módulo `core`.

# TareaSensores - Corrección de Solapamiento del Menú e Incremento de Sensibilidad del Contador

Se han solucionado los problemas reportados:

## 🔧 Correcciones Aplicadas

1. **Corrección de Solapamiento con los Botones del Celular (Cuadrado, Círculo, Triángulo)**:
   - En [MainActivity.kt](file:///C:/Users/harry/AndroidStudioProjects/TareaSensores/app/src/main/java/com/example/tareasensores/MainActivity.kt), se configuró el listener de *WindowInsets* para aplicar `systemBars.bottom` como *padding* inferior en la vista raíz. Esto levanta toda la interfaz por encima de los botones de navegación del sistema (cuadrado, círculo, triángulo), haciendo que el menú inferior sea completamente visible y operable.

2. **Alta Sensibilidad en el Contador de Pasos y Métrica de Depuración**:
   - Se ajustó el umbral de aceleración lineal en [AccelerometerFragment.kt](file:///C:/Users/harry/AndroidStudioProjects/TareaSensores/app/src/main/java/com/example/tareasensores/ui/AccelerometerFragment.kt) a **`0.4f`** (muy sensible), permitiendo que cualquier movimiento al caminar o agitar el teléfono registre pasos inmediatamente.
   - Se añadió un indicador visual en tiempo real (**"Movimiento lineal: 0.00 m/s²"**) para que puedas comprobar visualmente cómo el acelerómetro responde a tus movimientos.

---

## 🚀 GitHub Sincronizado
- Cambios commiteados y subidos exitosamente a **Harry-GNS/SENSORESMOVILESTAS** en GitHub.
- Compilación y build exitosos (`app:assembleDebug`).

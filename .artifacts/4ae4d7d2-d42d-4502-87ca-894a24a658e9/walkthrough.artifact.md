# TareaSensores - Correcciones de Menú y Conteo de Pasos Real

Se han realizado correcciones profundas para garantizar el funcionamiento correcto de la interfaz y los sensores:

## 🔧 Cambios Realizados

1. **Visibilidad Garantizada del Menú Inferior**:
   - Se reestructuró la actividad principal (`activity_main.xml` y `MainActivity.kt`) utilizando un `LinearLayout` vertical estándar sin padding excesivo en la raíz, asegurando que el `BottomNavigationView` quede fijo y perfectamente visible en la parte inferior de la pantalla.
   - Se restauraron los iconos estándar del sistema (`@android:drawable/ic_menu_...`) para evitar problemas de renderizado de vectores en distintos dispositivos.

2. **Algoritmo Real de Conteo de Pasos por Acelerómetro**:
   - Se removió cualquier simulación y se implementó un **filtro de paso alto con estimación de gravedad** (*gravity filtering*).
   - El algoritmo calcula la aceleración lineal pura ($m - gravedad$) y detecta picos de movimiento (`> 0.9 m/s²`) con un intervalo de rebote de `250ms`, contando los pasos al caminar o sacudir el dispositivo de forma real.

---

## ✅ Verificación
- Compilación completada con éxito (`app:assembleDebug`).

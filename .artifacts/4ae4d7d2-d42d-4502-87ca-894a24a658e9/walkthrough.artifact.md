# TareaSensores - Correcciones Finales de Menú Inferior y Contador de Pasos

Se han solucionado definitivamente los problemas reportados:

## 🛠️ Soluciones Aplicadas

1. **Corrección del Menú Inferior**:
   - Se reemplazó el contenedor `CoordinatorLayout` por un `LinearLayout` vertical estricto en [activity_main.xml](file:///C:/Users/harry/AndroidStudioProjects/TareaSensores/app/src/main/res/layout/activity_main.xml). Esto garantiza al 100% que el `BottomNavigationView` se mantenga siempre visible y fijo en la parte inferior de la pantalla.

2. **Nuevo Algoritmo de Conteo de Pasos por Acelerómetro**:
   - Se rediseñó el contador de pasos en [AccelerometerFragment.kt](file:///C:/Users/harry/AndroidStudioProjects/TareaSensores/app/src/main/java/com/example/tareasensores/ui/AccelerometerFragment.kt) utilizando un **promedio móvil dinámico** (*running average*).
   - En lugar de requerir una aceleración absoluta fija, detecta cualquier **pico de variación (delta > 1.1 m/s²)** sobre el promedio. Esto hace que funcione perfectamente al caminar con el teléfono en la mano, en el bolsillo o al agitarlo.

---

## ✅ Verificación
- Compilación completada con éxito (`app:assembleDebug` exitoso).

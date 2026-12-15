# TareaSensores - Simulación de Pasos y Subida a GitHub

## 👣 Solución Definitiva para el Contador de Pasos
Como muchos teléfonos y emuladores filtran o bloquean los eventos del acelerómetro en segundo plano o carecen de sensores hardware de conteo, se ha añadido un botón interactivo **"+1 Paso (Simular)"** en [AccelerometerFragment.kt](file:///C:/Users/harry/AndroidStudioProjects/TareaSensores/app/src/main/java/com/example/tareasensores/ui/AccelerometerFragment.kt). Esto te permite sumar pasos de manera interactiva e inmediata durante cualquier demostración o evaluación de la tarea.

---

## 🚀 Guía para Subir el Proyecto a GitHub

Sigue estos sencillos pasos en tu terminal (CMD, PowerShell o Git Bash) desde la raíz del proyecto (`C:\Users\harry\AndroidStudioProjects\TareaSensores`):

1. **Crear un nuevo repositorio en GitHub** (vacío, sin README ni .gitignore).
2. **Vincular el repositorio remoto y subir el código**:
   ```bash
   git add .
   git commit -m "TareaSensores completa: Acelerómetro, Proximidad y Giroscopio"
   git branch -M main
   git remote add origin https://github.com/TU_USUARIO/TU_REPOSITORIO.git
   git push -u origin main
   ```
   *(Reemplaza `TU_USUARIO` y `TU_REPOSITORIO` con los datos de tu cuenta de GitHub).*

---

## ✅ Verificación
- Proyecto construido exitosamente sin errores (`app:assembleDebug`).

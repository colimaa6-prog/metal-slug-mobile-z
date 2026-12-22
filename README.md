# Metal Slug Mobile Z (Android Studio + Kotlin)

Base jugable de un juego **Run & Gun 2D** nativo para Android en **Kotlin**, diseñada para integrar sprites ya hechos (personajes, enemigos y stages) **sin reescribir el motor**, únicamente colocando las imágenes en `assets/sprites/` y actualizando los archivos JSON de `assets/config/`.

---

## 1. Cómo abrir y ejecutar en Android Studio

1. Abre **Android Studio** y selecciona **Open**.
2. Elige esta carpeta: `d:\Apps\Metal Slug Mobile Z`.
3. Espera a que termine el **Gradle Sync** (Android Studio descargará Gradle 8.9 y las dependencias de AndroidX automáticamente).
4. Conecta tu teléfono Android (o inicia un emulador en modo horizontal) y pulsa **Run**.
5. Para generar el APK instalable: **Build -> Build Bundle(s) / APK(s) -> Build APK(s)**.

> Mientras no agregues tus PNG reales, el juego funciona automáticamente con **placeholders de colores** para que puedas probar movimiento, salto, disparo, granadas, enemigos y plataformas desde el primer minuto.

---

## 2. Estructura de carpetas para tus sprites

Coloca tus imágenes PNG dentro de `app/src/main/assets/`:

- **Personajes jugables:** `app/src/main/assets/sprites/characters/`
  - Configuración: `app/src/main/assets/config/characters.json`
- **Enemigos y jefes:** `app/src/main/assets/sprites/enemies/`
  - Configuración: `app/src/main/assets/config/enemies.json`
- **Fondos / Stages (parallax):** `app/src/main/assets/sprites/stages/`
  - Configuración: `app/src/main/assets/config/stages.json`

---

## 3. Prompt para analizar sprites en Google AI Studio

Cuando subas una hoja de sprites (PNG) a **Google AI Studio**, pega este prompt para que te devuelva exactamente el bloque JSON que lee este proyecto:

```text
Analiza esta hoja de sprites (sprite sheet) para un juego Run & Gun estilo Metal Slug en Android (Kotlin).
Identifica las animaciones disponibles (idle, run, jump, crouch, shoot, shoot_up, death) y devuelve ÚNICAMENTE el objeto JSON con el siguiente formato exacto para pegarlo en characters.json (o enemies.json):

{
  "id": "nombre_id",
  "name": "NOMBRE",
  "role": "Descripción corta",
  "accentColor": "#E53935",
  "speed": 260,
  "jumpForce": 620,
  "maxHp": 100,
  "fireRateMs": 170,
  "grenades": 10,
  "renderWidth": 64,
  "renderHeight": 78,
  "spriteSheet": "sprites/characters/tu_archivo.png",
  "animations": {
    "idle": { "fps": 6, "loop": true, "frames": [ { "x": 0, "y": 0, "w": 48, "h": 56 } ] },
    "run": { "fps": 12, "loop": true, "frames": [ ... ] }
  }
}

Reglas:
- Todas las coordenadas x, y, w, h deben ser enteros en píxeles dentro del tamaño real de la imagen.
- Si el personaje mira hacia la derecha por defecto, indícamelo.
- Si alguna animación no aparece en la hoja, reutiliza el frame más cercano de idle o run.
```

---

## 4. Modo Depuración (Calibrar sprites y hitboxes)

Dentro de una partida, toca el botón **`DBG`** (arriba a la derecha) para ver:
- Hitboxes verdes (jugador) y magenta (enemigos).
- Línea cyan del suelo (`groundY`).
- Coordenadas actuales del jugador, cámara y nombre/frame exacto de la animación activa (`ANIM:run[1]`).

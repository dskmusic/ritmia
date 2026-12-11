[English](README.md)

# Ritmia by DSK

Convierte tus propias canciones en niveles de ritmo. Ritmia analiza los beats de cualquier canción que importes (en el dispositivo, sin modelos de IA y sin red), recorta los silencios del inicio y el final, y genera un nivel a partir de los beats detectados. Cada canción es un juego nuevo.

## Cómo se juega

**Viaje zen** es el único modo: avanza por tres carriles, salta las barreras bajas, agáchate bajo las altas, esquiva los muros de carril y recoge orbes al ritmo. Fallar solo rompe tu cadena de combo.

- **Escenarios:** seis escenarios animados — Retro (sol retrowave con palmeras), Espacio (campo de estrellas que acelera), Neón (túnel de rejilla brillante), Hyper (rayos warp más un campo de estrellas acercándose), Nebulosa (nubes de gas a la deriva) y Skyline (un perfil urbano nocturno lejano, estilo Blade Runner). Cada escenario tiene su propia paleta de juego que va girando al avanzar la canción; el color de acento de la interfaz nunca toca la partida.
- **Power-ups:** escudo dorado (absorbe un golpe), imán (atrae los orbes), estrella ×2 (puntos dobles), fantasma (atraviesa obstáculos) y cámara lenta (la pista baja y recupera la velocidad en curva progresiva). Los efectos activos se listan arriba a la derecha con su cuenta atrás.
- **Final:** la nave entra recta en el portal. Si la canción trae carátula, gira dentro del portal como un vinilo mientras la nave desaparece en su centro, y todo funde a negro hacia los resultados.
- **HUD:** pastilla de puntos y botón de pausa a la misma altura, cuenta atrás del tiempo restante bajo la pausa, y cuenta atrás 3-2-1 al arrancar.
- **Dificultad:** Suave / Normal / Intensa. En la pantalla de preparación también puedes corregir errores de medio/doble tempo (÷2 / ×2), desplazar toda la rejilla y ajustar la sensibilidad del nivel.

## Tu biblioteca

- Importa tus canciones: los títulos salen de la etiqueta ID3 (o del nombre de archivo limpio) y la carátula se lee del ID3 si la trae.
- Organiza tus canciones en **carpetas**: crea, renombra y borra carpetas, mueve canciones en lote y filtra por carpeta. Favoritas e incluidas tienen sus propios filtros. Cada tarjeta muestra duración, BPM, mejor marca y carpeta.
- **Cortar canciones largas** (Ajustes): recorta cualquier canción a 0:30, 0:45, 1:00, 1:30, 2:00, 2:20, 3:00 o 4:00 con un fundido de salida corto. Se aplica al (re)preparar una canción y viene apagado por defecto.
- Las canciones incluidas van en `app/src/main/assets/default_songs/` (ver el `README.txt` de esa carpeta: nombres, el `cover.jpg` por defecto, la música del menú y las rejillas precalculadas con `precomputar.py`, que instala solo sus dependencias de numpy y ffmpeg).

## Personalización

- **Color de la interfaz:** color de acento personalizado solo para la UI.
- **Nave:** tres variantes tipo Tron, alas, tipo de estela (llama / haz / doble chorro), capota opcional y color (automático según la paleta del escenario, o el tuyo).
- **Fondo de inicio:** retro fijo (por defecto), aleatorio o un escenario elegido, siempre difuminado tras la interfaz minimalista del inicio.
- Un tutorial guiado y jugable sale en el primer arranque (saltable cuando quieras) y enseña carriles, saltos, agachadas, muros y power-ups.

Todo funciona sin red. La partida se pausa con la música si la app pierde el foco, y las canciones incluidas abren al instante gracias a sus rejillas precalculadas (con corrección de octava: el house se detecta a ~120 BPM en vez de ~60).

## Privacidad

Todo se procesa en tu móvil. Sin red, sin cuentas, sin analítica ni telemetría. Las copias de seguridad (`.ritmia`) son ZIP normales que controlas tú.

## Compilar

Abre el proyecto en Android Studio y ejecuta la variante `debug`, o usa `compilar_debug.bat` en la raíz del proyecto. Las builds de release toman la versión de la última release de GitHub cuando se compilan desde el workflow `build-release`.

## Licencia

Apache License 2.0 con atribución a DSK. Ver `LICENSE` y `NOTICE`.

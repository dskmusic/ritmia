[English](README.md)

# Ritmia by DSK

Convierte tus propias canciones en niveles de ritmo. Ritmia analiza los beats de cualquier canción que importes (en el dispositivo, sin modelos de IA y sin red), recorta los silencios del inicio y el final, y genera un nivel a partir de los beats detectados. Cada canción es un juego nuevo.

## Descargar

Descarga el APK firmado desde la [última release](https://github.com/dskmusic/ritmia/releases/latest/download/Ritmia.apk): permite instalar desde orígenes desconocidos para tu navegador o gestor de archivos, abre el APK e instálalo. Android 8.0 o superior. Sin cuenta de tienda ni actualizaciones automáticas: reinstala encima cuando salga una versión nueva.

## Cómo se juega

**Viaje zen** es el único modo: avanza por tres carriles, salta las barreras bajas, agáchate bajo las altas, esquiva los muros de carril y recoge orbes al ritmo. Fallar solo rompe tu cadena de combo.

- **Escenarios:** seis escenarios animados — Retro (sol retrowave con palmeras), Espacio (campo de estrellas que acelera), Neón (túnel de rejilla brillante), Hyper (rayos warp más un campo de estrellas acercándose), Nebulosa (nubes de gas a la deriva) y Skyline (un perfil urbano nocturno lejano, estilo Blade Runner). Cada escenario tiene su propia paleta de juego que va girando al avanzar la canción; el color de acento de la interfaz nunca toca la partida.
- **Power-ups:** escudo dorado (absorbe un golpe), imán (atrae los orbes), estrella ×2 (puntos dobles), fantasma (atraviesa obstáculos) y cámara lenta (la pista baja y recupera la velocidad en curva progresiva). Los efectos activos se listan arriba a la derecha con su cuenta atrás.
- **Final:** en los últimos 6 segundos se abre un portal con la carátula girando como un vinilo. Quedas bloqueado (sin moverte, sin recoger nada y sin que nada te afecte) mientras los obstáculos se desvanecen para despejar la salida y la nave se centra, avanza y se pierde dentro del disco. En resultados, la carátula gira en el círculo de la nota, la música de la partida sigue sonando (los recortes cortos continúan por el resto de la canción) y hay una tarjeta de resultado para compartir o guardar.
- **Choque:** al chocar contra un muro, toda la pantalla vibra como un impacto, además de la vibración opcional del móvil. El sonido de choque lleva un ataque de ruido y un cuerpo grave en todos los kits.
- **Kits de sonido:** 7 kits sintetizados más silencio, cada uno con demo al tocar y vista previa completa manteniendo pulsado. Puedes poner tus MP3 en la carpeta de kits (Ajustes muestra dónde) para el kit MP3, que rellena los huecos con el kit Clásico.
- **Opciones:** empezar en el drop (saltar la intro hasta el primer momento fuerte) y carril fantasma (tu mejor partida repetida como una sombra blanca y fina compitiendo contigo). Son opciones guardadas de la pantalla de preparación, y también aplican al repetir desde resultados.
- **Logros:** 24 logros locales desde Inicio: notas, combos, perfectas, partidas sin fallos, los seis escenarios y más.
- **HUD:** pastilla de puntos y botón de pausa a la misma altura, cuenta atrás del tiempo restante bajo la pausa, y cuenta atrás 3-2-1 al arrancar.
- **Dificultad:** Suave / Normal / Intensa. En la pantalla de preparación también puedes corregir errores de medio/doble tempo (÷2 / ×2), desplazar toda la rejilla y ajustar la sensibilidad del nivel.

## Tu biblioteca

- Importa tus canciones: los títulos salen de la etiqueta ID3 (o del nombre de archivo limpio) y la carátula se lee del ID3 si la trae.
- Organiza tus canciones en **carpetas**: crea, renombra y borra carpetas, mueve canciones en lote y filtra por carpeta. Favoritas e incluidas tienen sus propios filtros. Cada tarjeta muestra duración, BPM, mejor marca y carpeta.
- **Duración de la partida:** canción completa o recortes de 0:30 a 4:00 con un fundido de salida corto, elegidos por partida en la preparación. Tu duración por defecto (completa por defecto) vive en Ajustes, y los recortes cortos continúan por el resto de la canción en la pantalla de resultados en vez de cortar.

## Capturas

<p align="center">
<img src="github-screenshots/shot-home.png" width="220" alt="Inicio">
<img src="github-screenshots/shot-prepare.png" width="220" alt="Preparación">
<img src="github-screenshots/shot-gameplay.png" width="220" alt="Partida">
<img src="github-screenshots/shot-results.png" width="220" alt="Resultados">
</p>

## Personalización

- **Color de la interfaz:** color de acento personalizado solo para la UI.
- **Nave:** tres variantes tipo Tron, alas, tipo de estela (llama / haz / doble chorro), capota opcional y color (automático según la paleta del escenario, o el tuyo).
- **Fondo de inicio:** retro fijo (por defecto), aleatorio o un escenario elegido, siempre difuminado tras la interfaz minimalista del inicio.
- Un tutorial guiado y jugable sale en el primer arranque (saltable cuando quieras) y enseña carriles, saltos, agachadas, muros y power-ups.

Todo funciona sin red. La partida se pausa con la música si la app pierde el foco, y las canciones importadas se analizan en el dispositivo al importarlas (con corrección de octava: el house se detecta a ~120 BPM en vez de ~60).

## Privacidad

Todo se procesa en tu móvil. Sin red, sin cuentas, sin analítica ni telemetría. Las copias de seguridad (`.ritmia`) son ZIP normales que controlas tú.

## Compilar

Abre el proyecto en Android Studio y ejecuta la variante `debug`, o compila desde la terminal con `./gradlew assembleDebug`. Las builds de release las produce la Action `build-release` de GitHub: firma con los secretos del repositorio y publica `Ritmia.apk` en la release correspondiente, que es a donde apunta siempre el enlace de descarga de arriba.

## Licencia

Apache License 2.0 con atribución a DSK. Ver `LICENSE` y `NOTICE`.

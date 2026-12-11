CANCIONES INCLUIDAS EN RITMIA (assets/default_songs)
====================================================

Qué es esta carpeta
-------------------
Copia aquí los archivos de audio que quieres que vengan dentro de la app.
La primera vez que se abre Ritmia, las canciones se copian a la biblioteca
del usuario con la etiqueta "Incluida". Si añades canciones nuevas y
recompilas, aparecerán al abrir la app. Si quitas un archivo del APK,
su entrada desaparece de la biblioteca.

Cómo llamar a los archivos (así sale el título)
------------------------------------------------
- Formatos recomendados: mp3 y ogg. También pueden funcionar m4a, aac,
  wav, flac y opus si el móvil tiene decodificador para ellos.
- En las canciones incluidas, el título sale del NOMBRE DE ARCHIVO tal
  cual (no de la etiqueta ID3, que a veces trae cosas raras): se quita
  la extensión, los guiones y guiones bajos pasan a espacios y, si el
  nombre termina en "Mp3" suelto, también se quita. Por ejemplo:
      Circuit Breaker Disco.mp3   ->  "Circuit Breaker Disco"
      B-Cyber-Disco-Drops-Mp3.mp3 ->  "B Cyber Disco Drops"
  El artista sí se lee de la etiqueta ID3 si la canción lo trae.
- Puedes usar espacios y acentos en los nombres. Si un nombre empieza
  por un número (01 - ...) el número queda en el título tal cual.
- Máximo 10 minutos por canción (la app avisa si una dura más).
- No pongas carpetas ni archivos .zip dentro: solo archivos de audio
  sueltos, este README, precomputar.py y, si quieres, cover.jpg.

Carátula por defecto (cover.jpg)
--------------------------------
Si una canción incluida NO trae imagen en su etiqueta ID3, la app usa
como carátula el archivo cover.jpg de esta carpeta (recortado en
cuadrado redondeado en la biblioteca y girando como vinilo en el
portal final). Si la canción sí trae imagen en el ID3, se usa esa.
Si no hay cover.jpg ni imagen en el ID3, se muestra un disco de color.

Tamaño y derechos
----------------
- Cada minuto de mp3 añade aproximadamente 1 MB al tamaño del APK.
- Incluye solo música propia, de dominio público o con licencia para
  distribuirla dentro de una app publicada. No incluyas canciones con
  copyright si vas a publicar la app.

Borrar una canción incluida
---------------------------
Desde la biblioteca puedes borrarla: desaparece de tu lista, pero el
archivo sigue dentro del APK (por eso no ocupa espacio extra al borrarla)
y no vuelve a aparecer en ese móvil hasta reinstalar. Si la ocultas y
luego reinstalas, la app la recuerda como borrada.

Música del menú (aparte de las canciones)
-----------------------------------------
Si quieres música sonando en los menús, pon tu archivo como
assets/menu.mp3 (en la raíz de assets). También funciona aquí dentro
como default_songs/menu.mp3: la app lo usa solo como música de menú
y no sale en tu biblioteca de canciones. Se reproducirá en bucle en el
inicio y demás menús, se pausará durante el juego y se puede silenciar
en Ajustes > Música en el menú. Si no existe, la app simplemente no
suena. Solo música propia o con licencia para distribuirla.

Rejillas precalculadas (para que abran al instante)
---------------------------------------------------
Al añadir canciones a esta carpeta, ejecuta precomputar.py (doble clic
en Windows, o: python precomputar.py). El script:
  - Comprueba las dependencias (numpy y ffmpeg) y, si faltan, las
    instala solo con pip. No hace falta ffprobe.
  - Recorta los silencios del inicio y el final, igual que la app.
  - Detecta el tempo con corrección de octava (una casa a 123 ya no
    sale a 61) y la posición de cada beat.
  - Guarda cada rejilla en assets/grids/<nombre>.json y muestra un
    resumen final; espera a que pulses Intro para cerrar.
Con su rejilla, la canción aparece ya analizada en la biblioteca (con
sus BPM) y al jugar solo se decodifica el audio la primera vez.
Si una canción suena al doble o a la mitad de rápido, en la pantalla
de preparación de la app puedes corregirla con los botones x2 y /2.
Sin rejilla, la app analiza en el móvil la primera vez, como siempre.
Vuelve a ejecutar el script cada vez que añadas o quites canciones,
y recompila después.

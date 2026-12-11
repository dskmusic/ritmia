EFECTOS DE SONIDO DE RITMIA (assets/sfx)
========================================

Kits de sonido
--------------
La partida usa un kit de efectos (se elige al preparar la partida tocando
un número en la fila de kits, debajo del análisis de beats; un toque
corto suena una demo, y mantener apretado 1 segundo abre la vista previa
de todos los sonidos del kit; la elección se guarda para la próxima vez):

  Kit 1  - Clásico: los sonidos de siempre, suaves.
  Kit 2  - Neón: sintetizador arcade, brillante y corto.
  Kit 3  - Cristal: campanillas de cristal, largas y delicadas.
  Kit 4  - Profundo: graves cálidos y oscuros.
  Kit 5  - Pluck: punteos cortos triangulares con caída de tono.
  Kit 6  - Calma: tonos suaves y largos, estilo pad.
  Kit 7  - Impacto: bombos senoidales profundos con caída rápida.
  MP3    - Tus archivos de esta carpeta (ver abajo). Ocupa el lugar del
           kit 7, con icono de onda, solo si hay al menos un .mp3 en la
           raíz. Los sonidos que falten los rellena el kit 1.
  Altavoz tachado (último) - Silencio: ningún efecto suena en la partida.

Si no pones archivos, la app sintetiza los kits automáticamente, así que
la carpeta puede estar vacía. El silencio no suena nunca, ni con archivos.
El sonido de final (finish) no se sintetiza en ningún kit: solo suena si
existe su .mp3 en el sitio que le toca (raíz para el kit MP3, o la
subcarpeta del kit).

Archivos personalizados
-----------------------
Kit MP3: pon archivos .mp3 con estos nombres exactos en esta carpeta
(la raíz). Los que falten sonarán como el kit 1:

  collect.mp3    - al recoger un orbe
  perfect.mp3    - al recoger o esquivar justo en el beat
  powerup.mp3    - al coger cualquier power-up (imán, estrella x2,
                   fantasma o cámara lenta)
  shield_up.mp3  - al coger el escudo dorado
  absorb.mp3     - cuando el escudo absorbe un golpe
  hit.mp3        - al chocar contra un muro
  escape.mp3     - cuando un orbe se escapa sin recogerlo (suave)
  portal.mp3     - al abrirse el portal del final de la canción
  finish.mp3     - al terminar la canción cruzando el portal

Kits sintetizados: para sobrescribir un sonido concreto de un kit,
crea una subcarpeta con su nombre en minúsculas (neon, cristal,
profundo, pluck, pad o boom) y pon ahí ese .mp3, por ejemplo:
sfx/neon/collect.mp3. El kit 1 no tiene subcarpeta: sus archivos van
en la raíz y forman parte del kit MP3.

Son cortos: menos de 1 segundo cada uno (el portal puede durar algo más).
Solo música/archivos propios o con licencia para distribuirlos.

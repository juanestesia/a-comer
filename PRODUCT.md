# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users
- **Familias en general:** cualquier casa que descargue la app. La familia del creador es el primer caso de prueba.
- **Chef:** quien cocina ese día. Usa la app con las manos ocupadas o sucias, apurado, con el celular apoyado en la encimera o en el bolsillo. Su trabajo es avisar que la comida está lista y saber cuántos platos servir.
- **Hambriento:** el resto de la casa. Suele estar en otra pieza, con el celular en silencio o en otra app. Su trabajo es enterarse y responder en un toque.
- Puede haber más de un chef en la casa. Los roles se eligen al abrir la app ("¿Qué te toca hoy?") y no cambian solos.

## Product Purpose
El chef avisa que la comida está lista y a los demás les suena una alarma, aunque el celular esté en silencio, hasta que responden. No atraviesa No molestar (decisión 2026-12-14: así se evita ese permiso).

La app funciona bien cuando:
- Todos llegan a la mesa a tiempo sin que el chef tenga que ir a buscarlos.
- Avisar es un gesto y no una tarea: el chef no deja de cocinar ni tiene que gritar.
- El chef sabe quién viene y cuántos platos servir antes de servir.

## Positioning
A diferencia de un grupo de mensajes, el aviso suena como alarma aunque el teléfono esté en silencio, sigue sonando hasta que cada uno responde, y puede llevar la voz del chef. Es gratis, sin cuentas ni servidor propio, y los mensajes van cifrados con el código de la casa.

## Operating Context
- **Chef:** cocina, ruido, manos mojadas o con comida, poca atención disponible para la pantalla.
- **Hambriento:** trabajando, jugando o durmiendo en otra pieza; la alarma interrumpe y debe resolverse con un toque.
- **Unirse a la casa:** por código, QR o enlace compartido por WhatsApp.
- **Widgets en la pantalla de inicio:** sirven para avisar sin abrir la app.

## Capabilities and Constraints
- **Chef:** avisar con la olla, con la voz grabada (máximo 5 s, no se guarda en ninguna parte), "Falta 10 min", "¿Quién come hoy?", menú del día con emoji o foto, y marcar quién viene o no.
- **Hambriento:** responde "¡Voy!", "5 min", "Guárdame" o "No como"; contesta "¿Quién come hoy?"; puntúa al chef con estrellas.
- **Escalada:** si nadie responde, a 1 min sube el volumen y a 3 min se vuelve "furiosa". No se puede desactivar.
- **Mensajería:** vía ntfy (ntfy.sh público o servidor propio), cifrada con AES-GCM derivada del código de la casa. Sin Firebase.
- **Distribución:** solo Android, como APK en GitHub Releases. Sin Play Store por ahora.
- **Analítica:** anónima y opcional (PostHog). Nunca envía nombres, el código de la casa, mensajes, audios ni fotos.
- **Idiomas:** español neutro (sin voseo ni argentinismos) e inglés, cambiables desde la app.
- **Decisiones vigentes:** una sola casa por persona; roles fijos; "¿Quién come hoy?" solo manual.
- **Pantalla de rol ("¿Qué te toca hoy?"):** sale al abrir; un toque en Cocino o Como entra. Nombre, casa (crear o unirse) e idioma van en "Cambiar nombre, casa o idioma"; cambiar de casa avisa antes de guardar.
- **Pantalla del chef:** la olla graba la voz al tocarla; durante la grabación, tocar envía de inmediato. "Invitar" y "Cambiar" deben ser iguales para chef y hambriento.

## Brand Commitments
- **Nombre:** "¡A comer!".
- **Personajes:** la olla con cara, las caras del chef y del hambriento, y las caritas de colores de cada persona.
- **Tono:** cálido, familiar y con humor (la mamá "furiosa" de la escalada).
- **Texto:** frases cortas en español neutro.

## Evidence on Hand
- Capturas de cada pantalla en `screenshots/`, generadas por las pruebas.
- Imagen para historias de Instagram en `screenshots/historia-instagram.png`.
- Críticas en `.impeccable/critique/`: chef 24/40 → 32/40; pantalla de rol 21/40 → 33/40; hambriento 24/40 → 34/40.
- Comentarios de la familia del creador.
- No hay testimonios, métricas ni reseñas públicas todavía: no inventarlos.

## Product Principles
1. **Avisar es un gesto:** la acción principal se hace con un toque, sin leer y con las manos sucias.
2. **La voz primero:** el aviso con la voz del chef es el camino principal; sin voz es la alternativa.
3. **Una cosa grande por pantalla:** lo que se usa todos los días manda; lo ocasional se guarda.
4. **Nadie se queda sin enterarse:** el aviso insiste hasta que cada uno responde.
5. **Privado por defecto:** sin cuentas; nada personal sale del teléfono sin cifrar.

## Accessibility & Inclusion
- **Personas mayores o con poca vista:** textos grandes, alto contraste y botones amplios.
- **Uso con manos sucias o mojadas:** botones grandes y separados, y que no exijan precisión.
- **Movimiento:** respetar la opción "reducir movimiento" del sistema (ya implementado).

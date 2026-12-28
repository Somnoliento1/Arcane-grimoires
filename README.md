# Arcane Grimoires: Chosen by Fate

Mod independiente para Minecraft Java 1.21.1 con Fabric, Fabric API y Java 21. En cada mundo, el servidor sortea el grimorio cuando el jugador acepta su destino.

## Jugar y compilar

Instalá el JAR principal junto con Fabric API en la carpeta de mods del cliente. En multijugador, instalá ambos también en el servidor. En IntelliJ IDEA, abrí esta carpeta como proyecto Gradle y seleccioná Java 21 como JVM de Gradle. La tarea `runClient` abre el cliente de desarrollo y `build` compila el JAR y ejecuta las comprobaciones.

Al entrar a un mundo nuevo, pulsá **Aceptar mi Destino**. En el ritual de 9 segundos orbitan los 12 tomos reales, uno por grimorio, en orden aleatorio. Los descartados se desvanecen en chispas hasta que quedan el elegido o los dos elegidos. **G** con un toque corto (menos de 0,5 s) invoca o retira el grimorio por una grieta dimensional. En reposo no hay modelo visible; en combate levita abierto al costado del hombro y deja las manos libres. Un hechizo desde reposo lo invoca automáticamente. Si hay dos grimorios, G invoca ambos de forma simultánea por grietas independientes de sus colores elementales. Al lanzar una técnica, el otro se guarda y queda desplegado solo el grimorio que la lanzó. Cambiá de grimorio con X y lanzá una técnica para intercambiarlos; volver a activar G despliega ambos de nuevo. Mantené **G** durante 0,5 s para abrir el **Almacén Dimensional** (18 espacios, 2 filas de 9), sin alterar el modo combate; los objetos se conservan al morir o reconectar. Requiere una vinculación. **K** abre el códice con una vista previa del libro, pestañas de nivel y un botón por cada tecla. **X** alterna si te eligieron dos grimorios.

Lanzá las técnicas directamente con **Z, C, V, B, R, F, Y y H**, en el orden de desbloqueo. Consultá las técnicas, sus costes y sus teclas en el Códice con **K**. El HUD muestra el icono, el nombre del grimorio activo y el maná encima de la comida. La barra sube una fila cuando aparecen las burbujas de oxígeno. Mientras se ve el grimorio, **F** tiene prioridad para lanzar la sexta técnica. Podés reasignar la técnica para dejar libre el intercambio de mano de Minecraft.

El nivel del portador y el maná se comparten entre sus dos grimorios. La reserva máxima es de **100 MP** en todos los niveles y se regenera a un promedio de **3,5 MP por segundo**. Cada técnica tiene su propio enfriamiento. Lanzar técnicas y derrotar enemigos da experiencia. Los ocho niveles de desbloqueo son **1, 10, 20, 35, 50, 65, 80 y 100**.

## Los 12 grimorios

| Rareza | Probabilidad | Grimorios |
| --- | ---: | --- |
| Común | 50 % | Llama Ceniza, Vendaval Cortante y Roca Primordial |
| Raro | 30 % | Mareas Abisales, Relámpago Carmesí y Bosque Espinado |
| Épico | 14 % | Invierno Eterno, Acero Fantasmal y Eclipse Sombrío |
| Legendario | 5 % | Vacío Estelar, Reloj Eterno y Gravedad Soberana |
| Anomalía mítica | 1 % | Dos grimorios distintos del catálogo |

Los 12 grimorios tienen sus ocho técnicas jugables, para un total de 96. Al actualizar, usá el mismo JAR 0.3.5 en el cliente y en el servidor. Se conservan las vinculaciones, los niveles y el porcentaje de maná de los guardados anteriores.

- **Cuerpo Etéreo.** Mantené Avanzar mirando hacia una pared de hasta tres bloques. Hace falta un espacio libre detrás.
- **Vuelo Gravitacional.** Usá el doble salto para volar. Cerca de una pared o del techo, sostené las teclas de movimiento para desplazarte por la superficie.
- **Eclipse Total.** Durante el eclipse, apuntá a un lugar libre y pulsá **N** para teletransportarte.
- **Rebobinar Posición.** Requiere cuatro segundos de historia reciente en la misma dimensión. Restaura posición, vida y maná, y cobra el coste de lanzamiento.

Las técnicas combinan poses procedurales y geometría 3D con partículas y sonidos de Minecraft. Las poses y los efectos propios del lanzamiento son visuales. El servidor comprueba permisos, maná, nivel y recarga y calcula los impactos. El movimiento gravitacional inclina el modelo del jugador cerca de paredes y techos. La cámara conserva la orientación habitual y el temblor y el FOV respetan los deslizadores de efectos de Minecraft. Cronostasis suspende entidades y hechizos locales mientras el reloj del mundo y la redstone siguen avanzando. El terreno modificado temporalmente puede restaurarse incluso después de reiniciar el servidor.

Los ataques y controles de área incluyen animales, aldeanos, gólems, criaturas neutrales y jugadores válidos. El lanzador y sus invocaciones quedan protegidos de su propia magia. Para golpear a otros jugadores se aplican el PvP del servidor, el fuego amigo de los equipos y las protecciones de Minecraft.

## Yeti astado

Vive en cuevas de hielo ocultas bajo los biomas nevados. Se entra cayendo por un agujero tapado con nieve en polvo. Con trucos, `/locate structure arcane_grimoires:yeti_cave` indica la más cercana.

Al morir suelta un cuerno rúnico, de 4 a 6 pieles, una piedra mágica y esencias de maná y de experiencia.

- **Rompeglaciares.** Mazo hecho con el cuerno, una piedra mágica, acero y pieles. El clic derecho gasta 20 MP, salta hacia adelante y golpea a todo lo que haya a 5 bloques.
- **Manto del yeti.** Pechera de cuero encerado mejorada con pieles y tiras de acero. Evita el congelamiento, permite caminar sobre la nieve en polvo y abarata un 25 % las técnicas de Invierno Eterno.

## Estructura

```text
src/main/java/com/arcanegrimoires/
  book/      AbstractGrimoire, las 12 clases, rarezas y sorteo
  data/      estado persistente y progreso del portador
  net/       intenciones del cliente y estado validado por el servidor
  ritual/    invocación, entidad temporal y etapas del ritual
  magic/     impactos, proyectiles, efectos temporales y técnicas
  client/    bienvenida, códice, acciones, HUD y renderizador del ritual
  client/vfx/ poses, libro flotante, geometría y efectos de cámara
  mixin/     guardado del jugador, bloqueo de movimiento y daño
src/main/resources/
  assets/    texturas del ritual y de los 12 tomos, nombres de controles
src/test/    comprobaciones del catálogo, el sorteo y el guardado
```

Para desarrollar otra técnica, implementá un método de lanzamiento en `magic/` y enlazalo con su entrada en la clase del grimorio. Los ejecutores reciben un `Cast` con el jugador, el mundo, la dirección y los métodos de impacto, selección, partículas y programación. El servidor valida el nivel, el coste, el enfriamiento y el grimorio activo antes de llamar al ejecutor. Reservá el código de renderizado para `client/`.

El sorteo se guarda al aceptar. Si el jugador se desconecta antes de vincular el tomo, al volver se inicia el ritual con el resultado que ya estaba decidido.

## Comandos de operador

Estos comandos existen también en el JAR instalado. Requieren trucos en un mundo local o permisos de operador en un servidor. El modo creativo por sí solo no otorga permisos.

- `/grimorios reroll` vuelve a sortear tus grimorios e inicia el ritual directamente. Usa las probabilidades habituales y puede repetir uno que ya tenías.
- `/grimorios reroll <jugador>` inicia el sorteo para un jugador conectado. También funciona desde la consola del servidor.
- `/grimorios vincular ash_flame` elige Llama Ceniza e inicia su ritual. Pulsá **Tab** después de `vincular` para ver los identificadores.
- `/grimorios vincular ash_flame stellar_void` inicia el ritual doble con los dos tomos elegidos.
- `/grimorios experiencia @s 60000` te lleva al nivel 100 para probar las ocho técnicas.
- `/grimorios enfriamientos omitir` quita las recargas para probar técnicas sin esperar. `restaurar` las devuelve, `reiniciar` las pone en cero una vez y `estado` muestra cómo están. Todos aceptan jugadores al final.

El sorteo y la vinculación elegida conservan tu nivel, experiencia y maná. Las recargas de un grimorio que vuelva a salir siguen asociadas a ese tomo. El cliente de desarrollo de IntelliJ ofrece además estos comandos de prueba.

- `/grimorios-prueba reiniciar` borra la vinculación del jugador que lo ejecuta dentro del mundo de prueba.
- `/grimorios-prueba vincular ash_flame` fuerza el ritual de Llama Ceniza.
- `/grimorios-prueba vincular cutting_gale primordial_stone` fuerza el ritual doble.
- `/grimorios-prueba lanzar 4` prueba la cuarta técnica activa con las mismas comprobaciones de nivel, maná y enfriamiento que el botón del menú.

Los comandos `grimorios-prueba` solo se registran en el entorno de desarrollo.



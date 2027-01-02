# Arcane Grimoires: Chosen by Fate

Mod independiente para Minecraft Java 1.21.1 con Fabric, Java 21 y estas librerías: Fabric API, GeckoLib 4.8.2, Veil 4.6.2 y Player Animation Library 1.1.7. En cada mundo, el servidor sortea el grimorio cuando el jugador acepta su destino.

## Jugar y compilar

Instalá el JAR principal junto con esas cuatro librerías en la carpeta de mods del cliente. En multijugador, instalá lo mismo también en el servidor. Si usás Sodium, Veil pide la versión 0.8.14 o una más nueva. En IntelliJ IDEA, abrí esta carpeta como proyecto Gradle y seleccioná Java 21 como JVM de Gradle. La tarea `runClient` abre el cliente de desarrollo y `build` compila el JAR y ejecuta las comprobaciones.

Al entrar a un mundo nuevo, pulsá **Aceptar mi Destino**. En el ritual de 10,5 segundos orbitan los 12 grimorios, cada uno con su propio diseño y a media luz, en orden aleatorio. Los descartados se desvanecen en chispas hasta que quedan el elegido o los dos elegidos, que despiertan al revelarse. **G** con un toque corto (menos de 0,5 s) invoca o retira el grimorio por una grieta dimensional. En reposo no hay modelo visible; en combate levita abierto al costado del hombro, casi vertical, y deja las manos libres. Un hechizo desde reposo lo invoca automáticamente. Si hay dos grimorios, G invoca ambos de forma simultánea por grietas independientes de sus colores elementales. Al lanzar una técnica, el otro se guarda y queda desplegado solo el grimorio que la lanzó. Cambiá de grimorio con B y lanzá una técnica para intercambiarlos; volver a activar G despliega ambos de nuevo. Mantené **G** durante 0,5 s para abrir el **Almacén Dimensional** (18 espacios, 2 filas de 9), sin alterar el modo combate; los objetos se conservan al morir o reconectar. Requiere una vinculación. **K** abre el códice con una vista previa del libro, una pestaña por nivel y los dos sets de técnicas. **B** alterna si te eligieron dos grimorios.

Cada grimorio tiene **dos sets de cuatro técnicas**. Lanzá las del set activo con **Z, X, C y V** y pasá de un set al otro con **H**. En el Códice, elegí un nivel y después una ranura para armar los sets a tu gusto. Consultá las técnicas, sus costes y sus teclas en el Códice con **K**. El HUD muestra el icono, el nombre del grimorio activo y el maná encima de la comida. La barra sube una fila cuando aparecen las burbujas de oxígeno. La técnica definitiva (nivel 100) pide marcar **cuatro números en 3,2 segundos** con las teclas 1 a 4: con los cuatro aciertos hace un 40 % más de daño, con dos o tres sale con retroceso mágico y con menos colapsa. Esa canalización se puede apagar desde el Códice.

El nivel del portador y el maná se comparten entre sus dos grimorios. La reserva máxima es de **100 MP** en todos los niveles (140 con el Amuleto de la Reserva) y se regenera a un promedio de **3,5 MP por segundo**. Cada técnica tiene su propio enfriamiento. Lanzar técnicas y derrotar enemigos da experiencia. Los ocho niveles de desbloqueo son **1, 10, 20, 35, 50, 65, 80 y 100**.

## Los 12 grimorios

| Rareza | Probabilidad | Grimorios |
| --- | ---: | --- |
| Común | 50 % | Llama Ceniza, Vendaval Cortante y Roca Primordial |
| Raro | 30 % | Mareas Abisales, Relámpago Carmesí y Bosque Espinado |
| Épico | 14 % | Invierno Eterno, Acero Fantasmal y Eclipse Sombrío |
| Legendario | 5 % | Vacío Estelar, Reloj Eterno y Gravedad Soberana |
| Anomalía mítica | 1 % | Dos grimorios distintos del catálogo |

Cada grimorio es un libro distinto. Cerrado muestra su tapa, y abierto hace aparecer una pieza sobre las páginas.

| Grimorio | Libro | Sobre las páginas |
| --- | --- | --- |
| Llama Ceniza | Basalto partido por lava, con llamas en el borde | Una fogata |
| Vendaval Cortante | Una espiral de viento y alas de plumas que se despliegan al abrirlo | Un remolino |
| Roca Primordial | Bloques de roca con musgo y ámbar | Un cristal de ámbar |
| Mareas Abisales | Un ojo de buey al fondo del mar, con coral y tentáculos | Una gota y su oleaje |
| Relámpago Carmesí | Hierro negro con un rayo, y arcos eléctricos entre sus varillas | Un rayo |
| Bosque Espinado | Corteza atada con zarzas y una rosa que se abre | Una flor |
| Invierno Eterno | Hielo con un copo, cristales y carámbanos | Un copo de nieve |
| Acero Fantasmal | Placas remachadas y una espada, con espadas espectrales alrededor | Una espada |
| Eclipse Sombrío | Un sol negro con su corona, garras y lunas | Un eclipse |
| Vacío Estelar | Una cripta de piedra cuyas puertas se abren al vacío, que tiene profundidad real | Un núcleo oscuro con su anillo |
| Reloj Eterno | Un reloj con agujas y engranajes que giran | Un reloj de arena |
| Gravedad Soberana | Una tapa en pedazos alrededor de una estrella negra, con una corona encima | Una estrella con su disco |

`scripts/grimoire_assets.py` genera la forma, los movimientos, las texturas y los íconos (`assets/arcane_grimoires/grimoire/*.json`), y `client/vfx/GrimoireShape.java` los dibuja. En el juego, F3+T recarga los cambios.

Los 12 grimorios tienen sus ocho técnicas jugables, para un total de 96. Al actualizar, usá el mismo JAR en el cliente y en el servidor. Se conservan las vinculaciones, los niveles y el porcentaje de maná de los guardados anteriores.

- **Cuerpo Etéreo.** Mantené Avanzar mirando hacia una pared de hasta tres bloques. Hace falta un espacio libre detrás.
- **Vuelo Gravitacional.** Despegás solo, sobre dos bloques del suelo. Saltar sube y Agacharse baja. Cerca de una pared o del techo, sostené las teclas de movimiento para desplazarte por la superficie. Al terminar, los bloques te bajan despacio.
- **Eclipse Total.** Durante el eclipse, apuntá a un lugar libre y pulsá **N** para teletransportarte.
- **Rebobinar Posición.** Requiere cuatro segundos de historia reciente en la misma dimensión. Restaura posición, vida y maná, y cobra el coste de lanzamiento.

Las técnicas combinan poses procedurales y geometría 3D con partículas y sonidos de Minecraft. Las poses y los efectos propios del lanzamiento son visuales. El servidor comprueba permisos, maná, nivel y recarga y calcula los impactos. El movimiento gravitacional inclina el modelo del jugador cerca de paredes y techos. La cámara conserva la orientación habitual y el temblor y el FOV respetan los deslizadores de efectos de Minecraft. Cronostasis suspende entidades y hechizos locales mientras el reloj del mundo y la redstone siguen avanzando. El terreno modificado temporalmente puede restaurarse incluso después de reiniciar el servidor.

Los ataques y controles de área incluyen animales, aldeanos, gólems, criaturas neutrales y jugadores válidos. El lanzador y sus invocaciones quedan protegidos de su propia magia. Para golpear a otros jugadores se aplican el PvP del servidor, el fuego amigo de los equipos y las protecciones de Minecraft.

## Combos elementales

Un hechizo deja su elemento durante 6 segundos en cada enemigo que alcanza, y unas partículas lo muestran. Si después llega el elemento que combina, salta el combo. No importa el orden ni quién lanzó cada hechizo: sirve con dos grimorios propios o con un amigo.

| Combo | Grimorios | Efecto |
| --- | --- | --- |
| Electrocución | Mareas Abisales y Relámpago Carmesí | Salta entre hasta cinco enemigos y los frena 1 segundo. Hace 10 de daño al primero y a los que tenían agua encima, a los que llega hasta a 8 bloques. Al resto le hace 6 y llega a 6 bloques. |
| Estallido de vapor | Invierno Eterno y Llama Ceniza | Hace 10 de daño a 4 bloques a la redonda, empuja y ciega 2 segundos. |

El combo gasta los dos elementos, y ese enemigo no recibe otro hasta 3 segundos después. Los números están al principio de `ElementalCombos`.

## La Carga de Relámpago Carmesí

Cada golpe eléctrico del grimorio le deja una carga al enemigo, hasta 3, durante 12 segundos. Se ven como arcos rojos que giran a su alrededor. Unas técnicas las dejan y otras las aprovechan.

| Técnica | Qué hace con la Carga |
| --- | --- |
| Descarga en Cadena | Deja una carga en cada enemigo que toca |
| Destello Instantáneo | Si apuntás a un enemigo cargado, aparecés detrás de él y lo golpeás |
| Campo Electromagnético | Frena las flechas en el aire. Repetir la tecla las devuelve electrificadas: hacen 4 de daño más y dejan una carga |
| Lanzas de Trueno | Cada pulsación de la tecla tira una. Quedan clavadas 8 segundos y la corriente entre ellas daña y carga a quien la cruza |
| Sobrecarga Neural | Paraliza 3 segundos. Quien tenía 3 cargas las gasta y explota: 13 de daño, y 6 a los que están cerca |
| Modo Dios del Trueno | Los golpes básicos sueltan un rayo y correr deja un rastro eléctrico; los dos cargan |
| Juicio Celestial | Después del rayo cae otro, de 10 de daño, sobre cada enemigo con 3 cargas |
| Tormenta Apocalíptica | Los rayos buscan primero a los enemigos con más cargas y pegan 2 más por cada una |

Los gestos del portador y las convulsiones de Sobrecarga Neural están animados en Blender (`blender/crimson.py` y `blender/shock.py`, que escriben los archivos de `player_animations` y `shock`). Hay una convulsión para cada tipo de cuerpo, y `ShockBody` decide cuál le toca a cada criatura por el nombre de las partes de su modelo. Los jefes y los que tienen 100 de vida o más apenas se sacuden.

## Novena técnica oculta

Cada grimorio esconde una novena técnica, que no ocupa ninguna de las ocho casillas. Para conseguirla:

1. **Vencé al jefe del grimorio.** Deja una **Página prohibida** para cada jugador que esté a 64 bloques o menos.
2. **Leé la página** con clic derecho. Se consume y desbloquea para siempre la receta de la reliquia. Sin leerla, ni la mesa de trabajo ni el fabricador automático arman esa receta.
3. **Crafteá la reliquia.** Todas llevan cuatro materiales propios en las esquinas, dos piedras mágicas de nivel alto arriba y abajo, y en el medio una esencia de maná, el material central y una esencia de afinidad.
4. **Usala con clic derecho**, con ese grimorio activo y en nivel 100. Se consume y enseña la técnica, que se conserva al morir y al volver a sortear.

La técnica se lanza con **O**, gasta 100 MP y tarda 240 s en recargar (Realidad Partida, 300 s). El Códice (**K**) no la menciona hasta que se lee la página.

| Grimorio | Jefe | Reliquia | Esquinas · centro | Novena técnica |
| --- | --- | --- | --- | --- |
| Llama Ceniza | Salamandra Volcánica | Ascua Primigenia | vara de blaze · chatarra de netherita | **Ave del Fin:** un fénix sale de atrás tuyo, quema lo que cruza, sube y cae en picada donde apuntaste |
| Vendaval Cortante | Roc de la Tormenta | Pluma del Cielo Roto | carga de viento · vara de breeze | **Ojo del Cielo Roto:** un huracán a tu alrededor levanta a los enemigos y siete tajos los cortan en el aire |
| Roca Primordial | Titán de Ámbar | Corazón de Ámbar | fragmento de amatista · escombros ancestrales | **Manos del Titán:** dos manos de piedra salen del suelo, aplauden sobre los enemigos y después caen juntas |
| Mareas Abisales | Leviatán Abisal | Perla de la Fosa | cristales de prismarina · corazón del mar | **Abrazo del Kraken:** se abre una fosa y ocho tentáculos golpean uno por uno antes de cerrarse |
| Relámpago Carmesí | Behemot del Trueno | Cuerno del Trueno | bloque de redstone · pararrayos | **Lanza del Juicio Final:** una lanza de rayo que cargás en la mano y atraviesa 64 bloques hasta estallar |
| Bosque Espinado | Hidra de Espinas | Semilla Devoradora | bayas dulces · rosa de Wither | **Rosa Devoradora:** una rosa gigante atrapa a los enemigos, se cierra y los devora |
| Invierno Eterno | Dragón de Escarcha | Lágrima de Escarcha | hielo azul · diamante | **Catedral de Escarcha:** una catedral de hielo congela lo que quede adentro y se rompe en pedazos |
| Acero Fantasmal | Saber | Empuñadura Sin Rey | bloque de hierro · lingote de netherita | **Espada del Rey Caído:** una espada gigantesca cae del cielo y desde ella salen tres ondas de cuchillas |
| Eclipse Sombrío | Lobo del Eclipse | Ojo Umbrío | fragmento de eco · calavera de esqueleto Wither | **Fauces de la Noche:** unas fauces de sombra se abren en el suelo y muerden tres veces |
| Vacío Estelar | Heraldo de la Ruptura | Corazón de la Ruptura | ojo de ender · estrella del Nether | **Realidad Partida**, la que ya existía |
| Reloj Eterno | Esfinge del Tiempo | Engranaje Detenido | reloj · brújula de recuperación | **Última Hora:** un reloj da doce campanadas; la última repite el daño de las once anteriores |
| Gravedad Soberana | Soberano del Abismo | Fragmento de Luna | caparazón de shulker · magnetita | **Caída de la Luna:** la luna baja y aplasta la zona, y después estalla |

Las páginas prohibidas no son las [páginas selladas](#páginas-selladas-formas-prohibidas), que reescriben una de las ocho técnicas y siguen igual.

El catálogo, con el alcance y los tiempos de cada técnica, está en `secret/Secret.java`; lo que hacen, en `magic/SecretArts.java`, y cómo se ven, en `client/vfx/SecretView.java`. `scripts/secret_assets.py` genera los íconos, los modelos, las recetas y los textos.

Las animaciones están hechas en Blender, salvo la de Realidad Partida: `blender/novena.py` mueve las criaturas y las piezas grandes (`assets/arcane_grimoires/ninth/`) y `blender/novena_gestos.py`, el cuerpo del que lanza (`player_animations/ninth_*`). [blender/README.md](blender/README.md) explica cómo retocarlas.

### Realidad Partida, la de Vacío Estelar

**Realidad Partida** no ocupa ninguna de las ocho casillas ni aparece en el códice hasta que se aprende. La enseña el **Corazón de la Ruptura** (`arcane_grimoires:rift_heart`): con Vacío Estelar vinculado, el clic derecho lo consume y el portador conserva la técnica para siempre, incluso si después cambia de grimorio y vuelve.

- **O** la lanza con Vacío Estelar activo y los pies en el suelo. Gasta los 100 MP y tarda 300 s en recargar.
- La mano alzada junta un relámpago, una línea de luz corta el mundo hacia adelante y las dos mitades se separan de a saltos: cada golpe de la música abre la brecha un poco más y, al final, otros cuatro golpes la cierran. La franja llega a 46 bloques de largo y 34 de ancho.
- Daña al cortar, al abrirse, mientras se está adentro y al cerrarse. No rompe bloques.
- La cinemática solo la ve quien la lanza. Durante ella no puede actuar ni recibir daño.

El Corazón se craftea después de leer la página prohibida que deja el [Heraldo de la Ruptura](#heraldo-de-la-ruptura). Para probar la técnica sin pelear, `/give @s arcane_grimoires:rift_heart` lo entrega.

La pose es una animación de Player Animation Library (`player_animations/reality_rift.json`), que se puede abrir y retocar en Blockbench. El espacio de adentro, la luz de la mano, el resplandor y la onda que sale con cada golpe son shaders de Veil (`pinwheel/shaders/program/reality_rift` y `pinwheel/post/reality_rift.json`). Con un paquete de shaders de Iris activo la técnica se dibuja sin esos shaders, como antes de la 0.3.30.

## Dungeons de los jefes

El yeti astado, el Campeón del Coliseo, el Heraldo de la Ruptura y las [diez bestias de los grimorios](#bestias-de-los-grimorios) esperan en una dungeon propia. En la superficie hay una estructura con un portal: al cruzarlo se entra, y todos los que crucen el mismo portal se encuentran adentro.

| Dungeon | Dónde está el portal | Jefe |
| --- | --- | --- |
| **Guarida del Yeti** | Una colina de hielo con dos colmillos, en los biomas nevados (`yeti_den`) | Yeti astado: 250 de vida, y 90 más por cada compañero |
| **Hipogeo del Campeón** | El centro de la arena del [Coliseo en ruinas](#coliseo-en-ruinas) (`coliseum`) | Las tres oleadas del Coliseo, con el Campeón y el Coloso |
| **Abismo de la Ruptura** | Un santuario de obsidiana en llanuras, bosques, taigas, junglas, sabanas y badlands (`rupture_sanctuary`). El portal duerme hasta que alguien toca el Cuerno de la Ruptura al lado | [Heraldo de la Ruptura](#heraldo-de-la-ruptura) |

Con trucos, `/locate structure arcane_grimoires:yeti_den` indica la más cercana; lo mismo con los otros dos nombres. Las entradas de las bestias están en su sección.

Hay además [dungeons comunes](#dungeons-comunes), sin jefe. Cada una se arma distinta: salas, pasillos, trampas en el piso, una sala con plataformas sobre un pozo, un descanso con cofre y horno, un tesoro y una sala secreta. Tres o cuatro salas se cierran al entrar y cada una da un **sello** al vencer a sus enemigos: casi todas en dos oleadas, y una con un guardián más fuerte, que deja un cofre bueno. Con todos los sellos se abre el portón del jefe. Las paredes no se rompen, y caer al pozo quita 4 de vida y devuelve a la entrada de la sala.

El portal de la entrada permite salir y volver cuando se quiera, también después de morir: los sellos ganados quedan. Si no queda nadie peleando, la sala o el jefe vuelven a empezar. Al vencer al jefe se abre un portal de salida y la dungeon se cierra a los 5 minutos. Después el portal descansa 60 minutos de juego y lleva a una dungeon nueva; el del Heraldo vuelve a dormirse y pide otro cuerno.

Cada victoria da a cada participante, además del botín del jefe, dos piezas que todavía no haya recibido. Con el set completo da una repetida, al azar:

| Set | Piezas | Con las cuatro puestas |
| --- | --- | --- |
| **Del Yeti** | Capucha, Manto, grebas y botas | Quien te hiere queda ralentizado 3 segundos |
| **Del Campeón** | Yelmo, coraza, grebas, sandalias y el **Gladius del Campeón**, que con clic derecho gira y golpea alrededor | Cada muerte da Fuerza y Velocidad por 6 segundos |
| **De la Ruptura** | Corona, coraza, grebas y botas | 15 % de probabilidad de evitar un golpe |

El generador es `dungeon/Architect.java` y los colores, bloques y enemigos de cada una están en `dungeon/DungeonKind.java`: para sumar un jefe se agrega un valor ahí y su cámara final en `worldgen/BossHalls.java`. El recorrido de cada bestia está en `DungeonKind`, y la forma de su cámara, el dibujo del piso, los monumentos y su sala propia, en `dungeon/Landmarks.java`. Las peleas y los portales están en `dungeon/DungeonRun.java` y `dungeon/Dungeons.java`, el botín en `dungeon/DungeonGear.java` y las entradas en `worldgen/GateShape.java`. `scripts/dungeon_assets.py` genera las texturas y los íconos. Para probar en desarrollo, dentro de una dungeon `/grimorios-prueba mazmorra sellos` gana los sellos y `/grimorios-prueba mazmorra boss` lleva al jefe.

## Dungeons comunes

No tienen jefe ni set: son más cortas, con criaturas normales. Se entra por el portal de una casa en ruinas, más chica que las entradas de los jefes.

| Dungeon | Criaturas | Dónde está el portal |
| --- | --- | --- |
| **Catacumbas olvidadas** (`catacombs_gate`) | Zombis, esqueletos, zombis momificados y esqueletos del pantano | Llanuras, bosques, praderas, pantanos y taigas |
| **Mina perdida** (`mine_gate`) | Zombis, esqueletos, arañas, arañas de cueva y creepers | Montañas ventosas, badlands, sabanas y taigas |
| **Madriguera de goblins** (`warren_gate`) | Goblins, chamanes goblin, arañas y zombis | Llanuras, bosques, junglas, sabanas, cerezos y desiertos |

Dos sellos abren la última sala. Ahí se resisten tres oleadas, la última con un capitán más fuerte, y quedan cofres buenos: uno por cada jugador que esté adentro, hasta cuatro. Después el portal descansa 60 minutos y lleva a una nueva, como los otros.

**Para sumar una criatura** alcanza con agregarla a la lista de su dungeon en `data/arcane_grimoires/tags/entity_type/dungeon/` (o en `scripts/common_data.py`, que la escribe). Sirve cualquier criatura del juego, del mod o de otro mod. **Para sumar una dungeon común** se agrega un valor al final de `dungeon/DungeonKind.java` con sus bloques y su recorrido, una entrada en `scripts/common_data.py` y los colores de su portal en `scripts/dungeon_assets.py`.

## Bestias de los grimorios

Cada grimorio tiene un jefe de su mismo elemento. El de Vacío Estelar es el [Heraldo de la Ruptura](#heraldo-de-la-ruptura) y la de Acero Fantasmal es Saber; los otros diez son estas bestias, cada una al final de su dungeon. No reemplazan a los guardianes de los duelos. Cuanto más raro es el grimorio, más difícil es la pelea y menos aparece su entrada:

| Rareza | Vida | Fases | Ataques | Daño de los ataques | Descanso entre ataques | Daño máximo por golpe recibido |
| --- | --- | --- | --- | --- | --- | --- |
| Común | 350 | 1 | 4 | ×0,75 | 1,5 s | 9 % de su vida |
| Raro | 550 | 2 | 6 | ×0,95 | 1,1 s | 7 % |
| Épico | 800 | 3 | 7 | ×1,15 | 0,8 s | 5,5 % |
| Legendario | 1000 | 4 | 8 | ×1,35 | 0,6 s | 5 % |

| Bestia | Grimorio | Rareza | Dónde está el portal | Con las cuatro piezas puestas | Arma y su clic derecho |
| --- | --- | --- | --- | --- | --- |
| **Salamandra Volcánica** (`salamander`) | Llama Ceniza | Común | Badlands, desiertos y sabanas | El fuego y la lava no hacen daño | **Colmillo de Magma:** una línea de fuego que deja el suelo ardiendo |
| **Roc de la Tormenta** (`roc`) | Vendaval Cortante | Común | Montañas ventosas, praderas, cerezos y girasoles | Salto más alto y caídas sin daño | **Garras del Roc:** cinco plumas en abanico |
| **Titán de Ámbar** (`titan`) | Roca Primordial | Común | Llanuras, bosques y badlands con árboles | Resistencia con media vida o menos | **Maza de Ámbar:** un golpe al suelo y una onda |
| **Leviatán Abisal** (`leviathan`) | Mareas Abisales | Raro | Playas, costas y pantanos | Respirar y nadar como un delfín | **Tridente Abisal:** una marejada ancha |
| **Behemot del Trueno** (`behemoth`) | Relámpago Carmesí | Raro | Llanuras, sabanas y taigas | Los golpes debilitan 3 s | **Cuerno del Trueno:** una embestida |
| **Hidra de Espinas** (`hydra`) | Bosque Espinado | Raro | Junglas y pantanos | Regeneración con media vida o menos | **Colmillo de la Hidra:** raíces y veneno |
| **Dragón de Escarcha** (`dragon`) | Invierno Eterno | Épico | Biomas nevados | Los golpes ralentizan 3 s | **Espada del Invierno:** tres alientos de hielo |
| **Lobo del Eclipse** (`wolf`) | Eclipse Sombrío | Épico | Bosques oscuros y taigas | Visión nocturna y Velocidad | **Colmillo del Eclipse:** aparecer detrás del enemigo |
| **Esfinge del Tiempo** (`sphinx`) | Reloj Eterno | Legendario | Desiertos, badlands y sabanas | Cada muerte adelanta 2 s las recargas | **Aguja de la Esfinge:** campanadas y 3 s menos de recarga |
| **Soberano del Abismo** (`sovereign`) | Gravedad Soberana | Legendario | Montañas ventosas, praderas, bosques y llanuras | Resistencia permanente | **Cetro del Abismo:** junta a los enemigos y los aplasta |

- **Dónde.** `/locate structure arcane_grimoires:salamander_gate` indica la entrada más cercana; el nombre entre paréntesis cambia para las otras. Solo aparecen en zonas que todavía no se exploraron.
- **La pelea.** Los ataques grandes se marcan en el piso antes de caer, y algunos las dejan expuestas unos segundos, en los que reciben un 50 % más de daño. Solo se las puede herir desde adentro de su círculo. Cada fase empieza con un rugido que no se puede interrumpir y un ataque nuevo. En grupo, cada compañero reduce el daño que reciben.
- **La dungeon.** Cada bestia tiene la suya: un recorrido con otro orden de salas, una sala que no aparece en ninguna otra (con un cofre) y una cámara final con su forma, su dibujo en el piso y sus monumentos. Las de rareza mayor suelen ser más largas. Las de épicas y legendarias traen un enemigo más en cada oleada, y los cofres mejoran con la rareza.
- **Botín.** Piedras mágicas, esencias y materiales, más cuanto más rara. Las épicas y legendarias sueltan siempre una página sellada; las comunes, un 15 % de las veces, y las raras, un 30 %. Además, dos piezas del set por victoria, como los otros jefes.

La vida, el daño y los descansos están en `duel/Beast.java`, los ataques en `duel/BeastMoves.java`, las armas en `duel/BeastCall.java` y los sets en `dungeon/BeastSets.java`. `scripts/beast_assets.py` genera los modelos, las animaciones y las texturas; `scripts/beast_data.py`, los biomas, las entradas, los cofres y los textos.

## Yeti astado

Espera al final de la [Guarida del Yeti](#dungeons-de-los-jefes). Las cuevas ocultas bajo la nieve que ya se generaron en mundos empezados siguen ahí, pero no aparecen nuevas.

Al morir suelta un cuerno rúnico, de 4 a 6 pieles, una piedra mágica y esencias de maná y de experiencia.

- **Rompeglaciares.** Mazo hecho con el cuerno, una piedra mágica, acero y pieles. El clic derecho gasta 20 MP, salta hacia adelante y golpea a todo lo que haya a 5 bloques.
- **Manto del yeti.** Pechera de cuero encerado mejorada con pieles y tiras de acero. Evita el congelamiento, permite caminar sobre la nieve en polvo y abarata un 25 % las técnicas de Invierno Eterno.

## Mímico de grimorio

Un libro cerrado en el suelo, con el aspecto de cualquiera de los 12 grimorios, que despierta cuando alguien se acerca a menos de 2,5 bloques. Aparece de a uno, en la oscuridad de casi todos los biomas del mundo normal, y junto a los estantes de las bibliotecas de fortalezas y mansiones. Esto último solo pasa en zonas que todavía no se exploraron.

- **Cómo reconocerlo.** Cada ocho segundos se entreabre y asoma un ojo. Un grimorio de verdad nunca queda tirado en el suelo.
- **Mordida.** Hace 5 de daño y roba el 15 % del maná máximo (15 MP, o 21 con el Amuleto de la Reserva). Si lo intentan agarrar con clic derecho, la primera mordida roba el 30 %. Se cura con lo que bebe.
- **Cómo ganarle.** Agachado no se da cuenta de que uno se acerca, y el primer golpe con el libro cerrado hace el doble de daño. Tiene 30 de vida. Al morir devuelve el maná que robó.
- **Si pierde a su presa,** a los 5 segundos se vuelve a cerrar.
- **Botín.** De 1 a 3 páginas arcanas, papel o un libro y, si lo derrota un jugador, puede soltar esencia de maná (45 %), un libro encantado (20 %) o una piedra mágica media (10 %).

Los números están al principio de `mob/GrimoireMimicEntity.java`. `scripts/mimic_assets.py` genera el modelo, las animaciones y las texturas, con los colores de cada grimorio; hay que volver a ejecutarlo si cambian en `grimoire_assets.py`. El mímico no copia el relieve ni lo que flota alrededor del libro: así se lo distingue.

## Chamán goblin

Vive en el campamento goblin, junto al tótem, y ocupa el lugar de uno de sus ocho guardias. Aparece en los campamentos que todavía no se visitaron. Se queda detrás de los demás y retrocede si alguien se le acerca.

- **Curación.** Cristal verde. Cura 6 de vida a los tres goblins más heridos que vea a 10 bloques, él incluido. Recarga en 6 segundos y la usa también fuera de combate.
- **Grito de guerra.** Cristal rojo y dos golpes de bastón en el suelo. Da Fuerza I y Velocidad I durante 10 segundos a cuatro goblins que estén peleando. Recarga en 16 segundos.
- **Cómo ganarle.** Tarda cerca de un segundo en lanzar cada hechizo, y cualquier golpe que reciba en ese momento lo corta y lo deja 3 segundos sin magia. Al morir, los goblins pierden la fuerza que les dio. Tiene 28 de vida y su bastón hace 3 de daño y empuja.
- **Botín.** Una o dos esencias de maná, huesos, plumas o esmeraldas y, si lo derrota un jugador, puede soltar esencia de afinidad (40 %) o una piedra mágica media (15 %).

Los números están al principio de `worldgen/GoblinShamanEntity.java`. `scripts/shaman_assets.py` genera el modelo, las animaciones y la textura a partir del goblin; hay que volver a ejecutarlo si cambia el goblin.

## Magos corruptos

Son nueve, cada uno con un grimorio. Llevan su libro abierto mientras pelean, no se atacan entre ellos y aparecen de noche en la superficie.

| Mago | Vida | Dónde aparece | Hechizos |
| --- | --- | --- | --- |
| **Mago corrupto** (Mareas Abisales) | 45 | Llanuras, bosques, taigas, costas y pantanos | Un ahogado con una medusa de sombrero y un báculo de coral, que pelea de lejos. Lanza tres hechizos del grimorio debilitados: Ráfaga Abisal, Prisión de Burbuja, que suelta al segundo, y Fauces del Leviatán. Los otros tres son suyos: tres tentáculos que caen sobre la franja marcada en el piso, una ola que se salta y un charco en el que se vuelve para escapar |
| **De ceniza** (Llama Ceniza) | 45 | Desiertos, badlands y sabanas | Tres brasas seguidas, un meteorito que marca el piso antes de caer y un látigo de fuego si te acercás |
| **De roca** (Roca Primordial) | 70 | Montañas, praderas y arboledas de cerezos | Una hilera de púas, una roca arrancada del suelo, un puñetazo al piso que se esquiva saltando y una coraza de tres piedras: cada una frena un golpe |
| **Del rayo** (Relámpago Carmesí) | 38 | Junglas y sabanas azotadas por el viento; con tormenta eléctrica, también donde vive el de Mareas Abisales, aunque sea de día | Una descarga que avisa con un hilo rojo y deja de apuntar antes de salir, tres rayos del cielo y un salto que deja una descarga atrás |
| **Del vendaval** (Vendaval Cortante) | 36 | Llanuras, praderas, playas, costas de piedra y colinas y sabanas azotadas por el viento | Un errante con sombrero de paja, bufanda y una guadaña con filo de viento, que retrocede si te acercás. Del grimorio: dos ráfagas cortantes, un ciclón que avanza en línea recta y una onda que te aleja. Suyo: las cinco plumas de su hombro, que cortan al salir y otra vez al volver |
| **De espinas** (Bosque Espinado) | 54 | Bosques, junglas y manglares | Un ciervo de madera que casi no camina. Del grimorio: dardos de espina, raíces que viajan bajo tierra y te sujetan, y esporas. Suyo: una semilla que hace crecer un zarzal donde cae |
| **De escarcha** (Invierno Eterno) | 56 | Llanuras, taigas, montañas y playas nevadas | Lento y con una guja. Del grimorio: un carámbano y un anillo de escarcha que congela y se salta. Suyos: cinco témpanos que marcan el piso antes de caer y un tajo si te acercás |
| **De sombra** (Eclipse Sombrío) | 48 | Bosques oscuros, pantanos y taigas | Pelea con las manos. Del grimorio: un tajo, cadenas que salen del círculo marcado y un agujero negro que atrae. Suyo: su sombra se arrastra hasta vos y se cierra como una garra |
| **De acero** (Acero Fantasmal) | 60 | Badlands, sabanas, llanuras y montañas de piedra | Una armadura vacía que flota sobre un anillo de seis espadas, con un mandoble, y que va hacia vos. Del grimorio: tres dagas y la guillotina. Suyos: una jaula de espadas que se cierra y una estocada en línea recta |

Los biomas están en `data/arcane_grimoires/tags/worldgen/biome/has_corrupted_mage.json`, `has_ash_mage.json`, `has_stone_mage.json`, `has_thunder_mage.json`, `has_gale_mage.json`, `has_thorn_mage.json`, `has_frost_mage.json`, `has_shadow_mage.json` y `has_steel_mage.json`. Los modelos y texturas salen de `scripts/mage_assets.py`, que los arma a partir de `geo/mago_corrupto.geo.json` (ya no es un mob, solo la base), y las animaciones, de `blender/mages.py`. Para probarlos, cada uno tiene su huevo generador en el modo creativo y su nombre en `/grimorios mago`.

## Coliseo en ruinas

Aparece en llanuras, praderas, sabanas y desiertos, sobre terreno llano. Con trucos, `/locate structure arcane_grimoires:coliseum` indica el más cercano. Solo se genera en zonas del mundo que todavía no se exploraron.

- **La prueba.** El portal del centro de la arena lleva a la [dungeon del Campeón](#dungeons-de-los-jefes), y al final hay otra arena con el altar. El clic derecho en el altar la inicia. En los Coliseos que ya estaban generados el altar sigue en la arena de siempre. Son tres oleadas: cuatro esqueletos gladiadores, el Campeón con dos gladiadores, y el Coloso. En las dos primeras sale uno más por cada compañero. Si no queda nadie adentro durante 20 segundos, se cancela y se puede empezar de nuevo. Después de una victoria el altar descansa 60 minutos.
- **Campeón del Coliseo.** Tiene 160 de vida, y 50 más por cada jugador extra. De lejos lanza su red y, con menos de media vida o rodeado, gira con la espada.
- **Coloso del Coliseo.** Un esqueleto romano gigante que rompe el suelo y queda enterrado hasta la cintura. Tiene 400 de vida, y 130 más por cada jugador extra. Su entrada es una escena de 9 segundos que se salta agachándose.
  - Ataques: puñetazo (deja el puño clavado en la arena), barrido, roca arrojada y golpe doble con una onda que se esquiva saltando.
  - Brazos: cada uno aguanta 60 de daño. Al romper los dos queda noqueado 9 segundos, abre las costillas y el núcleo recibe el 150 % del daño. El resto del cuerpo casi no lo siente (12 %, y la cabeza 50 %). Después se levanta con los brazos enteros y ataca más seguido.
  - Roca: un golpe en el aire se la devuelve, le quita 34 de vida y lo deja aturdido con las dos manos al alcance.
  - Ningún golpe le saca más del 12 % de la vida.
- **Red del Gladiador.** La suelta siempre el Campeón. El clic derecho la lanza: retiene 4 segundos a una criatura, 2 a un jugador y 1,5 a un jefe. Recarga en 15 segundos, no gasta maná y se repara con hilo en el yunque.

`scripts/coliseum_assets.py` genera el modelo, las animaciones y las texturas del Campeón, la red y el altar. `scripts/colossus_assets.py` genera el Coloso. Sus movimientos se calculan en `coliseum/ColossusPose.java`, que usan tanto el dibujo como las zonas de golpe.

## Castillo en ruinas

El castillo de Saber: un gran salón sin techo, con una torre en cada esquina y el **Santo Grial** sobre una tarima, frente al rosetón. Aparece en llanuras, praderas, arboledas de cerezos y bosques comunes y de abedules, sobre terreno llano. `/locate structure arcane_grimoires:ruined_castle` indica el más cercano. Solo se genera en zonas del mundo que todavía no se exploraron.

- **El duelo.** Con Acero Fantasmal activo a nivel 100, el clic derecho en el Grial llama a Saber, que aparece en el círculo del centro del salón. El Grial se apaga mientras dura el duelo y vuelve a encenderse cuando termina. No se puede romper. Reemplaza a la mesa de herrería.
- **Las columnas.** Todas miden al menos tres bloques, así que cubren del rayo de Excalibur. Cada una aguanta un rayo: después se derrumba y no vuelve.
- **Las torres.** Dos siguen en pie, con una escalera hasta arriba y un cofre cada una.

### La pelea con Saber

Llega arrodillada en una columna de luz, con una escena corta que se salta con Shift. Tiene tres fases:

1. **Aire Invisible.** El viento esconde la espada, así que hay que leerle el cuerpo. Usa un combo de tres cortes y una estocada con avance, y a veces para el golpe o salta hacia atrás.
2. **Martillo del Rey del Viento (60 % de vida).** Suelta el viento en una ráfaga recta que empuja, y la espada queda a la vista. Desde ahí es más rápida y encadena ataques. A quien se trepa lo baja con la misma ráfaga.
3. **Avalon y Excalibur (30 % de vida).** La vaina se abre en placas que la cubren de frente durante 25 segundos. Cuatro golpes por la espalda la rompen y dejan a Saber de rodillas, donde recibe un 50 % más de daño. Después junta la luz en Excalibur: hay que cubrirse detrás de una columna o salir de la línea antes de que baje la espada.

La primera Excalibur también tiene escena, que devuelve el control con tiempo para cubrirse. La vida y el daño de Saber son los de antes del rework.

### Excalibur en tus manos

Es la misma luz que usa Saber. Mantené **clic derecho** para levantar la espada con las dos manos: el lugar se oscurece, el suelo se vuelve dorado y la hoja crece hasta el cielo. A los 2 segundos está completa y la podés sostener cuanto quieras. Al soltar, la espada baja y el rayo sale hacia donde mirás, arranca el suelo y levanta un pilar donde pega.

**Rompe bloques**: deja un surco de 2 bloques con los bordes escalonados y atraviesa hasta 6 bloques de pared, con lo que haya detrás. Lo que rompe queda roto y no suelta ítems. Lo que se queda sin pie se derrumba: un pilar se quiebra y cae en tambores, y un tronco también. Una pared con un agujero se sostiene de los costados. El suelo del castillo de Saber, con sus alfombras y la tarima del Grial, no se rompe nunca, así se puede volver a pelear ahí. No toca bloques con contenido (cofres, estandartes), los que están al lado de un líquido, ni la obsidiana y lo que sea igual de duro o más. El rayo de Saber también abre el surco, pero las paredes lo frenan: te cubren esa vez y se rompen cuando se apaga. Con `mobGriefing` en falso, el de ella no rompe nada.

Quien la usa lo ve como una cinemática: las manos, el perfil y después su propia espalda, con una mira dorada para apuntar con el mouse. Al soltar se ven el tajo, el rayo desde arriba y el pilar, y la cámara vuelve a los ojos en menos de 2 segundos. **Shift** la salta. Los demás jugadores ven todo desde su propia cámara. El daño (de 12 a 32, según la carga), el alcance de 28 bloques y la recarga de 120 segundos no cambiaron.

La forma del castillo está en `worldgen/CastleShape.java`, el Grial en `boss/HolyGrailBlock.java` y el duelo en `boss/SaberChallenge.java`. La pelea está en `boss/SaberBossEntity.java`, lo que rompe Excalibur en `magic/ExcaliburScar.java`, lo que se derrumba en `magic/PillarFall.java`, y las escenas en `client/SaberCinematic.java`. Los movimientos de Saber y de la vaina están hechos en Blender: `blender/saber_clips.py` tiene las poses y los momentos de cada golpe, que el juego lee del mismo archivo que la animación. `scripts/grail_assets.py` genera el modelo y las texturas del Grial.

## Taller del gnomo

Una casita con techo de cobre y chimenea humeante que aparece en bosques, taigas y arboledas de cerezos. Ahí vive el gnomo ingeniero. `/locate structure arcane_grimoires:gnome_workshop` la encuentra. Clic derecho sobre el gnomo abre los intercambios:

| Pide | Entrega | Existencias |
| --- | --- | --- |
| 2 aceros | 4 granadas de engranajes | 8 |
| 10 aceros + 1 piedra media | Garfio de vapor | 1 |
| 12 aceros + 6 escamas de Wyvern | Torreta de bolsillo | 1 |
| 8 aceros + 1 piedra alta | Condensador de maná | 1 |
| 3 piedras medias | 1 piedra alta | 2 |

Pide las escamas del color que más lleve el jugador. Repone todo 24 000 ticks después de la primera venta. Los precios están en `workshop/GnomeTrades.java`, la casa en `worldgen/GnomeWorkshopShape.java` y los modelos e íconos salen de `scripts/workshop_assets.py`.

## Anillos y amuletos

Cada portador puede llevar **dos anillos distintos y un amuleto**. Se ponen con clic derecho o en el panel a la izquierda del Almacén Dimensional (mantener **G**), que también sirve para sacarlos. Se conservan al morir. El Códice muestra el coste y la recarga con lo que se lleva puesto.

| Objeto | Efecto | Cómo se consigue |
| --- | --- | --- |
| Anillo del Manantial | El maná se regenera un 25 % más rápido | Mesa de trabajo: piedra mágica, 3 lingotes de oro y esencia de maná |
| Anillo de Presteza | Las técnicas recargan un 12 % antes | Igual, con un reloj en el centro |
| Anillo de Mesura | Las técnicas cuestan un 10 % menos | Igual, con un bloque de lapislázuli en el centro |
| Anillo del Segador | Cada enemigo derrotado devuelve 8 MP | Campeón del Coliseo (20 %) y magos corruptos (5 %) |
| Anillo de Resonancia | Los combos hacen un 50 % más de daño y los elementos duran 4 s más | Cofres del Coliseo (15 %) y de los campamentos goblin (5 %) |
| Amuleto de la Reserva | +40 de maná máximo | Coloso o yeti astado (20 %) |
| Amuleto del Ímpetu | Las técnicas hacen un 20 % más de daño y cuestan un 15 % más | Coloso |
| Amuleto de la Égida | Absorbe un 25 % del daño recibido, a 2 MP por punto | Coloso |

El Coloso suelta siempre uno de los tres amuletos al azar. Ninguna técnica pasa de 100 MP por culpa del Ímpetu. Sincronía y las burbujas de oxígeno tienen recarga fija, así que Presteza no las cambia. Los números están en `charm/Charm.java`. `scripts/charm_assets.py` dibuja los íconos y escribe las recetas.

## Páginas selladas: formas prohibidas

Una **Página sellada** reescribe una técnica del grimorio activo. Solo se abre con el portador en nivel 100, con clic derecho. Hay una por grimorio y no se pierde al morir ni al volver a sortear.

Al abrirla empieza una prueba: derrotar enemigos con esa técnica. Cuentan los monstruos, no los animales ni los jugadores, y un jefe vale por cinco. Leer otra página durante la prueba suma diez. Al terminarla, el Códice (**K**) muestra un botón para alternar entre la forma original y la prohibida. La forma prohibida gasta el mismo maná y la misma recarga, y además cobra vida (2 puntos son un corazón). El precio nunca mata: si no alcanza la vida, la técnica no sale.

| Grimorio | Técnica | Forma prohibida | Enemigos | Vida |
| --- | --- | --- | ---: | ---: |
| Llama Ceniza | Chispa Incendiaria | **Chispa Voraz:** cada chispa estalla a su alrededor | 40 | 2 |
| Vendaval Cortante | Filo de Aire | **Filo de Ida y Vuelta:** atraviesa a todos y vuelve más fuerte | 40 | 2 |
| Roca Primordial | Martillo de Montaña | **Martillo del Derrumbe:** dos temblores más, cada uno más ancho, para quien siga en el suelo | 20 | 6 |
| Mareas Abisales | Ráfaga Abisal | **Torrente Abisal:** ocho chorros seguidos | 40 | 2 |
| Relámpago Carmesí | Juicio Celestial | **Sentencia Múltiple:** hasta cinco rayos más sobre los enemigos cercanos | 20 | 6 |
| Bosque Espinado | Dardos de Espina | **Semilla Voraz:** la semilla brota un segundo después, envenena y te cura | 40 | 2 |
| Invierno Eterno | Estaca Glacial | **Estaca Astillada:** al clavarse se parte en seis astillas | 40 | 2 |
| Acero Fantasmal | Guillotina Espectral | **Guillotina Insaciable:** remata a quien tenga 30 % de vida o menos y busca hasta cuatro víctimas más. No remata jefes ni jugadores | 25 | 4 |
| Eclipse Sombrío | Dimensión Cortante | **Herida Abierta:** el corte queda abierto 5 segundos, arrastra y lastima | 20 | 6 |
| Vacío Estelar | Destierro Breve | **Destierro Colectivo:** se lleva hasta ocho enemigos juntos | 25 | 4 |
| Reloj Eterno | Rayo de Envejecimiento | **Siglos Robados:** alcanza a siete más y cada uno adelanta 1 segundo tus recargas | 40 | 2 |
| Gravedad Soberana | Puño Soberano | **Planeta Moribundo:** donde pega queda un núcleo que atrae a todos y estalla | 20 | 6 |

La sueltan el Coloso (siempre), el yeti astado (25 %), el Campeón del Coliseo (15 %), el mímico de grimorio (5 %) y los magos corruptos (2 %). Los dos últimos, solo si los derrota un jugador.

La técnica de cada página, los enemigos que pide y la vida que cobra están en `page/ForbiddenPage.java`. Lo que hace cada forma está en `magic/ForbiddenForms.java`. `scripts/page_assets.py` dibuja el ícono.

## Duelos de grimorio

Cada grimorio guarda a un guardián. Con el portador en nivel 100, agachate y usá su altar con la mano principal vacía: el guardián del grimorio activo aparece enfrente. Es un duelo de a uno: solo pelea con quien lo llamó y solo esa persona puede lastimarlo. A Saber, la rival de Acero Fantasmal, se la llama en su [castillo en ruinas](#castillo-en-ruinas).

| Grimorio | Altar | Guardián | Cómo se le gana | Reliquia (clic derecho) |
| --- | --- | --- | --- | --- |
| Llama Ceniza | Fogata | **Ignar** | Al 25 % de vida se rehace: hay que romperle la coraza antes | **Rescoldo:** tres caminos de fuego |
| Vendaval Cortante | Campana | **Céfira** | Desvía los proyectiles, así que hay que ir cuerpo a cuerpo | **Filo de Céfira:** embestida que corta |
| Roca Primordial | Cortapiedras | **Tectus** | Recibe la mitad del daño, salvo cuando el martillo se le clava en el suelo | **Puño de Tectus:** golpe y onda |
| Mareas Abisales | Caldero con agua | **Nerea** | Se encierra en una burbuja que la cura si no se rompe | **Tridente de Nerea:** tres corrientes y absorción |
| Relámpago Carmesí | Pararrayos | **Volkar** | Un golpe cuerpo a cuerpo mientras alza la lanza lo deja aturdido | **Sentencia:** rayos sobre cinco enemigos |
| Bosque Espinado | Compostera | **Sylvara** | Planta tres semillas que la curan: hay que pisarlas | **Vara de Sylvara:** raíces que curan |
| Invierno Eterno | Hielo azul | **Hiela** | Su tormenta alcanza todo menos el lugar a su lado, donde además es vulnerable | **Aguja del Invierno:** anillo de hielo |
| Eclipse Sombrío | Sensor de luz solar | **Umbra** | Se divide en cuatro: la verdadera lleva la guadaña en la mano derecha | **Guadaña de Umbra:** aparece detrás y corta |
| Vacío Estelar | Cofre de ender | **Astrael** | Al tocarlo de cerca se va y deja una estrella que estalla | **Cetro de Astrael:** agujero que arrastra y estalla |
| Reloj Eterno | Repetidor | **Eón** | Al 35 % de vida retrocede el tiempo, salvo que se rompa el cristal | **Manecilla de Eón:** agujas giratorias y prisa |
| Gravedad Soberana | Yunque | **Magna** | Tres lunas detienen un golpe cada una; sin ellas queda aturdida | **Maza de Magna:** levanta y estrella |

Los ataques con zona se avisan en el suelo: el dibujo se llena y golpea cuando el relleno llega al borde. Las ondas se saltan. Por debajo de la mitad de la vida, cada guardián suma un ataque nuevo y descansa menos. Hay un tope al daño de cada golpe, para que ninguna técnica termine el duelo sola. Las estrellas sobre la cabeza indican que recibe un 50 % más de daño.

Si el retador muere o se aleja más de 48 bloques durante 15 segundos, el guardián se va y no hay premio. Suelta su reliquia en cada victoria. Las reliquias no gastan maná: solo tienen recarga, de 25 a 60 segundos. El Códice (**K**) muestra a nivel 100 el altar que corresponde y si el duelo ya se ganó.

La vida, la velocidad, el altar y la reliquia de cada guardián están en `duel/Guardian.java`. Sus ataques están en `duel/GuardianMoves.java` y su truco en `duel/GuardianEntity.java`. `scripts/guardian_assets.py` genera los modelos, las texturas, las animaciones y las reliquias.

## Heraldo de la Ruptura

Es el jefe final del mod y el que deja la página prohibida de Vacío Estelar, con la receta del **Corazón de la Ruptura**. Se lo llama con el **Cuerno de la Ruptura** (`arcane_grimoires:rupture_horn`), que se arma en la mesa de trabajo:

| | | |
| --- | --- | --- |
| Obsidiana llorosa | Ojo de ender | Obsidiana llorosa |
| Reliquia de un duelo o Excalibur | Cuerno rúnico del yeti | Red del Gladiador, del campeón del coliseo |
| Obsidiana llorosa | Piedra mágica de nivel alto | Obsidiana llorosa |

El clic derecho junto al portal de un Santuario de la Ruptura lo despierta y gasta el cuerno. En cualquier otro lugar indica dónde está el santuario más cercano y no se gasta. El Heraldo espera al final de esa [dungeon](#dungeons-de-los-jefes): si nadie queda en pie, la pelea vuelve a empezar y el portal sigue abierto.

Pelea contra todos los que estén en su círculo, de 24 bloques de radio, y solo se lo puede lastimar desde adentro. Tiene 900 de vida, atraviesa las paredes y no rompe bloques. Cada compañero de más reduce el daño que recibe, cada golpe tiene un tope y los aturdimientos lo retienen poco tiempo.

| Fase | Ataque | Qué hacer |
| --- | --- | --- |
| 1 | **Tajo:** dos barridos con la guja y un corte hacia adelante | Alejarse y salir de la línea |
| 1 | **Horizonte:** un corte largo en línea que se vuelve a abrir más ancho | Salir de la línea y no volver enseguida |
| 1 | **Grietas:** cortes cruzados bajo cada jugador y una onda | Moverse y saltar la onda |
| 1 | **Caída:** salta y golpea donde estaba su objetivo | Salir del círculo marcado |
| 1 | **Umbral:** aparece detrás y corta | Seguir caminando |
| 1 | **Proclama:** copia la magia del grimorio activo de cada jugador | Depende de cada grimorio |
| 2 | **Mitades:** parte el círculo y golpea una mitad y después la otra | Cruzar la línea a tiempo |
| 2 | **Puertas:** siete grietas que disparan proyectiles | No quedarse quieto |
| 3 | **Borde:** golpea todo el borde y después el centro | Entrar y volver a salir |
| 3 | **Costura:** dos cortes que giran desde el centro | Saltarlos o girar con ellos |

Al llegar a dos tercios y a un tercio de la vida abre entre tres y cinco grietas, según cuántos jugadores haya, y nada lo lastima. Hay 14 segundos para pararse un momento sobre cada una. Si se cierran todas, queda aturdido y recibe un 50 % más de daño. Por cada una que quede abierta, golpea a todos y se cura un 4 %.

Al vencerlo suelta siempre la página prohibida de Vacío Estelar, la **Guja de la Ruptura** (`arcane_grimoires:relic_heraldo`), 2 páginas selladas, de 3 a 5 piedras mágicas de nivel alto, de 6 a 10 esencias de maná y de 6 a 10 de afinidad. Nada de eso se quema ni desaparece. El clic derecho de la guja abre un corte de 18 bloques que se repite, sin gastar maná y con 40 segundos de recarga.

La pelea está en `duel/HeraldEntity.java`, los ataques en `duel/HeraldMoves.java` y el cuerno y la guja en `duel/HeraldCall.java`. `scripts/herald_assets.py` genera el modelo, las texturas y las animaciones.

## Escriba corrupta

Es un jefe del mundo normal, todavía en desarrollo. Sus cuatro fases ya se pueden pelear. No aparece sola ni suelta nada. Se la llama con `/grimorios escriba` o con su huevo generador.

Usa los doce grimorios y eso la corrompió. Tiene cuatro fases de tres grimorios cada una, de los comunes a los legendarios, y solo lleva alrededor los de la fase en la que está. Cuando usa uno, ese libro sale de la rueda y se abre a su lado.

| Fase | Grimorio | Ataque | Qué hacer |
| --- | --- | --- | --- |
| 1 | Llama Ceniza | **Llamarada:** una línea de fuego al frente y después dos en diagonal | Salir al costado y volver al medio |
| 1 | Llama Ceniza | **Ascuas:** tres brasas caen sobre cada jugador y la última deja fuego | No quedarse quieto |
| 1 | Vendaval Cortante | **Medialunas:** un giro que empuja y tandas de una, dos y tres cuchillas de viento | Alejarse y pasar entre las cuchillas |
| 1 | Vendaval Cortante | **Ráfaga:** atraviesa a su objetivo en línea recta | Salir de la línea |
| 1 | Roca Primordial | **Pilares:** golpea el piso, abre dos filas de pilares y manda una onda | Ponerse entre las filas y saltar la onda |
| 1 | Roca Primordial | **Cerco:** un anillo de piedra y después el centro | Quedarse adentro y salir enseguida |
| 2 | Mareas Abisales | **Marejada:** una pared de agua con un solo hueco, y otra con el hueco corrido | Meterse en el hueco y pasar al de al lado |
| 2 | Mareas Abisales | **Remolino:** arrastra hacia el centro y revienta | Correr hacia afuera enseguida |
| 2 | Relámpago Carmesí | **Tormenta:** rayos cruzados sobre cada jugador, tres veces y cada vez con más líneas | Pararse entre dos rayos |
| 2 | Relámpago Carmesí | **Relámpago:** atraviesa a su objetivo tres veces seguidas | Salir de la línea cada vez |
| 2 | Bosque Espinado | **Zarzal:** cinco zarzas revientan el piso y se quedan unos segundos dando latigazos | Salir y no volver a pisarlas |
| 2 | Bosque Espinado | **Espinas:** le crecen alrededor de la mano y salen en tres abanicos de cinco, seis y siete | Pasar entre las espinas |
| 3 | Invierno Eterno | **Glaciares:** filas de hielo que se abren como un abanico, de un lado al otro, y al final se cierran a su alrededor | Cruzar hacia el lado que ya pasó y alejarse de ella |
| 3 | Invierno Eterno | **Ventisca:** se congela todo menos el ojo de la tormenta, dos veces y en lugares distintos | Correr al ojo |
| 3 | Acero Fantasmal | **Tajos:** dos cortes con una espada escondida en el viento, cada uno con un paso, y un golpe que manda ese viento al frente | Ponerse del lado libre y salir de la línea |
| 3 | Acero Fantasmal | **Hojas:** filas de espadas que caen una sí y una no, después las otras, y una espada enorme sobre cada jugador | Pararse en la fila libre y cambiar |
| 3 | Eclipse Sombrío | **Acecho:** se hunde en el piso y cuatro sombras atraviesan a cada jugador; la última es ella | Salir de la línea cada vez |
| 3 | Eclipse Sombrío | **Eclipse:** un sol negro proyecta cuatro sombras que giran alrededor de ella, frenan y vuelven | Girar con las sombras o saltarlas |
| 4 | Vacío Estelar | **Portales:** cinco portales alrededor de cada jugador; un rayo va de uno a otro hasta dibujar una estrella y después todos disparan al centro | Quedarse en el medio de la estrella y salir apenas se termina |
| 4 | Vacío Estelar | **Nova:** caen tres rocas del cielo y una estrella crece sobre ella hasta estallar en 24 bloques a la redonda | Esconderse detrás de una roca, sobre la franja de sombra |
| 4 | Reloj Eterno | **Horas:** un reloj en el piso con seis porciones que caen una tras otra; cuando da toda la vuelta, el tiempo retrocede | Ir a la porción que ya cayó y volver por el mismo camino |
| 4 | Reloj Eterno | **Huellas:** anota dónde estuvo cada jugador y después esos lugares revientan, del último al primero | Moverse siempre y no volver sobre los pasos |
| 4 | Gravedad Soberana | **Órbitas:** nueve lunas se alejan girando, cuatro para un lado y cinco para el otro | Pasar entre las lunas mirando el camino que les queda |
| 4 | Gravedad Soberana | **Planeta:** atrae hacia un punto, deja caer un planeta ahí y el golpe vuelve en tres ondas | Salir de la sombra del planeta y saltar las tres ondas |

En cada vuelta usa una vez cada grimorio, en un orden distinto. Después de dos vueltas la corrupción la frena y cae de rodillas: en la primera fase queda vulnerable unos 3 segundos y recibe un 50 % más de daño; en la segunda, menos de un segundo y medio y un 25 %. En la tercera y en la cuarta ya nada la frena: no tiene momentos de vulnerabilidad. Tiene 300 de vida por fase y un solo golpe no le saca más del 15 %. Al terminar una fase nada la lastima: los tres grimorios vuelven a ella, avisa un golpe a su alrededor y salen los tres siguientes, con más corrupción en el cuerpo. Si no queda nadie peleando, se cura y vuelve a empezar desde la primera fase.

Cada fase tiene dos pruebas: la primera empieza cuando le quedan dos tercios de la vida de esa fase y la segunda, cuando le queda un tercio. Ahí deja de atacar y, hasta que la prueba termina, los golpes no le hacen nada:

| Fase | Prueba | Cómo se gana | Si se gana | Si se pierde |
| --- | --- | --- | --- | --- |
| 1 | **Grimorios sueltos:** los tres libros la dejan, la protegen con un escudo y atacan por su cuenta | Romper los tres (36 de vida cada uno) antes de 22 segundos; el aro que los rodea muestra cuánto les queda | Cae de rodillas | Los tres vuelven y atacan a la vez |
| 1 | **Choque de rayos:** junta fuego, viento y roca en un solo rayo y el tuyo lo frena a mitad de camino | Las teclas del 1 al 4: cada una correcta empuja su rayo, las cuatro seguidas lo empujan más, y cada error lo acerca a vos. Ella también empuja todo el tiempo | Le vuelve encima: pierde 44 de vida y cae de rodillas | El rayo llega a cada jugador y lo tira para atrás |
| 2 | **El sello:** escribe un sello de tres anillos detrás de ella | Cada anillo pide tres teclas del 1 al 4 a cada jugador; hay que tachar al menos dos. Al que falla lo golpea ese grimorio | El sello le revienta encima: pierde 36 de vida y cae de rodillas | Caen juntos los anillos que quedaron sin tachar |
| 2 | **Ahogo:** te levanta en una esfera de agua atada con espinas y junta un rayo arriba | Son tres ataduras y hay cuatro tandas de teclas. Las cuatro bien cortan una; con tres bien queda a medio cortar | Salís y el rayo le cae a ella: pierde 42 de vida y cae de rodillas | El rayo cae sobre los que siguen adentro |
| 3 | **Imágenes:** se hace de noche y hay cuatro Escribas alrededor, que cambian de lugar | Golpear a la verdadera, la única que lleva los tres grimorios. Las falsas revientan en hielo al tocarlas | Pierde 24 de vida además del golpe, sin momento de vulnerabilidad | Las cuatro atacan a la vez a los 20 segundos |
| 3 | **Emboscada:** apaga la luz, desaparece y embiste hasta seis veces desde donde nadie la está mirando; desde la tercera viene también una sombra sin espada | Encontrarla por el brillo de los ojos y estar mirándola cuando llega: el sello frena la espada y empieza el forcejeo. Las cuatro teclas bien le rompen la guardia; con tres, los dos se separan y no cuenta. Hay que rompérsela tres veces | Pierde 48 de vida, sin momento de vulnerabilidad | Corta en todas las direcciones |
| 4 | **El instante:** para el tiempo con estrellas, lunas y un planeta a punto de caerte encima | Cada tanda de cuatro teclas deshace una de las tres cosas; hay que deshacer al menos dos antes de que el tiempo vuelva | Le cae encima lo que deshiciste: pierde 50 de vida, sin momento de vulnerabilidad | Te cae encima lo que quedó |
| 4 | **Medianoche:** sube al centro de un reloj gigante con los doce grimorios en las horas; da doce campanadas, cada vez más seguidas, y en cada una la aguja elige un grimorio | Que alguien esté parado sobre el grimorio elegido cuando suena la campana: eso lo cierra. Hay que cerrar al menos 8 de los 12; cada uno que queda abierto ataca en el momento | Pierde 40 de vida, sin momento de vulnerabilidad | Todos los que quedaron abiertos disparan a la vez a través del reloj |

El choque de rayos, el ahogo, la emboscada y el instante usan el mismo minijuego que las habilidades de nivel 100 y una cámara propia. Mientras ella te tiene agarrado no podés moverte ni lanzar técnicas, y solo ella te puede lastimar. Con varios jugadores, cada uno tiene sus teclas.

Ningún golpe se saltea una prueba. Después de la primera, cuando un grimorio termina su ataque, el que había usado antes responde solo con uno chico.

La pelea está en `duel/ScribeEntity.java`, las pruebas en `duel/ScribeTrial.java`, `duel/ScribeClash.java` (lo común a las que usan el minijuego) y `duel/ScribeFeats.java` (los libros, las imágenes y lo que agarra a cada jugador son `duel/ScribeEchoEntity.java`), los ataques y las fases en `duel/ScribeMoves.java`, los efectos propios en `client/vfx/ScribeStrokes.java`, los choques y su cámara en `client/vfx/ScribeClashView.java` y los grimorios que la rodean en `client/vfx/ScribeBooks.java`. `scripts/scribe_assets.py` genera el modelo y una textura por fase, cada vez más corrupta, a partir de `scripts/scribe_skin.png`; `blender/scribe.py`, las animaciones, y `blender/choques.py`, las del jugador en los choques. Las zarzas y las espinas son modelos aparte: `scripts/briar_assets.py` hace los modelos y la textura, y `blender/briar.py`, sus animaciones. Los ataques de Acero Fantasmal, que no tiene guardián, toman el viento y los cortes de Saber (`DuelCue.STEEL`), pero no Excalibur.

## Logros

La pestaña **Arcane Grimoires** de la pantalla de progresos (**L**) aparece al vincular el primer grimorio. Son 27, y cada uno explica dónde está lo que pide. El tronco lleva de un jefe al siguiente:

1. **Arcane Grimoires:** vincular un grimorio.
2. **Silencio en el campamento:** derrotar a un chamán goblin.
3. **El favorito del público:** derrotar al Campeón del Coliseo.
4. **Más dura será la caída:** derrotar al Coloso.
5. **Lo que duerme bajo la nieve:** derrotar al yeti astado.
6. **El último capítulo:** llegar al nivel 100.
7. **Frente al guardián:** ganar un duelo de grimorio.
8. **Algo responde al otro lado:** armar el Cuerno de la Ruptura.
9. **El fin de la Ruptura:** derrotar al Heraldo.

Las ramas premian los niveles 10 y 50, los combos, los anillos y amuletos, las páginas selladas, los doce duelos, las bestias de los grimorios, el mímico, el acero, el gnomo y los Wyverns. Dos están ocultos hasta conseguirlos: portar dos grimorios y aprender Realidad Partida. El orden es una guía: ningún logro bloquea al siguiente. Los más difíciles dan de 50 a 500 puntos de experiencia de Minecraft.

El Campeón, el Coloso, el yeti, el Heraldo y las bestias cuentan para quien da el último golpe y para los jugadores vivos a menos de 48 bloques. En mundos ya empezados se reconocen solos el grimorio, el nivel, los duelos, las páginas y las joyas puestas. Los jefes derrotados antes de la 0.3.47 no quedaron anotados y hay que volver a vencerlos.

El árbol está en `data/arcane_grimoires/advancement` y sus textos en `lang`. Además de las condiciones de Minecraft usa dos propias, en `advancement/`: `bearer` mira el progreso del portador y `deed` avisa de un hecho puntual. Para probar, `/advancement grant @s only arcane_grimoires:yeti` da uno y `/advancement revoke @s from arcane_grimoires:root` los quita todos; los que dependen del progreso vuelven al segundo.

## Estructura

```text
src/main/java/com/arcanegrimoires/
  book/      AbstractGrimoire, las 12 clases, rarezas y sorteo
  data/      estado persistente y progreso del portador
  net/       intenciones del cliente y estado validado por el servidor
  ritual/    invocación, entidad temporal y etapas del ritual
  magic/     impactos, proyectiles, efectos temporales y técnicas
  page/      páginas selladas, su prueba y su guardado
  secret/    páginas prohibidas de los jefes, reliquias y novenas técnicas
  advancement/ condiciones propias de los logros
  dungeon/   dungeons de los jefes: generador, portales, peleas y botín
  duel/      guardianes de los grimorios, el Heraldo de la Ruptura, las diez bestias, la Escriba corrupta, sus ataques y sus reliquias
  client/    bienvenida, códice, acciones, HUD y renderizador del ritual
  client/vfx/ poses, libro flotante, geometría y efectos de cámara
  mixin/     guardado del jugador, bloqueo de movimiento y daño
src/main/resources/
  assets/    texturas del ritual y del grimorio, nombres de controles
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
- `/grimorios pagina dominar` abre y domina la página del grimorio activo, sin objeto ni prueba. `/grimorios pagina olvidar` la borra.
- `/grimorios novena aprender` enseña la novena técnica del grimorio activo, sin jefe ni reliquia. `/grimorios novena olvidar` la borra junto con su receta.
- `/grimorios duelo` llama al guardián del grimorio activo sin altar ni nivel. `/grimorios duelo ash_flame` llama al de otro. Solo pelean en supervivencia o aventura.
- `/grimorios mago acero` hace aparecer a ese mago corrupto delante de vos. Los nombres son `abisal`, `ceniza`, `roca`, `rayo`, `vendaval`, `espinas`, `escarcha`, `sombra` y `acero`, y **Tab** los muestra. `/grimorios mago todos` hace aparecer a los nueve a tu alrededor. En dificultad pacífica no aparecen.
- `/grimorios heraldo` llama al Heraldo de la Ruptura sin cuerno. `/grimorios heraldo mitades` le hace usar ese ataque al que esté cerca, si está peleando; **Tab** muestra los diez nombres.
- `/grimorios escriba` llama a la Escriba corrupta delante de vos. `/grimorios escriba pilares` le hace usar ese ataque, también si estás en creativo, y `/grimorios escriba fase2`, `fase3` o `fase4` la lleva a esa fase. `sueltos`, `choque`, `sello`, `ahogo`, `espejos`, `emboscada`, `instante` y `medianoche` empiezan cada prueba; **Tab** muestra los nombres.
- `/grimorios bestia salamander` llama a esa bestia delante de vos. `/grimorios bestia salamander aliento` le hace usar ese ataque a la que esté cerca, si está peleando; **Tab** muestra los nombres.
- `/grimorios enfriamientos omitir` quita las recargas para probar técnicas sin esperar. `restaurar` las devuelve, `reiniciar` las pone en cero una vez y `estado` muestra cómo están. Todos aceptan jugadores al final.

El sorteo y la vinculación elegida conservan tu nivel, experiencia y maná. Las recargas de un grimorio que vuelva a salir siguen asociadas a ese tomo. El cliente de desarrollo de IntelliJ ofrece además estos comandos de prueba.

- `/grimorios-prueba reiniciar` borra la vinculación del jugador que lo ejecuta dentro del mundo de prueba.
- `/grimorios-prueba vincular ash_flame` fuerza el ritual de Llama Ceniza.
- `/grimorios-prueba vincular cutting_gale primordial_stone` fuerza el ritual doble.
- `/grimorios-prueba lanzar 4` prueba la cuarta técnica activa con las mismas comprobaciones de nivel, maná y enfriamiento que el botón del menú.

Los comandos `grimorios-prueba` solo se registran en el entorno de desarrollo.

## Explosión de la Supernova

Desde la 0.3.31, el hongo y el polvo de la Supernova de Ceniza son una simulación de fuego y humo hecha en Blender 5.3 y pasada a dos texturas animadas (`textures/effect/supernova_smoke.png` y `supernova_fire.png`). Para rehacerla, ejecutá con Blender `scripts/supernova_sim.py` (simula y renderiza `hero` y `burst`), `scripts/supernova_atlas.py` (arma las grillas) y `scripts/supernova_merge.py` (deja las texturas finales). `NovaFlipbook` las reproduce en el juego. Desde la 0.3.32, con un paquete de shaders de Iris activo el humo se dibuja más oscuro y el destello sin halos, porque el paquete ya suma su propio brillo.

## Fin del Espacio: agujero negro y Big Bang

Desde la 0.3.34, el agujero negro de la técnica de nivel 100 de Vacío Estelar es un shader de Veil (`pinwheel/post/big_bang.json` y `pinwheel/shaders/program/big_bang/screen.fsh`) que sigue cada rayo de luz alrededor del agujero: por eso el paisaje se curva y el disco se ve también por arriba y por abajo. `BangShaders` le pasa el centro, el tamaño y el momento. La explosión es una simulación sin gravedad hecha en Blender 5.3 y guardada en `textures/effect/big_bang.png`; `BangFlipbook` la reproduce con otro giro en cada lanzamiento. La pose es `player_animations/big_bang.json`. El daño, los tiempos y la música no cambiaron.

Para rehacer la explosión, ejecutá con Blender `scripts/bigbang_sim.py` (la textura actual usa resolución 184, 1024 píxeles y 40 muestras) y después `scripts/bigbang_atlas.py` con 8 columnas y celdas de 512. Los cuadros usados son del 1 al 20 y después los pares del 22 al 60.

Con un paquete de shaders de Iris activo no corre el shader de Veil: el agujero se dibuja con la geometría anterior y la explosión de Blender se mantiene, con menos brillo.

## Sonidos grabados

Desde la 0.3.37, la Supernova de Ceniza, el Fin del Espacio y el Coliseo usan grabaciones de Freesound y Kenney con licencia CC0. Autores y enlaces: `assets/arcane_grimoires/sounds/credits.txt`. Los eventos se registran en `ArcaneSounds` y los archivos se rehacen con `scripts/sounds.ps1`, que necesita ffmpeg y los originales. La carga de la Supernova se corta si se suelta antes de tiempo. La música del agujero negro no cambió.

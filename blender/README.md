# Animaciones hechas en Blender

Acá están las fuentes de las animaciones que el mod lee de `src/main/resources/assets/arcane_grimoires/`:

| Carpeta | Técnica | Se arma con |
| --- | --- | --- |
| `weight/` | Pulso de Peso: cómo cae cada cuerpo | `construir.py` |
| `flight/` | Vuelo Gravitacional: el jugador sobre los dos bloques | `vuelo.py` |
| `orbit/` | Órbita Defensiva: el jugador arranca seis bloques, los lanza y se cubre | `orbita.py` |
| `inversion/` | Inversión de Gravedad: el jugador levanta el suelo con el enemigo encima y lo tira | `inversion.py` |
| `plunge/` | Presión de 100G: cómo cae y se aplasta cada cuerpo, el gesto del jugador y el suelo que se levanta de pared | `presion.py` |
| `singularity/` | Singularidad Personal: el jugador comprime seis bloques en un punto negro y lo deja flotando arriba | `singularidad.py` |
| `planet/` | Puño Soberano: la gravedad se cierra en el puño del jugador como un guantelete invisible, y la cinemática del golpe con su cámara. `guantelete.json` es la forma del guantelete | `planetario.py` |
| `collapse/` | Colapso Gravitacional Supremo: el jugador cierra las palmas y las baja de golpe, con la cámara de toda la cinemática. `valva.json` es la forma de cada mitad de gravedad | `colapso.py` |
| `crush/` | Colapso Gravitacional Supremo: cómo flota y queda aplastado cada cuerpo entre las dos mitades | `colapso.py` con `cuerpos` |
| `animations/ash_mage`, `stone_mage`, `thunder_mage`, `tide_mage`, `gale_mage`, `thorn_mage`, `frost_mage`, `shadow_mage`, `steel_mage` | Los magos corruptos: de ceniza, de roca, del rayo, de Mareas Abisales, del vendaval, de espinas, de escarcha, de sombra y de acero | `mages.py` |
| `shock/` | Sobrecarga Neural: cómo convulsiona cada tipo de cuerpo | `shock.py` |
| `player_animations/crimson_*`, `plasma_storm` | Los gestos de Relámpago Carmesí | `crimson.py` |
| `drown/` | Prisión de Burbuja: cómo flota y se ahoga cada tipo de cuerpo | `drown.py` |
| `player_animations/tide_*` | Los gestos de Mareas Abisales | `tide.py` |
| `eden/`, `textures/entity/fruto.png` y `player_animations/eden_harvest.json` | La Cosecha de Jardín del Edén Perdido: el fruto, la garra de las raíces, la cámara y el gesto | `cosecha.py` |
| `abyss/`, `textures/entity/leviatan.png` y `tabla.png` | Mareas Abisales: el leviatán y la tabla de surf, hechos de cajas como los mobs del juego, y su textura | `abismo.py` |
| `excalibur/` | Excalibur en manos del jugador: la levanta, la sostiene y la baja, con cuánto gira la espada en la mano (`sword`) | `excalibur.py` |
| `excalibur/derrumbe.json` | Cómo se quiebra y cae un pilar cuando el rayo le saca el pie: una simulación de cuerpos rígidos para cada altura, de 1 a 16 bloques | `derrumbe.py` |
| `ninth/` | Las novenas técnicas ocultas: cómo se mueven el ave, el ojo del cielo, las manos, los tentáculos, la lanza, la rosa, la catedral, la espada, las fauces, el reloj y la luna | `novena.py` |
| `player_animations/ninth_*` | Lo que hace el jugador con el cuerpo mientras lanza cada novena técnica | `novena_gestos.py` |
| `saber/` | Saber: la llegada, la guardia, los pasos, los ataques y la derrota, y cómo se abre, se cierra y se rompe Avalon (`vaina*`) | `saber.py` |

`shock.py`, `drown.py`, `crimson.py`, `tide.py`, `abismo.py`, `cosecha.py` y `saber.py` funcionan distinto: las poses y las formas están escritas en el mismo archivo (las de Saber, en `saber_clips.py`). Se cambian ahí y, con `pip install bpy`,
`python blender/shock.py` vuelve a escribir los `.json` directamente en la carpeta del mod. Con `--blend archivo.blend` además guarda la escena para mirarla en Blender (en `abismo.py` y `cosecha.py`, `--blend` lleva una carpeta).
`drown.py` usa los cuerpos de `shock.py`, y `tide.py` el jugador de `crimson.py`.
En Saber, los momentos de `marks` (`corte 1`, `suelta`, `fija`…) son los que usa la pelea: si movés uno, el golpe se mueve con él.

`mages.py` funciona igual: los clips de los magos están en `CLIPS` y duran lo mismo que sus hechizos.

`novena.py` lee de `secret/Secret.java` cuánto dura cada novena técnica y en qué tick pega cada golpe, y deja esos momentos como marcadores `golpe 0`, `golpe 1`… Si cambiás un golpe en Java, volvé a correr el script: `SecretChecks` avisa si no coinciden.
Para retocar una a mano, `python blender/novena.py thornwood --blend carpeta` guarda la escena, y `python blender/novena.py thornwood --from carpeta/thornwood.blend` exporta lo que hayas cambiado en Blender.
Con `--preview carpeta` dibuja unos cuadros para mirarla sin abrir el juego. `novena_gestos.py` usa el jugador de `crimson.py`.

## Retocar una animación

1. Abrí el `.blend` (Blender 5.3 o más nuevo). Un cuadro es un tick: 20 por segundo.
2. Mové los controles: `cuerpo` baja e inclina todo, `cabeza` gira la cabeza, `pie.*` y `mano.*` llevan las patas y los brazos,
   y los que terminan en `.guia` marcan hacia dónde apunta la rodilla o el codo.
   En el vuelo, `bloque.*` mueve cada bloque con su pie y `raiz` inclina todo. En la órbita, `giro` hace dar vueltas a todos los bloques y `bloque.0` a `bloque.5` mueven cada uno.
   En la inversión, `isla` lleva todo el pedazo de suelo, y `centro`, `borde.*`, `bajo.*` y `punta` mueven cada bloque: el juego arma pedazos de cualquier tamaño y a cada bloque del borde le da el movimiento del que está del mismo lado. El zombi de arriba no se exporta.
   En la presión, `losa` abre el pedazo de suelo sobre su bisagra y los demás huesos de la losa mueven cada bloque: el juego repite la columna del medio y estira las filas. En los cuerpos, el piso de la escena es la pared contra la que chocan. Los huesos `m.*` son las partes del modelo del juego.
   En Excalibur, `mano.R` y `mano.L` llevan las dos manos a la empuñadura y `filo` gira la espada en la mano.
   En la singularidad, `nucleo` lleva el punto negro (su escala es el tamaño), `disco` inclina el anillo y `piedra.0` a `piedra.5` mueven cada bloque que se comprime.
   En Puño Soberano, `raiz` lleva el salto, `enemigo` cómo se hunde y sale, y `camara` y `mira` son desde dónde y hacia dónde se ve: con el 0 del teclado numérico mirás por ella. El zombi no se exporta: el juego acerca o aleja el salto, y la cámara, según dónde esté el enemigo y cuánto mida.
   En Colapso Gravitacional Supremo, `valva.R` y `valva.L` acercan las dos mitades, `nucleo` sube y baja a los enemigos, y `grupo` dice cuánto se aprietan. `camara` y `mira` funcionan igual que en Puño Soberano.
3. En la pestaña Scripting, abrí `exportar.py` y dale Run Script. Escribe los `.json` en la carpeta `exportado`, al lado del `.blend`.
4. Copialos a la carpeta del mod. Con el juego abierto alcanza con F3+T para verlos.

Los marcadores de la línea de tiempo son los tramos. En Pulso de Peso son `cae`, `aguanta` (se repite mientras dure el peso) y `se levanta`.
En Vuelo Gravitacional cada tramo va de su marcador al que termina en `fin`: `despega`, `quieto`, `avanza`, `retrocede`, `costado`, `sube`, `baja`,
`tiembla`, `cae`, `aterriza`, `desciende` y `posa`. El juego mezcla los que correspondan según cómo te movés, y los que se repiten tienen que terminar igual que empiezan.
En Órbita Defensiva los tramos son `arranca`, `gira`, `tiembla`, `lanza` y `cubre`. El juego espera que `arranca` dure 28 cuadros.
En Inversión de Gravedad son `levanta` (20 cuadros), `sostiene` (20, se repite), `tira` (24, pega en el 8) y `esquirla`, que es el vuelo de cada proyectil. La altura de `isla` tiene que ser la misma que calcula `RaisedGround.height`.
En Presión de 100G cada cuerpo tiene `vuela` (se repite), y `choca`, `aguanta` y `suelta` para cuando cae de `frente` y de `espalda`. Los que no pueden quedar estirados contra la pared, como los creepers o las arañas, tienen solo los de `frente` y se apoyan con las patas. `aguanta` dura 40 cuadros y termina igual que empieza.
Los del jugador y la losa son `levanta` (14 cuadros), `aguanta` y `baja` para la losa, y `lanza`, `alza` y `hunde` con sus `aprieta` y `suelta` para la mano, según adónde mande a los enemigos.
En Singularidad Personal son `arranca` (28 cuadros: los bloques quedan comprimidos en el 12 y la zona se abre en el 16), `flota` (48, se repite), `tiembla` (12, se repite cuando está por terminar), `hunde` (10, cuando cae un proyectil) y `apaga` (14).
En Puño Soberano son `imbuye` (26 cuadros, las tres piezas del guantelete se cierran en el 7, el 9,5 y el 12), `golpe` y `golpe bajo` (46, pegan en el 22; el segundo es para enemigos petisos) y `clavado` (60, el enemigo desde el golpe hasta que sale). Las marcas `toma 1` a `toma 3` son los cortes de cámara, y `Imbue.java` e `ImbueView.java` tienen los mismos números. El guantelete se modela en `planetario.py`, que al armar el archivo escribe al lado `guantelete.json`; cuándo se cierra cada pieza está también en `ForceView.java`.
En Excalibur son `carga` (40 cuadros, el pie cae en el 29), `sostiene` (12, se repite) y `suelta` (30: la espada está abajo en el 3). `excalibur.py` escribe también el `.json`, porque calcula `filo` cuadro por cuadro para que la espada apunte siempre a donde tiene que apuntar.
En Colapso Gravitacional Supremo hay un solo tramo, `escena` (116 cuadros): las manos se abren en el 12, empiezan a cerrarse en el 26, la gravedad toca al enemigo en el 56, las palmas se juntan en el 78 y el golpe contra el piso es en el 95. `toma 1` a `toma 6` son los cortes de cámara, y `GravityCollapse.java` y `CollapseView.java` tienen los mismos números. Los cuerpos tienen `flota` (se repite), `aprieta` y `preso` (se repite hasta el golpe); cómo quedan contra el piso sale de `plunge/`, así que un mob nuevo necesita las dos.

## Armar todo de cero

```
blender --background --python construir.py -- mobs.json pulso-de-peso.blend [mob ...]
blender pulso-de-peso.blend --background --python exportar.py -- carpeta
blender --background --python vuelo.py -- mobs.json vuelo-gravitacional.blend
blender vuelo-gravitacional.blend --background --python exportar.py -- carpeta
blender --background --python orbita.py -- mobs.json orbita-defensiva.blend
blender orbita-defensiva.blend --background --python exportar.py -- carpeta
blender --background --python inversion.py -- mobs.json inversion-de-gravedad.blend
blender inversion-de-gravedad.blend --background --python exportar.py -- carpeta
blender --background --python presion.py -- mobs.json presion-de-100g.blend
blender presion-de-100g.blend --background --python exportar.py -- carpeta
blender --background --python presion.py -- mobs.json presion-de-100g-cuerpos.blend cuerpos
blender presion-de-100g-cuerpos.blend --background --python exportar.py -- carpeta
blender --background --python singularidad.py -- mobs.json singularidad-personal.blend
blender singularidad-personal.blend --background --python exportar.py -- carpeta
blender --background --python planetario.py -- mobs.json puno-soberano.blend
blender puno-soberano.blend --background --python exportar.py -- carpeta
blender --background --python excalibur.py -- mobs.json excalibur.blend carpeta
blender --background --python colapso.py -- mobs.json colapso-gravitacional.blend
blender colapso-gravitacional.blend --background --python exportar.py -- carpeta
blender --background --python colapso.py -- mobs.json colapso-gravitacional-cuerpos.blend cuerpos
blender colapso-gravitacional-cuerpos.blend --background --python exportar.py -- carpeta
```

`python blender/derrumbe.py derrumbe.json` simula cada altura 20 veces y se queda con la caída que hace el montón más bajo y más cerca del pie. Tarda un minuto. Arriba del archivo se cambian la gravedad, lo que tiembla antes de caer y lo que dura; `python blender/derrumbe.py - hoja 11/4` dibuja unos momentos de una.

`mobs.json` son los modelos del juego (partes, cajas y pose de reposo). No está en el repositorio porque es de Mojang.
Los modelos propios salen de `geo/`. `mobs.py` dice con qué cuerpo cae cada mob y `estructuras.py` tiene las caídas.

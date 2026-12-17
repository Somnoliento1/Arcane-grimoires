# Arcane Grimoires: Chosen by Fate

> *Los grimorios eligen a sus portadores.*

Mod de **Fabric** para **Minecraft 1.21.1** que agrega grimorios elementales. Cada grimorio tiene 8 técnicas que se desbloquean a medida que subís de nivel, y hay un jefe opcional, **Saber**, que entrega la espada **Excalibur**.

Versión actual: **0.3.13**

---

## Requisitos

| Dependencia   | Versión            |
|---------------|--------------------|
| Minecraft     | 1.21.1             |
| Java          | 21 o superior      |
| Fabric Loader | 0.20.1 o superior  |
| Fabric API    | cualquiera         |
| GeckoLib      | 4.8.2 o superior, menor que 5 |

Funciona en cliente y servidor (`environment: *`), así que tiene que estar instalado en ambos lados.

## Instalación

1. Instalá Fabric Loader para Minecraft 1.21.1.
2. Copiá en la carpeta `mods/` estos archivos:
   - `arcane-grimoires-0.3.13.jar`
   - Fabric API
   - GeckoLib para Fabric 1.21.1 (4.8.2 o superior)
3. Iniciá el juego con el perfil de Fabric.

---

## Cómo se juega

### Grimorios y técnicas
Cada grimorio tiene **8 técnicas** que se desbloquean por nivel:

| Técnica | Nivel |
|---------|-------|
| 1 | 1   |
| 2 | 10  |
| 3 | 20  |
| 4 | 35  |
| 5 | 50  |
| 6 | 65  |
| 7 | 80  |
| 8 | 100 |

Un jugador puede llevar más de un grimorio y alternar entre ellos con una tecla.

### Controles
Se configuran en *Opciones → Controles → Arcane Grimoires*:

- **Técnica 1 a 8**: lanzar cada técnica
- **Alternar grimorio**
- **Abrir códice**: muestra la información del grimorio y sus técnicas
- **Invocar / mantener: almacén dimensional**: abre un inventario extra personal
- **Salto entre sombras**

---

## Los grimorios

| ID interno | Elemento | En resumen |
|---|---|---|
| `ash_flame` | Fuego | Proyectiles ígneos, barrera de llamas, lluvia de meteoros, manto de fénix, rayo solar y una Supernova/Cataclismo que deja cráteres. |
| `cutting_gale` | Viento | Cuchillas de viento, doble salto, tornados, reflejo de proyectiles y un huracán final. |
| `primordial_stone` | Tierra | Rocas, púas, jaulas de piedra, gólem aliado, martillo gigante y una grieta volcánica de 30 bloques. |
| `abyssal_tides` | Agua | Chorros a presión, surf (con tabla), burbujas de oxígeno y escudo, prisión de burbujas, cortina de niebla, vórtice y Leviatán. |
| `crimson_lightning` | Rayo | Rayo en cadena, teletransporte, jabalinas eléctricas, parálisis en área y forma de plasma. |
| `thornwood` | Naturaleza | Espinas venenosas, garfio de enredadera, drenaje de vida, transformación en Bestia Espinosa y bosque carnívoro. |
| `eternal_winter` | Hielo | Carámbanos, caminos de hielo, congelación total, tormenta de nieve y lluvia de glaciares. |
| `phantom_steel` | Acero espectral | Espadas espectrales, escudos orbitales, lluvia de espadas y arena de espadas. |
| `shadow_eclipse` | Sombra | Proyectiles de sombra, fusión con la sombra, clon oscuro y oscuridad absoluta en área. |
| `stellar_void` | Espacio | Portales conectados, redirección de ataques, singularidad y fractura espacial. |
| `eternal_clock` | Tiempo | Rebobinado de 5 s, aceleración de recargas, suspensión de daño, cadenas temporales y **Cronostasis**, que congela el tiempo en 35 bloques. |
| `sovereign_gravity` | Gravedad | Aplastamiento, caminar por paredes, bloques orbitales, inversión de gravedad y agujero negro. |

Las descripciones completas de cada técnica, con daño, duración y alcance, están en el **códice** del juego. También se pueden leer en `assets/arcane_grimoires/lang/es_ar.json`.

> Varias técnicas (rayo solar, Supernova, grieta volcánica) **modifican el terreno de forma permanente**: dejan cráteres y magma. Tenelo en cuenta en servidores con construcciones.

---

## Jefe: Saber

- Para desafiarla hay que tener el grimorio **Acero Fantasmal (`phantom_steel`) en nivel 100**.
- Necesita suelo firme y espacio libre frente al jugador.
- Solo se puede tener un duelo activo a la vez.
- **Recompensa: Excalibur.** Se carga manteniendo clic derecho y dispara un haz al soltar. Recarga: 120 s.

También existe un **huevo generador de Saber** para pruebas.

---

## Idiomas

- Español (Argentina), `es_ar`
- Inglés, `en_us`. Las descripciones de las técnicas están en español en ambos archivos.

## Contenido técnico

- Modelos y animaciones con **GeckoLib** (Saber).
- Shader de post-procesado propio para la Cronostasis.
- Tipo de daño propio: `arcane_grimoires:abyssal_pressure`.
- Excalibur está en el tag `minecraft:swords`.

---

## Estado del repositorio

Por ahora este repositorio contiene solo el `.jar` compilado. Para poder colaborar en el desarrollo hace falta subir el proyecto fuente (código Java, `build.gradle`, `gradle.properties`, `src/main/resources`, etc.).

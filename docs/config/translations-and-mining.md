# Farmer's Delight Patch: traducciones y representación

El parche tiene un único archivo de configuración editable:

`config/farmers-delight-patch-translations.json`

No existe configuración por perfil para cambiar la representación de objetos, bloques, entidades o partículas. Esas decisiones son reglas fijas del código para evitar que un jugador reciba un identificador de registro que su cliente no tiene.

## Representación de contenido

El parche elige el transporte por compatibilidad real de registros, no por una lista visual configurable. Un cliente con versiones exactas pero fingerprints parciales y sin pack se mantiene en `VANILLA`; las comprobaciones por categoría aún pueden permitir passthrough nativo cuando la estructura concreta coincide.

| Cliente | Ítems | Bloques | Entidades y partículas |
|---|---|---|---|
| `NATIVE`: versiones y seis fingerprints coinciden | Ítems y componentes nativos | Estados y block entities nativos | Entidad y partículas nativas |
| `POLYMER_PACK`: pack confirmado como cargado en CONFIGURATION | Portadores vanilla con modelos FD | Estados vanilla con modelos baked FD | Proyectil vanilla con modelo FD y sprites FD |
| `VANILLA`: sin perfil nativo completo ni pack cargado | Portadores vanilla sin modelo FD | Estados vanilla sin modelo FD | Proyectil y partículas vanilla |

La compatibilidad se comprueba independientemente para bloques, block entities, ítems/componentes, entidades y partículas. Una incompatibilidad en una categoría no invalida automáticamente las demás. Las versiones de Farmer's Delight y del companion también deben coincidir para habilitar el passthrough nativo.

### Ítems

Los ítems no nativos se serializan como portadores vanilla:

- Un alimento no colocable utiliza un alimento vanilla próximo en nutrición/saturación. Polymer conserva `FOOD`, `CONSUMABLE` y `USE_REMAINDER`, por lo que se mantienen el bloqueo por hambre completa, los efectos de consumo y el recipiente devuelto. Los `BlockItem` se resuelven antes que la comida: por ejemplo, la cebolla sigue siendo el ítem del cultivo y no se convierte en un estofado.
- Un objeto colocable utiliza el `BlockItem` del mismo bloque vanilla que se envía al colocarlo. La inicialización valida esta igualdad para todos los `BlockItem` de FD y falla de forma explícita si algún registro futuro no tiene una equivalencia revisada.
- Herramientas como cuchillos y sartén usan un portador de herramienta vanilla; líquidos y materiales usan equivalentes vanilla sencillos.
- Cada stack análogo lleva `farmersdelight:proxy_item` dentro de `minecraft:custom_data`. Esto distingue el stack representado del stack vanilla real y evita que el cliente los apile visualmente como si fueran el mismo objeto.
- Con el pack, el mismo portador vanilla recibe el modelo de Farmer's Delight. Sin el pack, conserva el modelo vanilla del portador.

Los nombres visibles siguen pudiendo modificarse mediante las reglas de traducción.

### Bloques y minería

Los clientes sin compatibilidad nativa reciben bloques vanilla análogos escogidos en código. Se priorizan propiedades importantes como la forma, la colisión, la interacción o la posibilidad de abrir un contenedor. Por ejemplo, los gabinetes y cestas se representan como barriles; el fogón como ladrillos; la olla de cocción como una cabeza de jugador; la sartén y la tabla de cortar como trampillas; las puertas de valla y los carteles conservan sus familias vanilla correspondientes. Los cultivos usan equivalentes como trigo, amapola, algas, enredaderas o plantas bajas según su tipo.

Cuando el pack está cargado, Polymer reserva estados vanilla y genera variantes de blockstate que apuntan directamente a los modelos baked de Farmer's Delight. El cliente ve un bloque real, no una entidad que imita su geometría. La asignación se limita a familias de forma/culling compatibles y se priorizan durezas vanilla iguales o superiores; cuando el portador reservado no coincide en dureza o etiquetas de herramienta, se usa el progreso de rotura autoritativo del servidor.

El estado usado para el evento de rotura conserva el mismo modelo baked que representa el bloque, para que las partículas procedan de su textura. Los marcadores de grietas personalizados solo aparecen cuando el carrier necesita minería autoritativa; no se añaden entidades virtuales para estados que pueden romperse correctamente con la predicción vanilla.

Las entidades virtuales de FactoryTools se reservan para decoración que no forma parte de la geometría del bloque, como los alimentos visibles encima de la tabla de cortar, la sartén o la estufa. Los clientes con block entities nativos usan sus propios renderizadores, para evitar una segunda representación de los contenidos.

### Entidades y partículas

El registro de entidades y el de partículas también se comprueban por separado. Los proyectiles de tomate podrido se presentan a clientes no nativos como proyectiles vanilla; con el pack, el stack del proyectil conserva el modelo del tomate. Las partículas registradas por Farmer's Delight usan equivalentes de partículas vanilla sin pack y sprites del pack o recursos locales cuando corresponde.

## Configuración de traducciones

Las entradas conservan una clave de traducción, un texto predeterminado, valores por locale y una lista `send_to`. La lista controla únicamente el transporte de traducciones; nunca selecciona modelos, estados, ítems ni partículas.

Ejemplo:

```json
{
  "key": "block.farmersdelight.bamboo_cabinet",
  "default": "Bamboo Cabinet",
  "locales": {
    "en_us": "Bamboo Cabinet",
    "es_es": "Despensa de bambú",
    "es_mx": "Gabinete de bambú"
  },
  "send_to": ["vanilla", "polymer_pack", "native", "local_assets"]
}
```

El archivo agrupa las entradas en `items`, `blocks`, `entities`, `particles` y `advancements`. Los avances aceptan `title` y `description`. Las claves deben pertenecer al namespace `farmersdelight`; el parche no permite reemplazar claves de traducción vanilla.

Locales y fallback:

- `default_locale` define el locale predeterminado.
- `language_fallbacks` permite asignar un fallback regional por idioma, por ejemplo `"es": "es_es"` para clientes `es_pe`.
- Resolución: locale exacto, fallback configurado, locale predeterminado compatible, otro locale del mismo idioma y, finalmente, `default`.

Destinos de traducción admitidos:

- `vanilla`: nombres literales para stacks análogos y componentes literales de título/descripción de avances. El protocolo vanilla no proporciona un diccionario general para nombres de entidades o partículas sin pack.
- `polymer_pack`: entradas añadidas a los archivos `assets/farmersdelight/lang/*.json` del pack.
- `native`: valores enviados al companion cuando el cliente puede recibir los datos nativos.
- `local_assets`: valores enviados al companion cuando tiene los assets locales, aunque no pueda usar todos los registros nativos.

La configuración se crea desde `fdpatch-default-translations.json`. Al actualizarla, los valores y locales predeterminados nuevos se agregan sin reemplazar las personalizaciones existentes.

## Comandos

`/fdpatch status` muestra la ubicación y cantidad de entradas del archivo de traducciones.

`/fdpatch reload` recarga únicamente las traducciones, actualiza los jugadores conectados y vuelve a enviar las traducciones al companion. Los archivos de idioma que forman parte del pack de Polymer se regeneran al construir el pack; después de editar entradas dirigidas a `polymer_pack`, hay que volver a generar/servir el pack para que los clientes reciban esos cambios.

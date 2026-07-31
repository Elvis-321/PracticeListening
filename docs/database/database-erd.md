# Diagrama entidad-relación

Este documento representa la versión `6` de la base de datos SQLite
administrada con Room.

```mermaid
erDiagram
    listening_contents ||--|{ sentences : contiene
    sentences ||--|{ phrases : contiene
    phrases ||--o{ audio_words : contiene

    listening_contents {
        INTEGER id PK
        TEXT title
        TEXT mediaUri
        TEXT mediaType
        TEXT mediaMimeType "Opcional"
        INTEGER durationMs
        TEXT languageCode "Opcional"
        TEXT level "Opcional"
        TEXT waveformUri "Opcional"
        TEXT transcriptionText "Opcional"
        TEXT translationText "Opcional"
    }

    sentences {
        INTEGER id PK
        INTEGER contentId FK
        TEXT originalText
        TEXT translatedText
        INTEGER isHighlighted
        INTEGER startTimeMs
        INTEGER endTimeMs
        INTEGER position
    }

    phrases {
        INTEGER id PK
        INTEGER sentenceId FK
        TEXT transcriptionText
        TEXT translationText "Opcional"
        INTEGER startTimeMs
        INTEGER endTimeMs
        INTEGER position
    }

    audio_words {
        INTEGER id PK
        INTEGER phraseId FK
        TEXT transcriptionText
        INTEGER startTimeMs
        INTEGER endTimeMs
        INTEGER position
        REAL confidence "Opcional"
    }
```

## Relaciones y restricciones

- Cada registro de `listening_contents` debe conservar al menos una fila de
  `sentences`.
- Cada fila de `sentences` pertenece a un único registro de
  `listening_contents` mediante `contentId`.
- `sentences.contentId` referencia a `listening_contents.id`.
- Cada fila de `sentences` debe conservar al menos una fila de `phrases`.
- Cada fila de `phrases` pertenece a una única oración mediante `sentenceId`.
- Una fila de `phrases` puede contener cero o muchas filas de `audio_words`.
- Cada fila de `audio_words` pertenece a una única frase mediante `phraseId`.
- Al eliminar un elemento padre, todos sus descendientes se eliminan mediante
  `ON DELETE CASCADE`.
- `sentences.contentId` tiene un índice para optimizar las consultas por
  contenido.
- Las combinaciones `sentences(contentId, position)`,
  `phrases(sentenceId, position)` y `audio_words(phraseId, position)` son
  únicas.
- Los índices compuestos de `phrases` y `audio_words` también optimizan las
  consultas por su elemento padre.
- `mediaMimeType`, `languageCode`, `level`, `waveformUri`,
  `transcriptionText` y `translationText` del contenido son opcionales.
- `phrases.translationText` y `audio_words.confidence` también son opcionales.
- Al crear contenido desde un audio sin transcripción se crea una oración y
  una frase inicial vacías que cubren toda la duración.

## Reglas temporales

- Todo intervalo debe cumplir `0 <= startTimeMs < endTimeMs`.
- El final de una oración no debe superar `listening_contents.durationMs`.
- El intervalo de una frase debe estar dentro del intervalo de su oración.
- El intervalo de una palabra debe estar dentro del intervalo de su frase.
- Las frases hermanas y las palabras hermanas deben conservar su orden mediante
  `position`.
- `position` comienza en cero y se compacta después de dividir, unir o borrar.
- Los intervalos de elementos hermanos no deben superponerse.
- Un límite de frase no debe cortar el intervalo de una palabra.
- `audio_words.confidence`, cuando existe, debe estar entre `0` y `1`.

Las restricciones que dependen de filas pertenecientes a tablas distintas se
validan en el repositorio y se aplican dentro de transacciones Room.

## Correspondencia con `.plisten`

- `manifest.json` es metadata de transporte y no se persiste en la base.
- `content.json.content` se guarda en `listening_contents`.
- `sentences`, `phrases` y `words` se insertan en sus tablas homónimas; `words`
  corresponde a `audio_words`.
- Los identificadores del paquete no se importan. Room genera identificadores
  locales y conserva las relaciones mediante las claves foráneas.
- `mediaUri` y `waveformUri` son rutas internas de la instalación y no forman
  parte del JSON portable.

### Importación implementada

La importación desde **Ajustes → Importar**:

1. abre un único archivo `.plisten` mediante el selector de documentos;
2. limita la cantidad y el tamaño descomprimido de las entradas y rechaza rutas
   absolutas, duplicadas o que intenten salir de la carpeta temporal;
3. valida `formatVersion`, `schemaVersion`, MIME, SHA-256, posiciones,
   intervalos y relaciones entre oración, frase y palabra;
4. copia el medio al almacenamiento privado y regenera su archivo `.wf`;
5. inserta el grafo normalizado completo dentro de una transacción Room;
6. elimina los archivos copiados si el procesamiento o la transacción fallan.

Una importación nunca reemplaza otra práctica. Si el título ya existe, se crea
una copia independiente con un sufijo como `(2)`.

## Correspondencia de tipos

Room almacena los valores Kotlin de la siguiente manera:

| Kotlin | SQLite | Uso |
|---|---|---|
| `Long` | `INTEGER` | Identificadores, duración e intervalos de tiempo |
| `Int` | `INTEGER` | Posición ordenada de los elementos |
| `Boolean` | `INTEGER` | `0` para falso y `1` para verdadero |
| `Float` | `REAL` | Confianza de la transcripción |
| `String` | `TEXT` | Títulos, rutas, tipos y textos |

## Migración 5 a 6

La versión `6`:

- añade `mediaMimeType`, `languageCode`, `transcriptionText` y
  `translationText` a `listening_contents`;
- crea `phrases` y `audio_words` con borrado en cascada;
- añade los índices únicos de posición;
- conserva todos los contenidos y oraciones existentes;
- crea una frase inicial por cada oración existente, copiando texto,
  traducción e intervalo;
- deja `audio_words` vacío porque las versiones anteriores no almacenaban
  palabras.

# Arquitectura de Practice Listening

La aplicación usa flujo unidireccional de datos: la interfaz envía acciones al
`ViewModel`, el `ViewModel` actualiza un único estado de pantalla y Compose dibuja
ese estado. La interfaz no consulta Room ni manipula archivos directamente.

## Responsabilidades

- `ui/`: pantallas, componentes visuales, estados y `ViewModel`.
- `domain/model/`: modelos usados por la lógica y la interfaz, sin dependencias de
  Room ni de Compose.
- `domain/timeline/`: reglas puras para seleccionar oraciones y mover límites.
- `data/repository/`: puerta de entrada a datos y coordinación de operaciones.
- `data/local/`: entidades, DAO y configuración de Room.
- `data/media/`: importación y administración de archivos multimedia.
- `media/`: reproducción y lectura o generación de la forma de onda.
- `di/AppContainer`: construcción centralizada de dependencias de la aplicación.
- `core/waveform`: biblioteca Android reutilizable e independiente del vocabulario
  de Practice Listening.

## Reglas de dependencia

```text
Compose UI -> ViewModel -> Repository -> Room / archivos / reproductor
                         -> reglas puras de dominio

app -> core:waveform
core:waveform -X-> app
```

Las entidades de Room no salen de `data`; los repositorios las convierten a
modelos de dominio. El componente de onda recibe amplitudes, marcadores y regiones
genéricas, y comunica gestos mediante callbacks. Por eso puede trasladarse a otra
aplicación sin copiar la base de datos ni la lógica de oraciones.

## Estado y tareas complejas

- `HomeViewModel` posee el estado de Inicio y del proceso de importación.
- `PracticeViewModel` es la única fuente del contenido, oraciones, reproducción,
  cursor y ventana visible de Practicar.
- `ThemeViewModel` persiste la selección mediante DataStore.
- `SentenceTimeline` concentra las decisiones de oración anterior, actual,
  siguiente y límites válidos.
- `WaveformViewport` concentra el cálculo de zoom y encuadre.
- `WaveformLoader` concentra la carga del archivo `.wf` y el fallback de lectura.

## Criterio para extraer componentes

Un elemento pasa a una biblioteca común cuando su API puede expresarse sin tipos
propios de la aplicación, tiene comportamiento estable y puede probarse de forma
aislada. No se crea un módulo por cada archivo: se agrupan responsabilidades que
tienen una razón real para cambiar o reutilizarse juntas.

## Persistencia

La base Room conserva el nombre `practice_listening.db` y la versión 5. Los cambios
de esta reorganización no requieren migración ni modifican registros existentes.
Toda modificación futura del esquema debe incorporar una migración y una copia de
seguridad verificable antes de ejecutarse sobre datos reales.

# Core Waveform

Reusable Jetpack Compose timeline and waveform component.

The module has no dependency on Room, media playback, or Practice Listening domain models.
Consumers provide amplitudes, generic markers, colored regions, viewport times, and callbacks.

Public building blocks:

- `InteractiveWaveform`: waveform, time ruler, zoom, markers, and drag gestures.
- `WaveformMarker`: generic cursor or boundary descriptor.
- `WaveformRegion`: generic primary or highlighted time region.
- `WaveformCoordinates`: conversions between timeline time and visible progress.

Add it to another module with:

```kotlin
implementation(project(":core:waveform"))
```

# Spotwall logo

Three lyric lines. The middle one is half lit, and the dot at the end of the lit part is the playhead: it reads as
a karaoke sweep and as a seek bar at once. Black and Spotify green, nothing else.

| File | Use |
| --- | --- |
| [`logo.svg`](logo.svg) / [`logo.png`](logo.png) | The app icon: green mark on a black rounded tile (512 px PNG) |
| [`logo-mark.svg`](logo-mark.svg) | The mark alone in green, transparent background, for dark surfaces |
| [`logo-mark-black.svg`](logo-mark-black.svg) | The mark alone in black, for light surfaces |
| [`logo-themed-preview.svg`](logo-themed-preview.svg) | What the Material You themed icon looks like (Android 13+) |

## Colours

| | Hex |
| --- | --- |
| Green | `#1DB954` |
| Black | `#0B0B0B` |

The dim lines are the same green at 50%, 42% and 30% opacity.

## Material You

The launcher icon is an Android **adaptive icon** with a **monochrome layer**
(`app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`):

- **background** `drawable/ic_launcher_background.xml`: flat black
- **foreground** `drawable/ic_launcher_foreground.xml`: the green mark, kept inside the 66 dp safe zone of the 108 dp
  grid, so every launcher mask (circle, squircle, rounded square) shows it whole
- **monochrome** `drawable/ic_launcher_monochrome.xml`: the same mark as a single colour. With **Themed icons**
  turned on (Android 13+), the system ignores the colour, tints the shape from the wallpaper palette, and uses the
  opacity steps to keep the three lines readable

Android 7.x has no adaptive icons, so `mipmap-anydpi/ic_launcher.xml` is a flat rounded-square version.

All files are generated from one set of shapes, so edit them together.

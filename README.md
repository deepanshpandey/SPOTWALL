<p align="center">
  <img src="docs/logo/logo.svg" width="112" alt="Spotwall logo">
</p>

<h1 align="center">Spotwall</h1>

<p align="center"><em>Your music, full screen.</em> Synced lyrics, Canvas videos and artwork that blends into the screen.</p>

A full-screen **now-playing display for Android**: synced lyrics, the artist's Canvas video, and a colour scheme that follows the album art. It is meant to sit on a desk or a wall and look good from across the room, and it still works as a normal phone app in portrait.

It is a native Android take on the look of [Velours](https://github.com/Beerus57/spicetify-velours), a Spicetify theme for the desktop Spotify client. Spotwall shares no code with Velours and uses Spotify's public Web API, so it doesn't need the desktop app.

## Screenshots

Landscape is the main layout, built for a phone or tablet standing on a desk. These were captured on a tablet.

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/01-lyrics.jpg" alt="Synced lyrics with the Canvas video blended into the background"></td>
    <td width="50%"><img src="docs/screenshots/02-idle.jpg" alt="Idle mode: only title, artist and the seek bar remain"></td>
  </tr>
  <tr>
    <td><sub><b>Synced lyrics.</b> The picture dissolves into the background; each word lights as it is sung and settles to a softer glow once sung. Volume sits at the top left.</sub></td>
    <td><sub><b>Idle mode.</b> A few seconds without a touch and the controls (volume included) fade out; the title, artist and seek bar glide down to the bottom.</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/screenshots/03-full-screen.jpg" alt="Full-screen picture with the player at the bottom left"></td>
    <td width="50%"><img src="docs/screenshots/06-uncropped.jpg" alt="Uncropped album art shown as a clean card beside the lyrics"></td>
  </tr>
  <tr>
    <td><sub><b>Full screen.</b> With no lyrics (or with the lyrics panel hidden) the picture spreads over the whole screen.</sub></td>
    <td><sub><b>Uncropped album art.</b> The whole cover as a clean card, like a regular music player.</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/screenshots/04-quick-settings.jpg" alt="Quick settings panel"></td>
    <td width="50%"><img src="docs/screenshots/05-settings-page.jpg" alt="The full Settings page"></td>
  </tr>
  <tr>
    <td><sub><b>Quick settings.</b> Long-press anywhere for what you change on the fly: Canvas, uncropped art, glow, accent tint, text size and volume.</sub></td>
    <td><sub><b>Settings page.</b> <b>All settings</b> opens everything else: Canvas source, advanced Canvas and lyrics sources, fonts, display options and guides.</sub></td>
  </tr>
</table>

It also works in portrait:

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/07-portrait.jpg" alt="Portrait layout with lyrics below the picture"></td>
    <td width="50%"><img src="docs/screenshots/08-portrait-settings.jpg" alt="Quick settings as a bottom sheet in portrait"></td>
  </tr>
</table>

## Features

- **Blended artwork.** The cover (or Canvas video) dissolves at both sides into tones sampled from the cover's own edges, so the art, the background and the lyrics read as one surface.
- **Accent from the album art.** Colours are picked with Android Palette and re-expressed in OKLCH, so text stays readable on any cover.
- **Light and dark themes that follow the picture.** Bright covers switch the whole screen to dark ink on a light wash. Prefer it always dark? The **Always dark theme** setting keeps light covers dark and picks the accent from the cover's darker colours instead.
- **Synced lyrics** from [LRCLIB](https://lrclib.net). The current line fills with a soft-edged karaoke sweep, and a glow follows the sweep word by word (the word being sung and the next one light up). Tap a line to seek, scroll to browse; auto-follow resumes after 3 seconds. Titles like `Song (feat. X) - Remastered` are retried without the suffix.
- **Spotify's own lyrics (optional).** An *Advanced lyrics* toggle fetches the lyrics the official app shows, from your session or a service you host, with LRCLIB as the fallback. See **[LYRICS.md](LYRICS.md)**.
- **Canvas looping video.** When a song has none, the cover art takes its place.
- **Portrait keeps the cover clear.** The cover sits at the top and the lyrics start just below it, fading in.
- **Uncropped album art.** An optional setting that shows the whole cover as a clean rounded card (no crop, no fade), like a regular music player, in portrait and landscape. The Canvas video is not used while it is on.
- **Canvas source choice.** Pick the Spotify session or your own service URL in Settings; switching never deletes the other one. In landscape, *Full-screen canvas* spreads the video behind the lyrics, with an optional lyrics veil and a vertical position control.
- **Your own fonts.** Paste a Google Fonts link (or just a name) in Settings for the app text and, separately, the lyrics. Fonts are downloaded once and kept on the device.
- **First-run intro.** A short walkthrough (what it does, the gestures, optional Canvas, connecting Spotify) with links to the source, the Canvas guide and the credits. Replay it any time from Settings → About.
- **Tablet-friendly.** On wide screens the title, seek bar and controls stay a compact block instead of stretching across half the display.
- **No lyrics, no clutter.** With no lyrics (or with the panel hidden) the picture spreads over the whole screen and the player stays at the bottom left.
- **Apple Music-style controls.** Double-triangle rewind and fast-forward, bold rounded pause, press feedback, and a seek bar that thickens as you drag.
- **Idle mode.** After a few seconds without a touch, the controls fade away and the title, artist and seek bar glide down to the bottom edge. The first touch only wakes the screen.
- **Queue panel**, shuffle and repeat, explicit badge, and a live equalizer badge.
- **Quick settings on long press, a full Settings page for the rest.** The long-press sheet keeps what you change on the fly (Canvas on/off, glow, accent tint, text size, volume, uncropped art). **All settings** opens a dedicated page with everything: Canvas source, advanced Canvas and lyrics sources, fonts, display options, guides, and logout.
- **Private by design.** PKCE login (no client secret in the app) and secrets stored with an Android Keystore key.

## Requirements

- Android 7.0 (API 24) or newer. Android 12+ is recommended: the soft shadows behind controls use a blur that older versions lack, and they are simply omitted there.
- A Spotify account. Reading playback works on any account; **controlling** playback (play, pause, skip, seek, volume) needs **Premium**. This is a Spotify rule.
- A Spotify app registered in the [developer dashboard](https://developer.spotify.com/dashboard) to get a Client ID.
- JDK 17 and the Android SDK (Android Studio is the easiest way to get both).

Spotwall only displays and controls what Spotify is playing elsewhere. Start a song in the Spotify app on any device and it appears.

## Setup

1. **Register a Spotify app** in the dashboard and add this exact redirect URI:

   ```
   spotwall://callback
   ```

2. **Create `local.properties`** in the project root (it is git-ignored):

   ```properties
   sdk.dir=/path/to/Android/sdk

   # Public value; PKCE needs no secret.
   SPOTIFY_CLIENT_ID=your_client_id

   # Optional: HTTPS URL of a Canvas service you host. See CANVAS.md.
   CANVAS_API_URL=
   ```

3. **Build and install**

   ```sh
   ./gradlew :app:installDebug      # debug build on a connected device
   ./gradlew :app:assembleRelease   # signed with keystore.properties if present
   ./gradlew :app:testDebugUnitTest # unit tests
   ```

   For a release build, add a git-ignored `keystore.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Without it the release build is unsigned.

4. Open the app, tap **Log in with Spotify**, and approve the permissions.

### Building a release

```sh
./gradlew :app:testDebugUnitTest   # run the tests first
./gradlew :app:assembleRelease     # minified and signed with keystore.properties
```

The APK is written to `app/build/outputs/apk/release/app-release.apk`. To check its signature and install it:

```sh
$ANDROID_HOME/build-tools/<version>/apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
adb install -r app/build/outputs/apk/release/app-release.apk
```

Without `keystore.properties` the release APK is unsigned and Android will refuse to install it. A debug build is `./gradlew :app:installDebug`, or `:app:assembleDebug` for the APK at `app/build/outputs/apk/debug/app-debug.apk`.

> A debug build and a release build are signed with different keys, so Android will not install one over the other. Uninstall first (this clears the login), or stick to one build type.

## Using it

| Action | How |
| --- | --- |
| Quick settings | Long-press anywhere (or press `S`) |
| All settings | Long-press, then **All settings** |
| Seek | Tap or drag the seek bar, or tap a lyric line |
| Show or hide lyrics / queue | The quote and queue buttons (or `L` / `Q`) |
| Hide lyrics, full-screen picture | Tap the active lyrics button again (or `F`) |
| Canvas video on or off | Settings, or `V` |
| Wake the controls | Touch the screen |

Keyboard shortcuts work with a hardware keyboard: `Space` play/pause, `L`, `Q`, `F`, `V`, `S`, `Esc`.

## Canvas videos

Spotify has no public Canvas API, so this feature is **unofficial and optional**. Spotwall can fetch Canvas directly with your own Spotify web session (the `sp_dc` cookie, stored encrypted on the device) or through a small service you host yourself. Setup steps, the trade-offs, and the risks are in **[CANVAS.md](CANVAS.md)**, which also lists a ready-made community service you can try without hosting anything.

Treat `sp_dc` like a password, and keep this feature to personal use: it may conflict with Spotify's terms. Everything else in the app uses only the official Web API.

## Alternate lyrics

Lyrics come from LRCLIB by default. Settings (long-press → **All settings**) → **Advanced lyrics** can also use Spotify's own synced lyrics, again unofficial and optional, from your session cookie or from a service you host. The steps, the trade-offs and a community-hosted instance are in **[LYRICS.md](LYRICS.md)**.

## How it works

```
app/src/main/java/app/spotwall/
├── MainActivity.kt        entry point, Spotify redirect handling
├── AppViewModel.kt        wires repositories to the UI
├── Settings.kt            persisted options
├── auth/                  PKCE login, Keystore-backed Vault
├── spotify/               Web API client, playback polling, cover + palette
├── lyrics/                LRCLIB client, LRC parser, optional Spotify-lyrics sources
├── canvas/                Canvas sources: own session (TOTP + protobuf) or hosted service
├── net/                   small HTTPS-only HTTP client
└── ui/                    Compose UI: now playing, lyrics, controls, settings, theme
```

- **Polling, not streaming.** The app polls the Web API sparingly (about every 5 s while playing) and extrapolates progress locally per frame, with small corrections blended in so lyrics never step backwards. This keeps requests low on Spotify's unpublished quota.
- **Draw-phase animation.** Per-frame values (progress, lyric sweep, colour fades) are read in draw or layout lambdas, so the UI does not recompose every frame.
- **No heavy dependencies.** Jetpack Compose (foundation and UI only), AndroidX Palette, coroutines, and the platform `MediaPlayer`/`HttpURLConnection`. Icons are drawn as vector paths.
- **Security.** HTTPS only (cleartext is disabled), PKCE with state checking, refresh tokens and the Canvas cookie encrypted with AES-GCM under an Android Keystore key, Canvas video accepted only from `*.scdn.co`.

## Limitations

- Controlling playback needs Spotify Premium.
- The Web API gives no play counts, no "like" without an extra permission (not requested), and no audio analysis for the equalizer, so the badge is decorative.
- The default typeface is the system font (Spotify's own typeface cannot be bundled); any Google Font can be chosen in Settings.
- The glow and the soft shadows use a blur effect that needs Android 12+; older versions get a simpler glow and no shadows.
- Cover art is at most 640 px, so full-screen art without a Canvas video looks soft.
- Canvas depends on unofficial endpoints and a community-maintained secret list; it can break whenever Spotify changes them.

## Disclaimer

Spotwall is an independent hobby project. It is not affiliated with or endorsed by Spotify, Apple, or any project listed below. "Spotify" is a trademark of Spotify AB. The album artwork in the screenshots belongs to the respective artists and labels and is shown only to illustrate the app. Review the [Spotify Developer Policy](https://developer.spotify.com/policy) before distributing anything built on it.

## License

No license has been chosen for Spotwall yet. Until one is added, all rights are reserved by the author.

## Bibliography and thanks

Spotwall exists because of other people's work. Thank you to:

**Design inspiration**

- **[Velours](https://github.com/Beerus57/spicetify-velours)** by Beerus57 (MIT). The full-screen now-playing layout, the blended artwork, the karaoke glow, the idle behaviour and most of the visual language are borrowed from this Spicetify theme. Spotwall is a from-scratch Android interpretation of it.
- **[Spicetify](https://spicetify.app)**, the customisation framework Velours runs on.
- **Apple Music**, for the transport-control style (double-triangle rewind and fast-forward, bold pause, the dot under active shuffle and repeat).

**Canvas**

- **[Paxsenix0/Spotify-Canvas-API](https://github.com/Paxsenix0/Spotify-Canvas-API)**: the reference for how Canvas lookups work (token request, `canvaz-cache` endpoint, protobuf schema), and the service to host if you prefer not to use your session in the app.
- **[xyloflake/spot-secrets-go](https://github.com/xyloflake/spot-secrets-go)**: the community-maintained list of Spotify's rotating web-player TOTP secrets that the app downloads at runtime.
- **[bartleyg/my-spotify-canvas](https://github.com/bartleyg/my-spotify-canvas)**: earlier work on reading Spotify Canvas, credited as an inspiration by Spotify-Canvas-API.

**Lyrics**

- **[Paxsenix0/Spotify-Lyrics-API](https://github.com/Paxsenix0/Spotify-Lyrics-API)**: the reference for Spotify's `color-lyrics` endpoint and the response format, and the service to host if you prefer not to use your session in the app. It credits [akashrchandran/spotify-lyrics-api](https://github.com/akashrchandran/spotify-lyrics-api).
- **[LRCLIB](https://lrclib.net)** ([docs](https://lrclib.net/docs)): the free, open synced-lyrics database and API, with no key required.
- **[LRCGET](https://github.com/tranxuanthang/lrcget)** by tranxuanthang, the open-source desktop client for LRCLIB.

**Spotify**

- [Spotify Web API](https://developer.spotify.com/documentation/web-api), including the [Authorization Code with PKCE flow](https://developer.spotify.com/documentation/web-api/tutorials/code-pkce-flow) guide.

**Colour and maths**

- [Björn Ottosson, *A perceptual color space for image processing*](https://bottosson.github.io/posts/oklab/): Oklab/OKLCH, used to keep accent colours readable.
- [AndroidX Palette](https://developer.android.com/develop/ui/views/graphics/palette-colors): swatch extraction from cover art.
- [RFC 6238: TOTP](https://datatracker.ietf.org/doc/html/rfc6238): the one-time-password algorithm behind the web-player token request, and the test vectors used in the unit tests.

**Platform**

- [Jetpack Compose](https://developer.android.com/develop/ui/compose), [Kotlin](https://kotlinlang.org) and its coroutines, and the Android Keystore system.

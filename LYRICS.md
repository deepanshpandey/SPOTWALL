# Alternate lyrics (Spotify's own)

Spotwall shows synced lyrics from [LRCLIB](https://lrclib.net) by default. That needs no setup and works well,
but it can miss new releases or lack a line-by-line timing. As an **optional, unofficial** extra, Spotwall can use
the lyrics the official Spotify app shows. When this is on, Spotify's lyrics are tried first and **LRCLIB stays as the
fallback**, so a song Spotify has no lyrics for still gets lyrics.

Turn it on in **Settings → Advanced lyrics → Spotify lyrics**, then pick one source. Like Canvas, there are two.

## 1. Your Spotify session (nothing hosted)

Choose **Spotify Session**. It reuses the same `sp_dc` cookie as Canvas, so if Canvas already works you are done.
If not, add it in the **Canvas** card (Spotify Session tab); [CANVAS.md](CANVAS.md) shows how to find the cookie.

The app asks Spotify's `color-lyrics` endpoint directly, with a short-lived web-player token made from your cookie.
The cookie is stored encrypted on the device and is only sent to `open.spotify.com` and `spclient.wg.spotify.com`.

## 2. A service you host

Choose **Service URL** and paste the HTTPS address of a lyrics service. Spotwall calls
`GET {your-url}/api/lyrics?trackId=<22-character track id>` and understands the answer of
[Paxsenix0/Spotify-Lyrics-API](https://github.com/Paxsenix0/Spotify-Lyrics-API):

```json
{ "syncType": "LINE_SYNCED", "lines": [ { "startTimeMs": "480", "words": "You're glowing" } ] }
```

To host it yourself, deploy that project (it has a one-click Vercel button) with `SP_DC` set to your cookie, and
paste its URL. The full `.../api/lyrics` address works too. Only HTTPS is accepted; for a service on your own
machine, put a tunnel in front of it (for example `cloudflared tunnel --url http://localhost:3000`).

## 3. A ready-made community service

There is a public instance of that service, hosted by the author of Spotwall, so you can try this without
signing in or hosting anything:

```
https://spotify-lyrics-api-blue-eight.vercel.app
```

Paste it into **Service URL**. Try it from a terminal first (use any track's 22-character ID from its Spotify link):

```sh
curl "https://spotify-lyrics-api-blue-eight.vercel.app/api/lyrics?trackId=<track id>"
```

It answers with `syncType` and `lines`, or `404` with `{"error":"Lyrics for this track not available on spotify!"}`.

Keep in mind:

- It is a personal instance running on one person's Spotify session. It is shared goodwill, not a service: it can be
  rate-limited, change, break when its session expires, or disappear at any time. When it fails, Spotwall quietly
  falls back to LRCLIB.
- Each lookup sends the Spotify **track ID** (not your account or listening history) to that server.
- For reliability and privacy, host your own (option 2) once you rely on it.

## Notes

- Treat `sp_dc` like a password. Never commit it or paste it anywhere you don't trust.
- This uses undocumented Spotify endpoints and may conflict with Spotify's terms; keep it to personal use.
- Only line-synced lyrics are used; instrumental markers (a lone ♪) are dropped, and Spotwall draws its own pause dots.
- Switching the source or the toggle reloads the lyrics for the current song. Nothing is deleted when you switch.

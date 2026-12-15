# Canvas videos

Spotify has no public Canvas API. Spotwall can fetch Canvas two ways; the first needs nothing hosted.

## 1. Inside the app (recommended)

The app talks to Spotify's own web-player endpoints with *your* session, the same way open.spotify.com does.

1. Log in at https://open.spotify.com in any browser. The **Open Spotify** button in the app opens it.
2. Copy the value of the `sp_dc` cookie. It is HttpOnly, so no other app can read it for you.
   On a desktop browser: DevTools, Application (Storage) tab, Cookies, `open.spotify.com`, `sp_dc`.
3. Get it onto the device's clipboard (send it to yourself in any messenger and copy it there), then
   long-press the app, open **Quick settings**, and tap **Paste from clipboard**. **Type it** works too.

The value is stored encrypted with an Android Keystore key and is only ever sent to `open.spotify.com` and
`spclient.wg.spotify.com` over HTTPS. **Remove session** deletes it. If it expires the sheet says so; paste a fresh one.

Under the hood: the web player's access token needs a rotating TOTP seed, which the app downloads at runtime from
the community-maintained `xyloflake/spot-secrets-go` list, so it keeps working when Spotify rotates the seed.
If that list ever stops being updated, this path will stop working until it is.

## 2. A service you host

Deploy [Paxsenix0/Spotify-Canvas-API](https://github.com/Paxsenix0/Spotify-Canvas-API) with `SP_DC` set, then
paste its HTTPS URL into **Or a Canvas service URL you host** (or set `CANVAS_API_URL` in `local.properties`).
A stored session wins over a URL when both are set. Only HTTPS is accepted; for a service on your own machine,
put a tunnel in front of it (for example `cloudflared tunnel --url http://localhost:3000`).

## 3. A ready-made community service

If you just want to try Canvas without signing in or hosting anything, there is a public instance of the
service from option 2 running here:

```
https://spotify-canvas-api-three.vercel.app/api/canvas
```

In the app, long-press, open **Settings**, expand **Use my own Canvas service**, and paste
`https://spotify-canvas-api-three.vercel.app` (pasting the full `/api/canvas` URL works too).

Try it from a terminal first; this is the sample track from the Canvas API's own docs:

```sh
curl "https://spotify-canvas-api-three.vercel.app/api/canvas?trackId=3OHfY25tqY28d16oZczHc8"
```

It answers `{"canvasesList":[{"canvasUrl":"https://canvaz.scdn.co/...mp4", ...}]}`, or an empty list for tracks
without a Canvas. The track ID is the 22-character ID at the end of a Spotify track link.

Keep in mind:

- It is a personal instance run on one person's Spotify session. It is shared goodwill, not a service: it can be
  rate-limited, change, or disappear at any time.
- Each lookup sends the Spotify **track ID** (not your account, listening history or anything else) to that server.
- For reliability and privacy, host your own (option 2) once you rely on it.

## Notes

- Treat `sp_dc` like a password: it is full access to your Spotify account. Never commit it or ship it in an APK.
- This route is unofficial and may conflict with Spotify's terms; keep it to personal use.
- Only videos served from Spotify's CDN (`*.scdn.co`, HTTPS) are played.
- The sheet's **Background** section always says why you're seeing cover art (no session, no Canvas for this
  track, session expired, unreachable, or the video failed to play).

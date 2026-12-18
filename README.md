# L7 Player (Web)
A lightweight Arabic-first browser video player.

## Deploy
The GitHub Actions workflow in `.github/workflows/pages.yml` publishes the repository root to GitHub Pages whenever `index.html` changes.

In the repository settings, open **Pages** and set **Build and deployment → Source** to **GitHub Actions** if Pages has not been enabled yet.

## Current browser MVP
- Direct video URL and local video file playback
- Basic playback, seek, volume and fullscreen controls
- Brightness, contrast, saturation and approximate gamma display filters
- External SRT/VTT subtitle file loading

## Known limitations
- Playback and audio codecs depend on the browser/device decoder. This MVP does not transcode E-AC3, AC3, DTS or TrueHD into AAC.
- HLS/DASH manifests, DRM streams, and cross-origin restrictions may require a compatible streaming library or server proxy.
- CSS image controls are display filters, not true HDR tone mapping or decoder-level gamma controls.
- Local files stay in the browser; no upload is performed.

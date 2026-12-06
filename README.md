# FreeView

A simple Android TV and phone app for finding and watching free-to-access video.

## Version 0.1

- Search the Internet Archive video collection.
- Show real video results with thumbnails and descriptions.
- Play compatible public video files in the app.
- Open source pages or unsupported formats externally.
- Dark, remote-friendly interface for Android TV and phones.

FreeView does not host, rebroadcast, or provide subscriptions to content. Availability and playback depend on the source and its rights/technical restrictions.

The first build focuses on a dependable working search and playback path. Additional legal sources can be added after device testing.

## Build

GitHub Actions builds a debug APK on pushes to `main` and via manual workflow dispatch. The APK is uploaded as a workflow artifact.


## Streaming website directory

- Adds a curated starting directory of English-language free streaming services.
- Opens the original provider website; FreeView does not host or rebroadcast content.
- Shows country/region and free-access notes because catalogues and eligibility vary.
- Website favorites and live-channel favorites are stored locally on the device.
- Favorites are not automatically deleted when a source is unavailable.
- The first directory is a built-in seed list; it is not a live uptime monitor. A remote, independently refreshable directory can be added after the first device test.

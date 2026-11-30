beta 5.3.0

- Native mpv playback on Windows with hardware decoding and full player controls.
- Cleaner, private UI: source hosts, playlist URLs and stream URLs are no longer shown.
- GitHub release update checks on Android and Windows, even when the data server is down.
- Telegram support contact on server and playback failures.
- Android TV category tabs scroll automatically as you move focus.
- Android playback uses the standard ExoPlayer controls.

Android install note

If you are updating from a beta build older than 5.3.0, uninstall it once before installing
5.3.0. Earlier CI builds used a different debug key on every run, so Android cannot update
them in place. Starting with 5.3.0, releases use a stable signing key and future updates
install normally.

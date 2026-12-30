# ShiftMute

An Android app that shuts up my work notifications when I'm off shift, tracks what it muted for the last 12 hours, and lets me hit a quick 8-hour comp-off override when I just can't.

## How this actually got made

- **Gemini (Hydrogen or whatever)** wrote most of the UI, helped debug the endless AAPT theme errors, and talked me out of fighting Android's splash screen forever.
- **Qwen3.5-9B-MLX-4bit** ran locally on my Mac doing the fast, messy drafting and iteration loops.
- **Me (Sai Nivas Mangu)** sat in the middle copying and pasting code, slicing the bell icon in Figma (done by Figma AI) when the monochrome cutout looked weird, hitting rebuild in Android Studio, testing it on my phone, and deciding when "good enough" was actually good enough.

Basically, they had the ideas and the syntax; I just made sure none of the weirdness leaked into the final APK. Even this README was written by Gemini. Also, ChatGPT generated the logo in SVG.

## What's in it

- **Shift-based muting** — Checks my active shift (A, B, C, or General) and mutes work apps when you're off the clock.
- **8-hour comp-off button** — One tap to tell it you're off today.
- **12-hour muted log** — Pull-to-refresh history of everything it quietly swatted away.
- **Watched apps list** — Shows the actual icons of the apps it's babysitting.
- **Adaptive & themed icons** — Custom gradient bell, plus a proper negative-space monochrome cutout so it doesn't look broken on themed launchers.
- **No custom splash screen** — Tried it, hated the color mismatch, ripped it out. Launches straight into the app.

## Running / Installing

1. Grab the signed APK from Releases (or build it yourself in Android Studio via **Build → Generate Signed App Bundle or APK…**).
2. Install it (uninstall any old debug build first if you're upgrading).
3. Turn on **Notification Access** for ShiftMute in Android settings so it can actually do its job.

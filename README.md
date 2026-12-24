# Spider Swing 3D

A third-person 3D web-swinging prototype for Android, built with Kotlin and LibGDX.

## Current gameplay

- Explore a procedurally assembled city block with rooftop routes.
- Swing between buildings using the **SWING** touch button.
- Move with the left virtual joystick and rotate the camera by dragging the right side of the screen.
- Jump and double-jump with the **JUMP** button.
- Crawl up building walls when you contact them in the air.
- Complete the **City Patrol** activity by collecting the golden signal orbs placed across rooftops.
- Collecting signals increases the displayed player level. Progress is saved locally and restored when the game is reopened.
- Moving traffic cars travel along the main avenues to make the city feel active.
- Aerial patrol drones hover above selected rooftops. Tap **WEB** while close to disable them; defeated drones remain cleared after reopening the game.
- Distant city objects are skipped during rendering to reduce unnecessary draw calls.

## Controls

| Input | Action |
|---|---|
| Left virtual joystick | Move |
| Drag on right side | Rotate camera |
| SWING (hold) | Attach to a nearby rooftop anchor; release to let go |
| JUMP | Jump / double-jump |
| WEB | Disable a nearby patrol drone |

## Build

A GitHub Actions workflow builds a debug APK on pushes to this branch, pull requests targeting `main`, and manual dispatch. The APK is published as the `spider-swing-debug-apk` workflow artifact when the build succeeds.


This is an Android Studio Gradle project. Open the repository in Android Studio and allow Gradle sync to complete, then run the `app` configuration on an Android device or emulator.

- Application ID: `com.spidercity.swing`
- Minimum Android SDK: 24
- Target Android SDK: 34
- Engine: LibGDX 1.12.1
- Language: Kotlin

## Project status

This branch is an overhaul pass on the existing prototype. The city, player model, swinging, wall-crawling and touch controls remain the foundation; the rooftop signal collection objective adds a clear gameplay loop. Device testing and a signed release build are still required before distribution.

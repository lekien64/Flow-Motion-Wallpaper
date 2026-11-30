# Flow Motion Wallpaper

Prototype V0.1 for Xiaomi 17 / HyperOS 4.

## Stack
- Kotlin Android app and `WallpaperService`
- Rust native motion-state engine through JNI
- OpenGL ES 2.0-compatible GLSL shader samples
- GitHub Actions build for `arm64-v8a`

## Current prototype scope
- Select a personal image using Android's Storage Access Framework.
- Save the selected image URI.
- Register a live wallpaper service and open Android's live wallpaper picker.
- Rust JNI library provides an animation state machine.
- GLSL fragment shader samples are included for Slice, Vortex, Ripple and Zoom.

**Important implementation boundary:** V0.1 currently draws the selected still image in the live wallpaper service using Android Canvas. The GLSL shader files are starter assets and are not yet connected to the live wallpaper surface. The next milestone is an EGL/OpenGL ES renderer inside `WallpaperService.Engine`, followed by lock-screen wake/unlock timing tests on HyperOS 4. This avoids claiming GPU effects are already active when they are not.

## Build on GitHub
1. Create a repository named `Flow-Motion-Wallpaper`.
2. Upload the contents of this folder to the repository root.
3. Open **Actions** and enable GitHub Actions if prompted.
4. Run **Flow Motion Wallpaper Build** using `workflow_dispatch`, or push to `main`.
5. Download the APK from the successful workflow's **Artifacts** section.

## Build requirements
- JDK 17
- Android SDK / platform 35
- Android NDK 27.2.12479018
- Rust stable
- `cargo-ndk`
- Gradle 8.9

## Device
The first workflow builds only `arm64-v8a`, suitable for the Xiaomi 17's 64-bit ARM platform.

## No root / no accessibility
The prototype does not request root or Accessibility permissions.

## Next engineering tasks
1. Implement EGL context and GL render loop on the wallpaper surface.
2. Upload the selected image as an OpenGL texture.
3. Connect Rust animation parameters to shader uniforms.
4. Add wake-screen animation trigger and verify Keyguard timing on HyperOS.
5. Add Compose-based Liquid Glass UI after the render path is stable.

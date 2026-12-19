# HoloAI — Native Android 3D Holographic AI Assistant

A native Kotlin + Jetpack Compose + OpenGL ES 2.0 Android application combining:
- **3D Holographic UI** (`HoloOrbGLSurfaceView`): Interactive OpenGL ES 2.0 geodesic wireframe sphere, counter-rotating energy core, 3 tilted orbital rings, and 3D particle cloud reacting to AI state (`IDLE`, `THINKING`, `STREAMING`, `EXECUTING`) with touch rotation.
- **Multi-Provider Cloud AI Brain** (`CloudAiClient`): Real SSE streaming for **Google Gemini**, **Anthropic Claude**, **OpenAI**, and **OpenRouter** with an agentic multi-step tool loop.
- **Whole-Phone Control** (`HoloAccessibilityService` + `PhoneBridge`): Reads on-screen UI elements and executes taps, swipes, text input, global actions (`back`, `home`, `recents`, `notifications`), and app launching.
- **Built-in Browser** (`BrowserScreen` + `BrowserController`): Native Android `WebView` controllable by both the user and the AI (`browser_open`, `browser_search`, `browser_read`, `browser_eval_js`).

## How to Get the Installable APK (No PC Required)
1. Push this folder (`/data/user/0/ai.antigem/files/home/projects/holo-ai-android`) to a GitHub repository.
2. GitHub Actions (`.github/workflows/build-apk.yml`) automatically runs `gradle testDebugUnitTest assembleDebug` on push.
3. Open your GitHub repo → **Actions** tab → click the latest workflow run → download the **`HoloAI-debug-apk`** artifact (`app-debug.apk`) and install it on your phone.

## In-App Setup
1. Open the **Settings** tab in HoloAI and paste your API key (Gemini, Claude, OpenAI, or OpenRouter).
2. Open the **Phone** tab → tap **Enable Accessibility Service** → turn on **HoloAI Phone Controller** if you want whole-phone automation.

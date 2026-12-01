# NexTerm for Windows

An eDEX-UI inspired terminal. Windows port of the Android app (Compose Desktop / Kotlin).

## What changed from Android
| Android | Windows |
|---|---|
| Shizuku (elevated shell) | **Admin mode** via UAC: `admin on` / `admin off` / `admin run <cmd>` / `admin status` |
| `adb` terminal | **Raw terminal**: `raw on` / `raw off` / `raw run <cmd>` |
| `sh` shell | PowerShell by default; `shell ps\|pwsh\|cmd\|wsl` |
| APK install in `update` | removed (`update` still loads `.nex` packs) |
| Touch keyboard | still there (KB button), plus the real keyboard, Ctrl+V paste |
| Back button | Esc |
| Immersive mode | F11 / `fullscreen` |
| SoundPool / ExoPlayer / MediaCodec | Java Sound (wav, mp3, ogg, flac; no video/AAC) |
| Battery / network / uptime | Windows queries (battery shows AC on desktops) |

Settings, identity and images are stored in `%APPDATA%\NexTerm`.

## Build
Push to GitHub: the **Build Windows app** workflow produces an installer (`.msi` / `.exe`) and a portable zip as artifacts.
Locally (JDK 17 + Gradle, WiX Toolset for installers): `gradle run`, or `gradle packageMsi`.

Note: `admin on` restarts the app, so it only works from the installed/portable NexTerm.exe, not from `gradle run`.
Chat uses UDP 47474 and TCP 47475+: allow NexTerm through the Windows firewall on private networks.

# ¡A comer! 🍽️

App Android familiar: quien cocina aprieta **"¡Está lista la comida!"** y a quienes comen les suena una alarma (aunque el teléfono esté en silencio) hasta que confirman. El cocinero recibe "X recibió el llamado".

## Stack
- Kotlin + Jetpack Compose (Material 3), minSdk 26, targetSdk 35
- Mensajería vía [ntfy.sh](https://ntfy.sh) (sin servidor propio)
- OkHttp para la conexión

## Compilar
```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
echo "sdk.dir=/opt/homebrew/share/android-commandlinetools" > local.properties
./gradlew assembleDebug
```
El APK queda en `app/build/outputs/apk/debug/app-debug.apk`.

## Licencias de terceros
Kotlin, AndroidX/Jetpack Compose, kotlinx.coroutines y OkHttp: Apache License 2.0.

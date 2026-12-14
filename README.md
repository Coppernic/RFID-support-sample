# RFID Support — Integration Sample

A minimal, self-contained Android app that shows how to read RFID/NFC cards with the Coppernic
**rfid-support** library. Clone it, drop in your trial license, build, and read a card.

The whole integration is **five calls** on one builder:

```kotlin
RfidCommunicationBuilder.nfc()          // 1. pick a reader family (see 7.2 Reader family)
    .setLicense(license)                // 2. unlock it with your license (Required)
    .setLogLevel(RfidLogLevel.DEBUG)    // 3. choose how verbose the logs are (Optionnal
    .setConfigurations(config)          // 4. describe what to read (Required)
    .build()
    .listen(activity)                   // 5. collect the badge flow
    .collect { result -> /* Result<Badge> */ }
```

Everything else in this repository is UI so you can try every reader and configuration from one
screen. The code that matters lives in
[`MainActivity.startListening()`](app/src/main/java/fr/coppernic/sample/rfidsupport/MainActivity.kt)
and the configuration examples are in
[`RfidConfigCatalog.kt`](app/src/main/java/fr/coppernic/sample/rfidsupport/RfidConfigCatalog.kt).

> ⚠️ Every key, application id (AID) and SAM parameter in this sample is a **random, illustrative
> value**. They will not unlock a real card — replace them with your own card parameters.

---

## 1. Requirements

| Tool | Version |
|---|---|
| Android Studio | Hedgehog (2023.1.1) or newer |
| JDK | 17 (required by Android Gradle Plugin 8.1) |
| Android Gradle Plugin | 8.1.4 |
| Gradle | 8.0 (provided by the wrapper) |
| Kotlin | 1.7.10 |
| `minSdk` | 28 |
| `compileSdk` / `targetSdk` | 34 |

A Coppernic terminal with the target reader is required to actually read a card. The project builds
and installs on any Android device, but a reader is needed for a real read.

---

## 2. Get your trial license

The library is **license-protected**. Coppernic provides a trial license file through a separate,
private channel.

1. Ask your Coppernic contact for a trial license.
2. Copy the file you receive to:

   ```
   app/src/main/assets/license-config.json
   ```

The file is **git-ignored** (see [`.gitignore`](.gitignore)) so it is never committed to a public
repository. Without it, every reader is denied and the app shows a `LICENSE_DENIED` message — which
is itself a useful thing to see while integrating.

---

## 3. Build and run

```bash
# From the project root
./gradlew assembleDebug
./gradlew installDebug      # with a device/terminal connected
```

Or open the project in Android Studio and press **Run**.

On the screen:

1. Pick a **reader family** (NFC, ASK, HID CCID, HID wedge, generic wedge).
2. Pick a **card configuration**.
3. The grey box shows the **exact builder code** for your selection.
4. Press **Start listening** and present a card.

---

## 4. Add the library to your own project

### 4.1 Repositories

The library and its Coppernic SDK dependencies are published on Coppernic's public Maven
repositories. Add them in `settings.gradle` (read access is public — no credentials):

```groovy
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url 'https://nexus.coppernic.fr/repository/libs-release-coppernic' }
        maven { url 'https://nexus.coppernic.fr/repository/libs-release' }
        maven { url 'https://nexus.coppernic.fr/repository/maven-releases' }
        maven { url 'https://jitpack.io' }
    }
}
```

### 4.2 Dependencies

Declare only the modules you use. **`support`** and **`core`** are always required; add the
hardware module(s) for the reader(s) you target. Each hardware module pulls its own Coppernic SDKs
(CpcAsk, CpcPcsc, CpcCore, AndroidUtils…) **transitively**, so you do not declare them yourself.

```groovy
dependencies {
    def rfidSupport = "1.1.0"   // use the version communicated with your license

    implementation "fr.coppernic.lib.rfid:support:$rfidSupport"   // builder (required)
    implementation "fr.coppernic.lib.rfid:core:$rfidSupport"      // configs/models (required)

    // Keep only the reader(s) you need:
    implementation "fr.coppernic.lib.rfid:nfc:$rfidSupport"
    implementation "fr.coppernic.lib.rfid:ask:$rfidSupport"
    implementation "fr.coppernic.lib.rfid:hid:$rfidSupport"
    implementation "fr.coppernic.lib.rfid:wedge:$rfidSupport"
}
```

If you forget the module for a reader you use, the app does **not** crash: `listen()` emits a
`Result.failure` of type `MODULE_MISSING` naming the artifact to add.

### 4.3 Manifest

For the built-in NFC controller, add:

```xml
<uses-permission android:name="android.permission.NFC" />
<uses-feature android:name="android.hardware.nfc" android:required="false" />
```

ASK / HID / wedge readers are USB devices handled by the Coppernic SDK; they need no extra
manifest permission for this sample.

---

## 5. Reading a card, step by step

```kotlin
// 1. Load the license (e.g. from assets).
val license: ByteArray = assets.open("license-config.json").use { it.readBytes() }

// 2. Build a reader and start listening. listen(this) accepts the Activity, which is a Context,
//    a LifecycleOwner and a ComponentActivity at once — valid for every reader family.
lifecycleScope.launch(Dispatchers.IO) {
    RfidCommunicationBuilder.nfc()
        .setLicense(license)
        .setLogLevel(RfidLogLevel.VERBOSE)
        .setConfigurations(NfcNdefConfig())
        .build()
        .listen(this@MyActivity)
        .collect { result ->
            result.fold(
                onSuccess = { badge -> /* badge.uid, badge.data, badge.tag */ },
                onFailure = { error ->
                    // RfidException.type: NO_BADGE, LICENSE_DENIED, MODULE_MISSING, READ_ERROR...
                },
            )
        }
}
```

Release the reader when the screen leaves the foreground (cancel the collecting job in `onStop()`),
otherwise the reader stays powered and drains the battery.

**Wedge readers** deliver data as keyboard strokes — forward the key events:

```kotlin
override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
    rfidCom.onKeyDown(event)
    return super.onKeyDown(keyCode, event)
}
```

---

## 6. Configuration examples

For this sample you can find some examples of configs in `fr.coppernic.lib.rfid.core.configs`. The sample demonstrates (but not limited to):

| Configuration | What it reads |
|---|---|
| `NfcNdefConfig()` | The plain NDEF message plus the UID |
| `NfcNdefConfig(onlyReadUid = true)` | The UID (CSN) only |
| `MifareClassicConfig(onlyReadUid = true)` | Mifare Classic UID only (not encoded) |
| `MifareClassicConfig(sector, block, key, keyType)` | An encoded Mifare Classic sector/block |
| `MifareDesfireConfig(onlyReadUid = true)` | Mifare DESFire UID only |
| `MifareDesfireConfig(diversifier = null)` | DESFire with a **plain** key (no diversification) |
| `MifareDesfireConfig(diversifier = "")` | DESFire with **NXP AN10922** key diversification |
| `MifareDesfireConfig(secureElementConfig = SecureElementConfig(samSlot = 1, …))` | DESFire with a **physical SAM** (key never leaves the module) |
| `MifareDesfireConfig(secureElementConfig = SecureElementConfig(noDivPiccAccessKey = …))` | DESFire Random-UID with a **virtual/software SAM** (NFC/ASK) |
| `MifareDesfireConfig(secureElementConfig = SecureElementConfig(authKeyOID = …))` | DESFire with a key stored in the **HID Secure Element** |
| `WedgeConfig(prestrokes, poststrokes)` | Wedge data framed by start/end delimiters |

### Key diversification (`diversifier`)

| Value | Meaning |
|---|---|
| `null` | No diversification — `piccAccessKey` is used as-is |
| `""` (empty) | Default NXP AN10922 diversification (UID + AID + key number) |
| e.g. `"[UID][AID][KEY]"` | Custom diversification input |

### Communication mode (`commMode`)

| Value | Meaning |
|---|---|
| `"00"` | Plain |
| `"01"` | MACed |
| `"03"` | Enciphered |

---

## 7. Compatibility matrix

### 7.1 Reader family × card technology

|                                                                                                         | NFC  |  ASK |  HID |
|---------------------------------------------------------------------------------------------------------|:----:|:----:|:----:|
| Get raw ATR or PACS                                                                                     |  ✅  |  ✅  |  ✅  |
| CSN (All ISO 14443 Typa A cards)                                                                        |  ✅  |  ✅  |  ✅  |
| NDEF messages (NTag, Ultralight, Desfire)                                                               |  ✅  |  ❌  |  ❌  |
| Mifare Classic<br>sectors and blocs                                                                     |  ✅  |  ✅  |  ✅  |
| Mifare Classic encoded                                                                                  |  ✅  |  ✅  |  ✅  |
| Mifare Desfire `EV1` with `Virtual SE`<br>AES128 encoded data                                           |  ✅  |  ✅  |  ✅  |
| Mifare Desfire `EV1` with `Virtual SE`<br>Encoded + NXP AN10922 diversification                         |  ✅  |  ✅  |  ✅* |
| Mifare Desfire `EV1` with `Virtual SE`<br>Encoded + custom diversification                              |  ✅  |  ✅  |  ✅* |
| Mifare Desfire `EV1` with `Physical SE`<br>Encoded + any diversification                                |  ✅**|  ✅  |  ✅* |
| Mifare Desfire `EV1` with `Virtual SE`<br>(CIMS/AGENT Military grade)<br>Random UID + Encoded + any Div |  ✅  |  ✅  |  ❌  |
| Mifare Desfire `EV1` with `Physical SE`<br>(CIMS/AGENT Military grade)<br>Random UID + Encoded + any Div|  ✅**| ✅***|  ❌  |
| Mifare Desfire `EV2/EV3` with `Virtual SE`<br>AES Encoded data                                          |  ✅  |  ✅  |  ✅  |
| Mifare Desfire `EV2/EV3` with `Virtual SE`<br>Encoded + any diversification                             |  ✅  |  ✅  |  ✅* |
| Mifare Desfire `EV2/EV3` with `Physical SE`<br>Encoded + any diversification                            |  ✅**| ✅***|  ✅* |


HID : By default supported in all HID modes `CCID`, HID `Wedge` and HID Wedge `Custom Report` with `prestrokes` and `poststrokes`

<br>`EV1` : Only on EV1 1k-4K or EV1 emulated on EV2/EV3, and JCOP3
<br>`EV2/EV3` : Pure EV2/EV3 card without EV1 emulation
<br>`Virtual SE` : With keys provided through software and emulated secure element (PICC authentication)
<br>`Physical SE` : With a SE on chip or a SAM (mutual authentication)

<br>\*     : Available in `CCID` mode, and WEDGE/CustomReports mode with HID diversification method (UID+Key+AID), keys stored in the integrated Secure Element (chip)
<br>\*\*   : Only available with keys stored on a SAM an external SAM reader connected via USB
<br>\*\*\* : Keys stored on a SAM in the integrated UCM108 SAM reader


✅ supported · — not applicable for that reader. Wedge modes are pre-configured on the device, so the
`RfidConfig` is ignored (any decoding is done inside the module).

### 7.2 Reader family × context passed to `listen(...)`

| Reader family | Builder | Minimum argument for `listen(...)` |
|---|---|---|
| NFC | `RfidCommunicationBuilder.nfc()` | `ComponentActivity` |
| ASK | `RfidCommunicationBuilder.ask()` | `Context` |
| HID CCID | `RfidCommunicationBuilder.hid()` | `Context` |
| HID wedge | `RfidCommunicationBuilder.hid(useWedge = true)` | `LifecycleOwner` |
| Generic wedge | `RfidCommunicationBuilder.wedge()` | `LifecycleOwner` |

> An `AppCompatActivity` is a `Context`, a `LifecycleOwner` **and** a `ComponentActivity`, so passing
> the Activity (`listen(this)`) works for every reader family — which is what this sample does.

### 7.3 Log levels

| Level | Output |
|---|---|
| `RfidLogLevel.OFF` | Nothing |
| `RfidLogLevel.DEBUG` *(default)* | Every step, without raw frames |
| `RfidLogLevel.VERBOSE` | DEBUG plus the raw APDU / PC-SC frames (troubleshooting only) |

Cryptographic keys are never logged, whatever the level.

---

## 8. Error handling

`listen()` never crashes your app; it emits typed failures as `RfidException`:

| `RfidExceptionType` | Meaning |
|---|---|
| `NO_BADGE` | No card presented yet (keep waiting) |
| `LICENSE_DENIED` | No valid license, or the license does not authorize this reader |
| `MODULE_MISSING` | The hardware module dependency is not on the classpath |
| `READ_ERROR` | A card was present but could not be read/decoded |
| `NO_VALID_CONFIGURATION` / `INVALID_CONTEXT` | Misconfiguration |

---

## 9. Project layout

```
app/src/main/
├── assets/
│   └── license-config.json          ← your trial license (git-ignored, you add it)
├── java/fr/coppernic/sample/rfidsupport/
│   ├── MainActivity.kt              ← the integration (startListening) + UI glue
│   └── RfidConfigCatalog.kt         ← ready-to-use RfidConfig examples (copy-pasteable)
└── res/layout/activity_main.xml     ← the demo screen
```

---

## 10. Support

For a trial license, the latest library version, or integration help, contact your Coppernic
representative.

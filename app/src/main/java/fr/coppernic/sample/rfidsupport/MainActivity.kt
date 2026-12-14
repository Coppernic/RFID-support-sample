package fr.coppernic.sample.rfidsupport

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import fr.coppernic.lib.rfid.RfidCommunication
import fr.coppernic.lib.rfid.RfidCommunicationBuilder
import fr.coppernic.lib.rfid.RfidSource
import fr.coppernic.lib.rfid.core.configs.RfidConfig
import fr.coppernic.lib.rfid.core.log.RfidLogLevel
import fr.coppernic.lib.rfid.core.model.Badge
import fr.coppernic.lib.rfid.core.model.RfidException
import fr.coppernic.lib.rfid.core.model.RfidExceptionType
import fr.coppernic.lib.rfid.core.model.TagComType
import fr.coppernic.lib.rfid.core.utils.RfidTagUtility
import fr.coppernic.sample.rfidsupport.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Single-screen demonstration of the Coppernic rfid-support library.
 *
 * Pick a reader (a [RfidSource]) and a configuration, then read a card. The integration itself is
 * five calls — see [start]. The configurations come from [RfidConfigCatalog] (every example there is
 * directly usable and copy-pasteable); the code preview shows the exact reference being used.
 *
 * The trial license is read from `assets/license-config.json` (provided by Coppernic separately).
 * Without a valid license every reader is denied and `listen()` emits a `LICENSE_DENIED` failure.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    /** The running read loop, if any. Cancelled on stop and in onStop() so the reader is released. */
    private var listenJob: Job? = null

    /** The reader currently built, kept so key events can be forwarded in wedge mode. */
    private var rfidCom: RfidCommunication? = null

    /** Raw bytes of the trial license, or null if the license asset is missing. */
    private val license: ByteArray? by lazy {
        runCatching { assets.open(LICENSE_ASSET).use { it.readBytes() } }.getOrNull()
    }

    /**
     * The catalog configurations the user can pick, keyed by their `RfidConfigCatalog.<name>`. The key
     * is the exact property name, so the code preview can show the same reference the sample uses.
     */
    private val configs: Map<String, RfidConfig> = linkedMapOf(
        "nfcNdef" to RfidConfigCatalog.nfcNdef,
        "uidOnly" to RfidConfigCatalog.uidOnly,
        "mifareClassicUidOnly" to RfidConfigCatalog.mifareClassicUidOnly,
        "mifareClassicEncoded" to RfidConfigCatalog.mifareClassicEncoded,
        "mifareDesfireUidOnly" to RfidConfigCatalog.mifareDesfireUidOnly,
        "mifareDesfireNoDiversification" to RfidConfigCatalog.mifareDesfireNoDiversification,
        "mifareDesfireDiversified" to RfidConfigCatalog.mifareDesfireDiversified,
        "mifareDesfirePhysicalSam" to RfidConfigCatalog.mifareDesfirePhysicalSam,
        "mifareDesfireVirtualSam" to RfidConfigCatalog.mifareDesfireVirtualSam,
        "mifareDesfireHidSecureElement" to RfidConfigCatalog.mifareDesfireHidSecureElement,
        "wedge" to RfidConfigCatalog.wedge,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // The reader list is the library's own RfidSource enum; the config list is the catalog.
        binding.spinnerReader.adapter = adapterOf(RfidSource.values().map { it.name })
        binding.spinnerConfig.adapter = adapterOf(configs.keys.toList())

        val refresh = onSelect { updateCodePreview() }
        binding.spinnerReader.onItemSelectedListener = refresh
        binding.spinnerConfig.onItemSelectedListener = refresh

        binding.btnStartStop.setOnClickListener { if (listenJob == null) start() else stop() }

        if (license == null) binding.tvStatus.text = getString(R.string.license_missing)
    }

    override fun onStop() {
        super.onStop()
        // Always release the reader when the screen leaves the foreground, otherwise it stays powered
        // and drains the battery.
        stop()
    }

    /** Wedge readers deliver the card data as key strokes: forward them. Harmless for other families. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        rfidCom?.onKeyDown(event)
        return super.onKeyDown(keyCode, event)
    }

    // --- The integration -------------------------------------------------------------------------

    /**
     * Builds a reader for the selected [RfidSource] and starts the read loop. The whole integration:
     * 1. pick the reader:   RfidCommunicationBuilder.nfc() / .ask() / .hid() / .wedge()
     * 2. unlock it:         .setLicense(license)
     * 3. choose logs:       .setLogLevel(...)
     * 4. what to read:      .setConfigurations(config)
     * 5. build and listen:  .build().listen(activity).collect { ... }
     */
    private fun start() {
        val communication = newBuilder(selectedSource())
            .apply { license?.let { setLicense(it) } }                      // without a license, every reader is denied
            .setLogLevel(RfidLogLevel.DEBUG)                                // DEBUG = steps, VERBOSE = + raw frames, OFF = nothing
            .setConfigurations(selectedConfig())                            // the card configuration the user picked
            .build()
        rfidCom = communication

        binding.tvStatus.text = getString(R.string.status_scanning)
        binding.btnStartStop.text = getString(R.string.stop)

        // listen(this) accepts the Activity as Context / Activity / LifecycleOwner: valid everywhere.
        listenJob = lifecycleScope.launch(Dispatchers.IO) {
            communication.listen(this@MainActivity).collect { result ->
                withContext(Dispatchers.Main) { onReadResult(result) }
            }
        }
    }

    private fun stop() {
        listenJob?.cancel()
        listenJob = null
        rfidCom = null
        binding.btnStartStop.text = getString(R.string.start)
    }

    /** Creates the builder for a reader source. This is the only place that maps a source to a factory. */
    private fun newBuilder(source: RfidSource): RfidCommunicationBuilder = when (source) {
        RfidSource.NFC -> RfidCommunicationBuilder.nfc()
        RfidSource.ASK -> RfidCommunicationBuilder.ask()
        RfidSource.HID_CCID -> RfidCommunicationBuilder.hid()
        RfidSource.HID_WEDGE -> RfidCommunicationBuilder.hid(useWedge = true)
        RfidSource.GENERIC_WEDGE -> RfidCommunicationBuilder.wedge()
    }

    /** Renders one emission of the badge flow: a decoded badge, or a typed failure. */
    @SuppressLint("SetTextI18n")
    private fun onReadResult(result: Result<Badge>) {
        result.fold(
            onSuccess = { badge -> binding.tvStatus.text = describeBadge(badge) },
            onFailure = { error ->
                binding.tvStatus.text = when ((error as? RfidException)?.type) {
                    RfidExceptionType.NO_BADGE -> getString(R.string.status_waiting_badge)
                    RfidExceptionType.LICENSE_DENIED -> "License denied for this reader.\n\n${error.message}"
                    RfidExceptionType.MODULE_MISSING -> "Reader module missing.\n\n${error.message}"
                    else -> "Error: ${error.localizedMessage ?: error}"
                }
            },
        )
    }

    /** Builds a readable description of a decoded badge (type, UID and decoded data if any). */
    private fun describeBadge(badge: Badge): String {
        val type = when {
            RfidTagUtility.isRandomID(badge.tag.raw) -> "Mifare DESFire (Random UID)"
            badge.tag.com == TagComType.MifareDesfire.value -> "Mifare DESFire"
            badge.tag.com == TagComType.MifareClassic.value -> "Mifare Classic"
            badge.tag.com == TagComType.NFC.value -> "ISO 14443-A / NFC"
            else -> "Unknown"
        }
        return buildString {
            appendLine("Card type : $type")
            appendLine("UID       : ${badge.uid}")
            if (badge.data != null) appendLine("Data      : ${badge.data}")
        }.trimEnd()
    }

    /** Shows the builder chain for the current reader + configuration selection. */
    private fun updateCodePreview() {
        binding.tvCodePreview.text = buildString {
            append(builderCall(selectedSource()))
            append("\n    .setLicense(license)")
            append("\n    .setLogLevel(RfidLogLevel.DEBUG)")
            append("\n    .setConfigurations(RfidConfigCatalog.${selectedConfigName()})")
            append("\n    .build()")
            append("\n    .listen(this)")
            append("\n    .collect { result -> /* Result<Badge> */ }")
        }
    }

    private fun builderCall(source: RfidSource): String = when (source) {
        RfidSource.NFC -> "RfidCommunicationBuilder.nfc()"
        RfidSource.ASK -> "RfidCommunicationBuilder.ask()"
        RfidSource.HID_CCID -> "RfidCommunicationBuilder.hid()"
        RfidSource.HID_WEDGE -> "RfidCommunicationBuilder.hid(useWedge = true)"
        RfidSource.GENERIC_WEDGE -> "RfidCommunicationBuilder.wedge()"
    }

    private fun selectedSource(): RfidSource = RfidSource.values()[binding.spinnerReader.selectedItemPosition]

    private fun selectedConfigName(): String = configs.keys.toList()[binding.spinnerConfig.selectedItemPosition]

    private fun selectedConfig(): RfidConfig = configs.getValue(selectedConfigName())

    private fun adapterOf(items: List<String>): ArrayAdapter<String> =
        ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)

    private fun onSelect(action: () -> Unit) = object : AdapterView.OnItemSelectedListener {
        override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = action()
        override fun onNothingSelected(parent: AdapterView<*>?) = Unit
    }

    private companion object {
        const val LICENSE_ASSET = "copperaccess-config.json"
    }
}

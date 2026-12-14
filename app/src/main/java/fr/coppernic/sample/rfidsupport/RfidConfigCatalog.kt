package fr.coppernic.sample.rfidsupport

import fr.coppernic.lib.rfid.core.configs.MifareClassicConfig
import fr.coppernic.lib.rfid.core.configs.MifareDesfireConfig
import fr.coppernic.lib.rfid.core.configs.NfcNdefConfig
import fr.coppernic.lib.rfid.core.configs.RfidConfig
import fr.coppernic.lib.rfid.core.configs.SecureElementConfig
import fr.coppernic.lib.rfid.core.configs.WedgeConfig

/**
 * Ready-to-use [RfidConfig] examples. Each one is directly usable and meant to be copy-pasted into
 * your own `setConfigurations(...)` call — just replace the random, illustrative keys / AIDs / sectors
 * below with your real card parameters. None of these values will unlock a real card as-is.
 *
 * There is no reader list here on purpose: the same configurations apply across reader families (NFC,
 * ASK, HID), with a few reader-specific options noted in the comments. The reader is chosen in
 * [MainActivity].
 */
object RfidConfigCatalog {

    // --- Random, illustrative secrets. Replace with your own card parameters. ---------------------

    /** Example 16-byte (AES-128) DESFire key, as 32 hex characters. */
    private const val PICC_KEY = "00112233445566778899AABBCCDDEEFF"

    /** Example 3-byte DESFire application id (AID), MSB first. */
    private const val AID = "A1B2C3"

    /** Example 6-byte Mifare Classic sector key, as 12 hex characters. */
    private const val CLASSIC_KEY = "A0A1A2A3A4A5"

    /** Example host key used to authenticate on a physical SAM module. */
    private const val SAM_ACCESS_KEY = "0F1E2D3C4B5A69788796A5B4C3D2E1F0"

    /** Example non-diversified key used to read the real UID of a Random-UID card (virtual SAM). */
    private const val NO_DIV_KEY = "0123456789ABCDEF0123456789ABCDEF"

    /** Example HID Secure Element object identifier (3 hex bytes) pointing at a stored key. */
    private const val SE_KEY_OID = "0300F0"

    // --- Directly usable configurations -----------------------------------------------------------

    /** NFC NDEF message + UID. */
    val nfcNdef = NfcNdefConfig()

    /** UID (CSN) only. */
    val uidOnly = NfcNdefConfig(onlyReadUid = true)

    /** Mifare Classic — UID only (not encoded). */
    val mifareClassicUidOnly = MifareClassicConfig(onlyReadUid = true)

    /** Mifare Classic — read an encoded sector/block with a key. */
    val mifareClassicEncoded = MifareClassicConfig(
        onlyReadUid = false,
        mifareClassicSectorNumber = 1,
        mifareClassicBlockNumber = 0,
        mifareClassicAccessKey = CLASSIC_KEY,
        mifareClassicKeyType = 'A',
    )

    /** Mifare DESFire — UID only. */
    val mifareDesfireUidOnly = MifareDesfireConfig(onlyReadUid = true)

    /** Mifare DESFire — plain key, no diversification (`diversifier = null`). */
    val mifareDesfireNoDiversification = MifareDesfireConfig(
        onlyReadUid = false,
        piccAccessKey = PICC_KEY,
        applicationID = AID,
        fileNumber = 0,
        piccKeyNumber = 1,
        diversifier = null,
        dataSize = 8,
        commMode = "03", // 03 = ENCIPHERED
    )

    /** Mifare DESFire — diversified key (`diversifier = ""` → default NXP AN10922). */
    val mifareDesfireDiversified = MifareDesfireConfig(
        onlyReadUid = false,
        piccAccessKey = PICC_KEY,
        applicationID = AID,
        fileNumber = 0,
        piccKeyNumber = 1,
        diversifier = "",
        reverseAID = false,
        dataSize = 8,
    )

    /**
     * Mifare DESFire — physical SAM: the PICC key lives in the SAM module and never leaves it, so no
     * clear `piccAccessKey` is given. Typical ASK (ParagonId) secure configuration.
     */
    val mifareDesfirePhysicalSam = MifareDesfireConfig(
        onlyReadUid = false,
        applicationID = AID,
        fileNumber = 0,
        piccKeyNumber = 1,
        diversifier = "",
        secureElementConfig = SecureElementConfig(
            samSlot = 1,
            samAccessKey = SAM_ACCESS_KEY,
            samKeyNumberForPicc = 6,
            samKeyVersionForPicc = 0,
            samKeyNumberForSam = 1,
            samKeyVersionForSam = 0,
        ),
    )

    /**
     * Mifare DESFire — virtual (software) SAM for a Random-UID card (NFC and ASK). No physical SAM
     * slot: the non-diversified key reads the real UID so the diversified key can be computed in
     * software.
     */
    val mifareDesfireVirtualSam = MifareDesfireConfig(
        onlyReadUid = false,
        piccAccessKey = PICC_KEY,
        applicationID = AID,
        fileNumber = 1,
        piccKeyNumber = 1,
        diversifier = "[UID][AID][KEY]",
        secureElementConfig = SecureElementConfig(
            noDivPiccAccessKey = NO_DIV_KEY,
            noDivPiccKeyNumber = 8,
        ),
    )

    /** Mifare DESFire — key stored in the HID Secure Element, addressed by its object id. */
    val mifareDesfireHidSecureElement = MifareDesfireConfig(
        onlyReadUid = false,
        applicationID = AID,
        fileNumber = 0,
        piccKeyNumber = 1,
        diversifier = "",
        secureElementConfig = SecureElementConfig(
            authKeyOID = SE_KEY_OID,
        ),
    )

    /** Wedge — frame the data with start/end delimiters (generic wedge; ignored by pre-configured modules). */
    val wedge = WedgeConfig(prestrokes = "START", poststrokes = "END")
}

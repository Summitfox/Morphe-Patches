package app.template.patches.paperio2

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.fingerprint
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.rawResourcePatch

private const val BILLING_CLIENT_IMPL = "Lcom/android/billingclient/api/BillingClientImpl;"
private const val HELPER_CLASS = "Lapp/template/extension/paperio2/FreeStoreHelper;"

internal val launchBillingFlowFingerprint = fingerprint {
    returns("Lcom/android/billingclient/api/BillingResult;")
    parameters("Landroid/app/Activity;", "Lcom/android/billingclient/api/BillingFlowParams;")
    custom { method, classDef ->
        classDef.type == BILLING_CLIENT_IMPL && method.name == "launchBillingFlow"
    }
}

internal val consumeAsyncFingerprint = fingerprint {
    returns("V")
    parameters(
        "Lcom/android/billingclient/api/ConsumeParams;",
        "Lcom/android/billingclient/api/ConsumeResponseListener;",
    )
    custom { method, classDef ->
        classDef.type == BILLING_CLIENT_IMPL && method.name == "consumeAsync"
    }
}

internal val acknowledgePurchaseFingerprint = fingerprint {
    returns("V")
    parameters(
        "Lcom/android/billingclient/api/AcknowledgePurchaseParams;",
        "Lcom/android/billingclient/api/AcknowledgePurchaseResponseListener;",
    )
    custom { method, classDef ->
        classDef.type == BILLING_CLIENT_IMPL && method.name == "acknowledgePurchase"
    }
}

internal val queryPurchasesAsyncFingerprint = fingerprint {
    returns("V")
    parameters(
        "Lcom/android/billingclient/api/QueryPurchasesParams;",
        "Lcom/android/billingclient/api/PurchasesResponseListener;",
    )
    custom { method, classDef ->
        classDef.type == BILLING_CLIENT_IMPL && method.name == "queryPurchasesAsync"
    }
}

internal val getNetworkConnectivityFingerprint = fingerprint {
    returns("I")
    parameters()
    custom { method, classDef ->
        classDef.type == "Lcom/unity3d/player/UnityPlayer;" && method.name == "getNetworkConnectivity"
    }
}

internal val networkMonitorStartFingerprint = fingerprint {
    returns("V")
    parameters(
        "Landroid/content/Context;",
        "Lcom/voodoo/sauce/core/net/NetworkMonitor\$NetworkListener;",
    )
    custom { method, classDef ->
        classDef.type == "Lcom/voodoo/sauce/core/net/NetworkMonitor;" && method.name == "start"
    }
}

internal val hasValidatedInternetFingerprint = fingerprint {
    returns("Z")
    parameters("Landroid/net/NetworkCapabilities;")
    custom { method, classDef ->
        classDef.type == "Lcom/voodoo/sauce/core/net/NetworkMonitor;" && method.name == "hasValidatedInternet"
    }
}

private val blockIapValidationPatch = rawResourcePatch {
    execute {
        val metadataFile = get("assets/bin/Data/Managed/Metadata/global-metadata.dat")
        if (!metadataFile.exists()) {
            throw PatchException("Could not find global-metadata.dat in APK.")
        }

        val replacementsMap = mapOf(
            "iap-validation-api" to "000-validation-api",
            "one.one.one.one" to "000.000.000.000",
            "captive.apple.com" to "0000000.apple.com",
        )

        val bytes = metadataFile.readBytes()
        var totalReplacements = 0

        for ((from, to) in replacementsMap) {
            val target = from.toByteArray(Charsets.US_ASCII)
            val replacement = to.toByteArray(Charsets.US_ASCII)
            var i = 0
            while (i <= bytes.size - target.size) {
                var match = true
                for (j in target.indices) {
                    if (bytes[i + j] != target[j]) {
                        match = false
                        break
                    }
                }
                if (match) {
                    System.arraycopy(replacement, 0, bytes, i, replacement.size)
                    totalReplacements++
                    i += target.size
                } else {
                    i++
                }
            }
        }

        if (totalReplacements == 0) {
            throw PatchException("Could not find target validation URLs in global-metadata.dat.")
        }

        metadataFile.writeBytes(bytes)
    }
}

@Suppress("unused")
val paperIoFreeStorePatch = bytecodePatch(
    name = "Free Store",
    description = "Bypasses Google Play Billing for Paper.io 2.",
) {
    compatibleWith(
        Compatibility(
            name = "Paper.io 2",
            packageName = "io.voodoo.paper2",
            targets = listOf(
                AppTarget(
                    version = "4.43.0",
                ),
            ),
        ),
    )
    extendWith("extensions/extension.mpe")
    dependsOn(blockIapValidationPatch)

    execute {
        launchBillingFlowFingerprint.method.addInstructions(
            0,
            """
                invoke-static {p0, p1, p2}, $HELPER_CLASS->handleLaunchBillingFlow(Ljava/lang/Object;Landroid/app/Activity;Ljava/lang/Object;)Ljava/lang/Object;
                move-result-object v0
                check-cast v0, Lcom/android/billingclient/api/BillingResult;
                return-object v0
            """,
        )

        consumeAsyncFingerprint.method.addInstructions(
            0,
            """
                invoke-static {p0, p1, p2}, $HELPER_CLASS->handleConsumeAsync(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V
                return-void
            """,
        )

        acknowledgePurchaseFingerprint.method.addInstructions(
            0,
            """
                invoke-static {p0, p1, p2}, $HELPER_CLASS->handleAcknowledgePurchase(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V
                return-void
            """,
        )

        queryPurchasesAsyncFingerprint.method.addInstructions(
            0,
            """
                invoke-static {p0, p1, p2}, $HELPER_CLASS->handleQueryPurchasesAsync(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V
                return-void
            """,
        )

        getNetworkConnectivityFingerprint.method.addInstructions(
            0,
            """
                invoke-static {}, $HELPER_CLASS->shouldSpoofOffline()Z
                move-result v0
                if-eqz v0, :normal_connectivity
                const/4 v0, 0x0
                return v0
                :normal_connectivity
                nop
            """,
        )

        networkMonitorStartFingerprint.method.addInstructions(
            0,
            """
                invoke-static {p2}, $HELPER_CLASS->registerVoodooNetworkListener(Ljava/lang/Object;)V
            """,
        )

        hasValidatedInternetFingerprint.method.addInstructions(
            0,
            """
                invoke-static {}, $HELPER_CLASS->shouldSpoofOffline()Z
                move-result v0
                if-eqz v0, :normal_validated
                const/4 v0, 0x0
                return v0
                :normal_validated
                nop
            """,
        )
    }
}
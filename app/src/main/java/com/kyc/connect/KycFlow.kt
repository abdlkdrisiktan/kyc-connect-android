package com.kyc.connect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.nfc.NfcAdapter
import android.provider.Settings
import android.util.Base64
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.jmrtd.lds.icao.MRZInfo
import org.json.JSONObject
import tr.com.havelsan.id_verification.Agent
import tr.com.havelsan.id_verification.document.detector.DocumentAutoRecognitionResult
import tr.com.havelsan.id_verification.document.detector.DocumentType
import tr.com.havelsan.id_verification.exceptions.NFCAdapterException
import tr.com.havelsan.id_verification.mlkit.camera.CameraSourceXPreview
import tr.com.havelsan.id_verification.mlkit.model.IdentityCard
import tr.com.havelsan.id_verification.mlkit.util.GraphicOverlay
import tr.com.havelsan.id_verification.model.config.DocumentAutoDetectConfig
import tr.com.havelsan.id_verification.model.config.DocumentCaptureMode
import tr.com.havelsan.id_verification.model.config.DocumentImageResolution
import tr.com.havelsan.id_verification.model.config.NfcReadCallback
import tr.com.havelsan.id_verification.model.config.NfcReadConfig
import tr.com.havelsan.id_verification.model.config.NfcReadStep
import tr.com.havelsan.id_verification.model.config.PassiveAuth
import tr.com.havelsan.id_verification.util.StateCallback
import java.io.ByteArrayOutputStream

private const val NFC_REQUEST_CODE = 1001

/** The user picks the document, then step 1 reads the MRZ with the camera, step 2 reads the chip over NFC. */
@Composable
fun KycFlow(
    nfcIntent: Intent?,
    onNfcIntentHandled: () -> Unit,
    onFinished: (success: Boolean, identity: JSONObject?) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The MRZ is identity data: kept in memory only, never saved or sent.
    var mrz by remember { mutableStateOf<MRZInfo?>(null) }
    var documentType by remember { mutableStateOf<DocumentType?>(null) }
    BackHandler(onBack = onCancel)

    val currentType = documentType
    val currentMrz = mrz
    if (currentType == null) {
        DocumentTypeStep(onSelected = { documentType = it }, onCancel = onCancel, modifier = modifier)
    } else if (currentMrz == null) {
        DocumentScanStep(
            documentType = currentType,
            onMrzRead = { mrz = it },
            onCancel = onCancel,
            modifier = modifier,
        )
    } else {
        NfcReadStepScreen(
            documentType = currentType,
            mrz = currentMrz,
            nfcIntent = nfcIntent,
            onNfcIntentHandled = onNfcIntentHandled,
            onSuccess = { onFinished(true, it) },
            onGiveUp = { onFinished(false, null) },
            onRescan = { mrz = null },
            modifier = modifier,
        )
    }
}

/** The fields shown in the demo. The national ID number is masked before it leaves the phone. */
private fun IdentityCard.toJson(documentType: DocumentType): JSONObject {
    val person = personDetails
    return JSONObject()
        .put("documentType", if (documentType == DocumentType.PASSPORT) "Pasaport" else "Kimlik kartı")
        .put("name", person?.name)
        .put("surname", person?.surname)
        .put("personalNumber", person?.personalNumber?.let { "*".repeat((it.length - 4).coerceAtLeast(0)) + it.takeLast(4) })
        .put("documentNumber", person?.serialNumber)
        .put("birthDate", person?.birthDate)
        .put("expiryDate", person?.expiryDate)
        .put("gender", person?.gender)
        .put("nationality", person?.nationality)
        .put("photo", person?.faceImage?.toJpegBase64())
}

/** Scaled down to keep the request small. */
private fun Bitmap.toJpegBase64(): String {
    val targetWidth = minOf(width, 300)
    val scaled = Bitmap.createScaledBitmap(this, targetWidth, height * targetWidth / width, true)
    val output = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 85, output)
    return Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
}

/** Runs [onResume] and [onPause] with the activity, and [onLeave] when leaving the screen. */
@Composable
private fun ActivityLifecycle(onResume: () -> Unit, onPause: () -> Unit, onLeave: () -> Unit) {
    val activity = LocalActivity.current as ComponentActivity
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) onResume()
            if (event == Lifecycle.Event.ON_PAUSE) onPause()
        }
        activity.lifecycle.addObserver(observer)
        onDispose {
            activity.lifecycle.removeObserver(observer)
            onLeave()
        }
    }
}

@Composable
private fun DocumentTypeStep(
    onSelected: (DocumentType) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Hangi belge ile doğrulayacaksınız?", textAlign = TextAlign.Center)
        Button(onClick = { onSelected(DocumentType.ID_CARD_BACK) }) { Text("Kimlik kartı") }
        Button(onClick = { onSelected(DocumentType.PASSPORT) }) { Text("Pasaport") }
        OutlinedButton(onClick = onCancel) { Text("İptal") }
    }
}

@Composable
private fun DocumentScanStep(
    documentType: DocumentType,
    onMrzRead: (MRZInfo) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activity = LocalActivity.current as ComponentActivity
    val isPassport = documentType == DocumentType.PASSPORT
    var status by remember {
        mutableStateOf(
            if (isPassport) "Pasaportun fotoğraflı sayfasını gösterin"
            else "Kimliğin ARKA yüzünü gösterin"
        )
    }
    val currentOnMrzRead by rememberUpdatedState(onMrzRead)
    val overlay = remember { GraphicOverlay(activity, null) }
    val preview = remember {
        CameraSourceXPreview(activity, null).also {
            Agent.documentAutoDetection(
                activity,
                autoDetectConfig = DocumentAutoDetectConfig(
                    documentType = documentType,
                    isCropEnable = false,
                    isGraphicOverlayEnable = true,
                    customThreshold = if (isPassport) 5 else 4,
                    isGlareDetectionEnable = true,
                    resolution = DocumentImageResolution.ULTRA,
                    captureMode = DocumentCaptureMode.MAXIMIZE_QUALITY,
                    maxGlareRatio = 0.05,
                ),
                graphicOverlay = overlay,
                callback = object : StateCallback<DocumentAutoRecognitionResult?, Exception>() {
                    override fun onComplete(value: DocumentAutoRecognitionResult?) {
                        if (value == null) return
                        val result = value.mrzInfoData
                        activity.runOnUiThread {
                            if (result != null) currentOnMrzRead(result)
                            else status = "MRZ okunamadı. İptal edip tekrar deneyin."
                        }
                    }

                    override fun onError(value: Exception) {
                        activity.runOnUiThread { status = value.message ?: "Tarama hatası" }
                    }
                },
            )
        }
    }

    ActivityLifecycle(
        onResume = { Agent.startDocumentCamera(preview) },
        onPause = {},
        onLeave = { Agent.releaseDocumentCamera() },
    )

    Column(modifier = modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(status, textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp))
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { context ->
                FrameLayout(context).apply {
                    val params = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    )
                    addView(preview, params)
                    addView(overlay, params)
                }
            },
        )
        OutlinedButton(onClick = onCancel, modifier = Modifier.padding(16.dp)) { Text("İptal") }
    }
}

@Composable
private fun NfcReadStepScreen(
    documentType: DocumentType,
    mrz: MRZInfo,
    nfcIntent: Intent?,
    onNfcIntentHandled: () -> Unit,
    onSuccess: (JSONObject) -> Unit,
    onGiveUp: () -> Unit,
    onRescan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activity = LocalActivity.current as ComponentActivity
    val documentName = if (documentType == DocumentType.PASSPORT) "pasaport" else "kimlik"
    var status by remember { mutableStateOf("Telefonun arkasını $documentName üzerine dokundurun") }
    var reading by remember { mutableStateOf(false) }
    val currentOnSuccess by rememberUpdatedState(onSuccess)

    val adapter = remember { NfcAdapter.getDefaultAdapter(activity) }
    var nfcEnabled by remember { mutableStateOf(adapter?.isEnabled == true) }

    fun startNfc() {
        nfcEnabled = adapter?.isEnabled == true
        if (!nfcEnabled) return
        try {
            Agent.initializeNFCAdapter(activity)
            Agent.resumeNFCAdapter(activity, NFC_REQUEST_CODE)
        } catch (e: NFCAdapterException) {
            status = e.message ?: "NFC kullanılamıyor"
        }
    }

    ActivityLifecycle(
        onResume = { startNfc() },
        onPause = { runCatching { Agent.pauseNFC(activity) } },
        onLeave = { runCatching { Agent.pauseNFC(activity) } },
    )

    // NFC can also be switched from quick settings, which does not pause the activity.
    DisposableEffect(activity) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                nfcEnabled = adapter?.isEnabled == true
                if (activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) startNfc()
            }
        }
        ContextCompat.registerReceiver(
            activity,
            receiver,
            IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { activity.unregisterReceiver(receiver) }
    }

    LaunchedEffect(nfcIntent) {
        val intent = nfcIntent ?: return@LaunchedEffect
        onNfcIntentHandled()
        if (reading || !intent.hasExtra(NfcAdapter.EXTRA_TAG)) return@LaunchedEffect
        reading = true
        status = "Okunuyor, $documentName ve telefonu sabit tutun…"
        Agent.readDocumentChip(
            intent,
            activity,
            mrz,
            NfcReadConfig(passiveAuth = PassiveAuth.DEVICE),
            object : NfcReadCallback {
                override fun onProgress(step: NfcReadStep) {
                    status = when (step) {
                        NfcReadStep.READING_DATA -> "Çip okunuyor, sabit tutun…"
                        NfcReadStep.ACTIVE_AUTH, NfcReadStep.CHIP_AUTH -> "Çip doğrulanıyor, sabit tutun…"
                    }
                }

                override fun onSuccess(card: IdentityCard) {
                    currentOnSuccess(card.toJson(documentType))
                }

                override fun onError(error: NFCAdapterException) {
                    reading = false
                    status = "Okunamadı (${error.code}). Tekrar dokundurun."
                }
            },
        )
    }

    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when {
            adapter == null -> Text("Bu telefonda NFC yok.", textAlign = TextAlign.Center)
            !nfcEnabled -> {
                Text("Çipi okumak için NFC'yi açın.", textAlign = TextAlign.Center)
                Button(onClick = { activity.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }) {
                    Text("NFC ayarlarını aç")
                }
            }
            else -> Text(status, textAlign = TextAlign.Center)
        }
        if (reading) LinearProgressIndicator(Modifier.fillMaxWidth())
        Button(enabled = !reading, onClick = onRescan) { Text("MRZ'yi tekrar tara") }
        OutlinedButton(enabled = !reading, onClick = onGiveUp) { Text("Başarısız olarak bitir") }
    }
}

package com.kyc.connect

import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.kyc.connect.ui.theme.KYCConnectAndroidTheme
import kotlinx.coroutines.launch
import java.io.IOException

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KYCConnectAndroidTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    VerificationScreen(modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@Composable
private fun VerificationScreen(modifier: Modifier = Modifier) {
    var sessionUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var token by rememberSaveable { mutableStateOf<String?>(null) }
    var message by rememberSaveable { mutableStateOf("Bilgisayardaki QR kodu okutun.") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        val content = result.contents ?: return@rememberLauncherForActivityResult
        if (!isSessionUrl(content)) {
            message = "Bu QR bir doğrulama oturumu değil."
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            busy = true
            try {
                token = claimSession(content)
                sessionUrl = content
                // Show who is asking, so the user can reject a QR sent by someone else.
                message = "${Uri.parse(content).authority} için kimliğiniz doğrulanacak."
            } catch (e: IOException) {
                message = "Oturuma bağlanılamadı: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    fun startScan() {
        scanner.launch(
            ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt("QR kodu çerçeveye alın")
                .setBeepEnabled(false)
                .setOrientationLocked(false)
        )
    }

    val localNetwork = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startScan() else message = "Yerel ağ izni gerekiyor."
    }

    fun submit(url: String, success: Boolean) {
        scope.launch {
            busy = true
            try {
                sendResult(url, checkNotNull(token), success)
                sessionUrl = null
                message = "Sonuç gönderildi. Bilgisayardan devam edebilirsiniz."
            } catch (e: IOException) {
                message = "Sonuç gönderilemedi: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("KYC Connect", style = MaterialTheme.typography.headlineMedium)
        Text(message, textAlign = TextAlign.Center)

        val url = sessionUrl
        if (url == null) {
            Button(
                enabled = !busy,
                onClick = {
                    // API 37 = Android 17
                    if (Build.VERSION.SDK_INT >= 37) {
                        localNetwork.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                    } else {
                        startScan()
                    }
                },
            ) { Text("QR okut") }
        } else {
            // Placeholder for the real SDK steps.
            Button(enabled = !busy, onClick = { submit(url, true) }) { Text("Sahte: başarılı") }
            OutlinedButton(enabled = !busy, onClick = { submit(url, false) }) { Text("Sahte: başarısız") }
        }
    }
}

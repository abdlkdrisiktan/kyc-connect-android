package com.kyc.connect

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import org.json.JSONObject

private val LABELS = listOf(
    "documentType" to "Belge",
    "name" to "Ad",
    "surname" to "Soyad",
    "personalNumber" to "Kimlik no",
    "documentNumber" to "Belge no",
    "birthDate" to "Doğum tarihi",
    "expiryDate" to "Son geçerlilik",
    "gender" to "Cinsiyet",
    "nationality" to "Uyruk",
)

/** Shows what was sent to the server: the same fields as the web page. */
@Composable
fun IdentityResult(identity: JSONObject) {
    val photo = remember(identity) {
        val bytes = Base64.decode(identity.optString("photo"), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (photo != null) {
            Image(
                bitmap = photo,
                contentDescription = "Belgedeki fotoğraf",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.width(140.dp),
            )
        }
        for ((key, label) in LABELS) {
            val value = identity.optString(key)
            if (value.isEmpty()) continue
            Row(Modifier.fillMaxWidth()) {
                Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(120.dp))
                Text(value)
            }
        }
    }
}

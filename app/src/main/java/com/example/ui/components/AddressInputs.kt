package com.example.ui.components

import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.ui.designsystem.LiquidGlassIconButton
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

/** Microphone and QR buttons of the empty address bar. */
@Composable
fun VoiceAndScanButtons(onSpoken: (String) -> Unit, onScanned: (String) -> Unit) {
    val context = LocalContext.current
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onSpoken)
    }
    // The scanned text is only filled in, so the address is seen before it is opened.
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result -> result.contents?.let(onScanned) }

    LiquidGlassIconButton(
        icon = Icons.Rounded.Mic,
        contentDescription = "Voice search",
        onClick = {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            runCatching { voice.launch(intent) }
                .onFailure { Toast.makeText(context, "No voice input app on this phone", Toast.LENGTH_SHORT).show() }
        },
        iconSize = 20.dp,
    )
    LiquidGlassIconButton(
        icon = Icons.Rounded.QrCodeScanner,
        contentDescription = "Scan QR code",
        onClick = {
            scanner.launch(
                ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                    .setOrientationLocked(false).setBeepEnabled(false).setPrompt("Point at a QR code"),
            )
        },
        iconSize = 20.dp,
    )
}

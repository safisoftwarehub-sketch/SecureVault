package com.securevault.app.presentation.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.securevault.app.R
import com.securevault.app.presentation.components.NumericKeypad
import com.securevault.app.presentation.components.PinDots

/**
 * Two-step PIN creation: enter, then confirm. Used both for first-run setup
 * and for creating the decoy PIN in Settings (via [isDecoyMode]).
 */
@Composable
fun PinSetupScreen(
    isDecoyMode: Boolean = false,
    onPinConfirmed: (String) -> Unit
) {
    var firstEntry by remember { mutableStateOf<String?>(null) }
    var currentPin by remember { mutableStateOf("") }
    var mismatch by remember { mutableStateOf(false) }

    LaunchedEffect(currentPin) {
        if (currentPin.length == 6) {
            if (firstEntry == null) {
                firstEntry = currentPin
                currentPin = ""
            } else if (currentPin == firstEntry) {
                onPinConfirmed(currentPin)
            } else {
                mismatch = true
                firstEntry = null
                currentPin = ""
            }
        }
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = stringResource(if (firstEntry == null) R.string.setup_title else R.string.confirm_pin),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            if (firstEntry == null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.setup_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
            Spacer(Modifier.height(24.dp))
            PinDots(length = currentPin.length)

            if (mismatch) {
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.pin_mismatch), color = MaterialTheme.colorScheme.error)
            }

            Spacer(Modifier.height(32.dp))
            NumericKeypad(
                onDigit = { d -> if (currentPin.length < 6) currentPin += d },
                onBackspace = { if (currentPin.isNotEmpty()) currentPin = currentPin.dropLast(1) }
            )
        }
    }
}

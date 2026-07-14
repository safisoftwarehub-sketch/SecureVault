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
import kotlinx.coroutines.delay

@Composable
fun AuthScreen(
    state: AuthUiState.AwaitingPin,
    biometricAvailable: Boolean,
    onSubmitPin: (String) -> Unit,
    onBiometricTap: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var countdown by remember(state.lockedOutForSeconds) { mutableStateOf(state.lockedOutForSeconds ?: 0) }

    LaunchedEffect(state.lockedOutForSeconds) {
        countdown = state.lockedOutForSeconds ?: 0
        while (countdown > 0) {
            delay(1000)
            countdown--
        }
    }

    LaunchedEffect(pin) {
        if (pin.length == 6 && countdown == 0) {
            onSubmitPin(pin)
            pin = ""
        }
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(stringResource(R.string.enter_pin), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(24.dp))
            PinDots(length = pin.length)
            Spacer(Modifier.height(16.dp))

            when {
                countdown > 0 -> Text(
                    stringResource(R.string.too_many_attempts, countdown),
                    color = MaterialTheme.colorScheme.error
                )
                state.error != null -> Text(
                    stringResource(R.string.wrong_pin),
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(Modifier.height(32.dp))
            NumericKeypad(
                onDigit = { d -> if (pin.length < 6 && countdown == 0) pin += d },
                onBackspace = { if (pin.isNotEmpty()) pin = pin.dropLast(1) },
                onBiometric = if (biometricAvailable) onBiometricTap else null
            )
        }
    }
}

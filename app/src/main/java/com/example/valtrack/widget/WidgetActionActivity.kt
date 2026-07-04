package com.example.valtrack.widget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.valtrack.repository.ValtrackRepository
import com.example.valtrack.ui.theme.ValtrackTheme
import java.text.NumberFormat
import java.util.Locale

class WidgetActionActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val valueId = intent?.getStringExtra(EXTRA_VALUE_ID)
        if (valueId == null) {
            finish()
            return
        }

        val repository = ValtrackRepository.getInstance(applicationContext)

        setContent {
            ValtrackTheme {
                val trackedValues by repository.trackedValues.collectAsState()
                val targetValue = trackedValues.find { it.id == valueId }

                if (targetValue == null) {
                    LaunchedEffect(Unit) {
                        finish()
                    }
                    return@ValtrackTheme
                }

                var currentStep by remember { mutableStateOf(ActionStep.MENU) }
                var amountInput by remember { mutableStateOf("") }
                var isNegativeAdjustment by remember { mutableStateOf(false) }

                val currencyFormat = NumberFormat.getCurrencyInstance(Locale.getDefault())

                Dialog(
                    onDismissRequest = { finish() },
                    properties = DialogProperties(
                        dismissOnBackPress = true,
                        dismissOnClickOutside = true
                    )
                ) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        tonalElevation = 6.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(24.dp)
                                .fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = targetValue.name,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Current: ${currencyFormat.format(targetValue.currentValue)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(24.dp))

                            when (currentStep) {
                                ActionStep.MENU -> {
                                    Button(
                                        onClick = {
                                            currentStep = ActionStep.RESET_CONFIRM
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.errorContainer,
                                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    ) {
                                        Text("Reset Total to $0.00")
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))

                                    FilledTonalButton(
                                        onClick = { currentStep = ActionStep.MANUAL_ADJUST },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Add or Subtract Manually")
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))

                                    OutlinedButton(
                                        onClick = { currentStep = ActionStep.OVERRIDE },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Override Total")
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))

                                    TextButton(
                                        onClick = { finish() },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Close")
                                    }
                                }

                                ActionStep.RESET_CONFIRM -> {
                                    Text(
                                        text = "Reset Total?",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = "Are you sure you want to reset the running total for '${targetValue.name}' to $0.00? This action will log a reset adjustment.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(24.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = { currentStep = ActionStep.MENU }) {
                                            Text("Back")
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Button(
                                            onClick = {
                                                repository.resetValue(targetValue.id)
                                                finish()
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.error
                                            )
                                        ) {
                                            Text("Reset")
                                        }
                                    }
                                }

                                ActionStep.MANUAL_ADJUST -> {
                                    Text(
                                        text = "Add / Subtract Amount",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilterChip(
                                            selected = !isNegativeAdjustment,
                                            onClick = { isNegativeAdjustment = false },
                                            label = { Text("Add (+)") },
                                            modifier = Modifier.weight(1f)
                                        )
                                        FilterChip(
                                            selected = isNegativeAdjustment,
                                            onClick = { isNegativeAdjustment = true },
                                            label = { Text("Subtract (-)") },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))

                                    OutlinedTextField(
                                        value = amountInput,
                                        onValueChange = { amountInput = it },
                                        label = { Text("Amount ($)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(24.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = { currentStep = ActionStep.MENU }) {
                                            Text("Back")
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Button(
                                            onClick = {
                                                val value = amountInput.toDoubleOrNull()
                                                if (value != null) {
                                                    val multiplier = if (isNegativeAdjustment) -1.0 else 1.0
                                                    repository.adjustValueManually(targetValue.id, value * multiplier)
                                                    finish()
                                                }
                                            },
                                            enabled = amountInput.toDoubleOrNull() != null
                                        ) {
                                            Text("Apply")
                                        }
                                    }
                                }

                                ActionStep.OVERRIDE -> {
                                    Text(
                                        text = "Override Total Value",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))

                                    OutlinedTextField(
                                        value = amountInput,
                                        onValueChange = { amountInput = it },
                                        label = { Text("New Total ($)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(24.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = { currentStep = ActionStep.MENU }) {
                                            Text("Back")
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Button(
                                            onClick = {
                                                val value = amountInput.toDoubleOrNull()
                                                if (value != null) {
                                                    repository.overrideValue(targetValue.id, value)
                                                    finish()
                                                }
                                            },
                                            enabled = amountInput.toDoubleOrNull() != null
                                        ) {
                                            Text("Apply")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private enum class ActionStep {
        MENU,
        RESET_CONFIRM,
        MANUAL_ADJUST,
        OVERRIDE
    }

    companion object {
        const val EXTRA_VALUE_ID = "extra_value_id"
    }
}

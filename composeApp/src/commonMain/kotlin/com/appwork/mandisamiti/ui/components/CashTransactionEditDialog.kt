package com.appwork.mandisamiti.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.appwork.mandisamiti.domain.math.MandiMathEngine
import com.appwork.mandisamiti.domain.model.CashTransaction
import com.appwork.mandisamiti.domain.model.PaymentMode
import com.appwork.mandisamiti.ui.theme.MandiTextPrimary
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime

@Composable
fun CashTransactionEditDialog(
    transaction: CashTransaction,
    isSaving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (CashTransaction) -> Unit
) {
    var amountInput by remember(transaction) {
        mutableStateOf(MandiMathEngine.paisaToRupeesString(transaction.amountPaisa))
    }
    var paymentMode by remember(transaction) { mutableStateOf(transaction.paymentMode) }
    var dateInput by remember(transaction) {
        mutableStateOf(
            kotlinx.datetime.Instant.fromEpochMilliseconds(transaction.transactionDate)
                .toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()
        )
    }
    var remarksInput by remember(transaction) { mutableStateOf(transaction.remarks.orEmpty()) }
    var showPaymentModes by remember { mutableStateOf(false) }
    var validationError by remember(transaction) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text("पर्ची संशोधन", fontWeight = FontWeight.Bold, color = MandiTextPrimary)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = {
                        amountInput = it
                        validationError = null
                    },
                    label = { Text("राशि (₹)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Box {
                    OutlinedTextField(
                        value = paymentMode.name,
                        onValueChange = {},
                        readOnly = true,
                        enabled = !isSaving,
                        label = { Text("भुगतान का तरीका") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            TextButton(onClick = { showPaymentModes = true }, enabled = !isSaving) {
                                Text("बदलें")
                            }
                        }
                    )
                    DropdownMenu(
                        expanded = showPaymentModes,
                        onDismissRequest = { showPaymentModes = false }
                    ) {
                        PaymentMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(mode.name) },
                                onClick = {
                                    paymentMode = mode
                                    showPaymentModes = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = dateInput,
                    onValueChange = {
                        dateInput = it
                        validationError = null
                    },
                    label = { Text("तारीख (yyyy-MM-dd)") },
                    singleLine = true,
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = remarksInput,
                    onValueChange = { remarksInput = it },
                    label = { Text("विवरण / नोट") },
                    singleLine = true,
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth()
                )
                (validationError ?: error)?.let { message ->
                    Text(message, color = androidx.compose.material3.MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amountPaisa = parseRupeesToPaisa(amountInput)
                    if (amountPaisa == null) {
                        validationError = "सही और शून्य से अधिक राशि दर्ज करें।"
                        return@Button
                    }
                    val transactionDate = parseSlipDateEpochMillis(dateInput)
                    if (transactionDate == null) {
                        validationError = "तारीख yyyy-MM-dd प्रारूप में दर्ज करें।"
                        return@Button
                    }
                    validationError = null
                    onSave(
                        transaction.copy(
                            amountPaisa = amountPaisa,
                            paymentMode = paymentMode,
                            transactionDate = transactionDate,
                            remarks = remarksInput.trim().ifBlank { null },
                            updatedAt = Clock.System.now().toEpochMilliseconds(),
                            syncStatus = 0
                        )
                    )
                },
                enabled = !isSaving
            ) {
                Text(if (isSaving) "सहेज रहे हैं…" else "सुरक्षित करें")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("रद्द करें")
            }
        }
    )
}

internal fun parseRupeesToPaisa(input: String): Long? {
    val value = input.trim()
    val plainAmount = Regex("[0-9]+(?:\\.[0-9]{0,2})?").matches(value)
    val groupedAmount = Regex("[0-9]{1,2}(?:,[0-9]{2})*,[0-9]{3}(?:\\.[0-9]{0,2})?").matches(value)
    if (!plainAmount && !groupedAmount) return null

    val normalized = value.replace(",", "")
    val wholeText = normalized.substringBefore('.')
    val fractionText = normalized.substringAfter('.', "").padEnd(2, '0')
    val rupees = wholeText.toLongOrNull() ?: return null
    val paisa = fractionText.toLongOrNull() ?: 0L
    if (rupees > (Long.MAX_VALUE - paisa) / 100L) return null
    val totalPaisa = rupees * 100L + paisa
    return totalPaisa.takeIf { it > 0L }
}

internal fun parseSlipDateEpochMillis(input: String): Long? = runCatching {
    LocalDate.parse(input.trim())
        .atStartOfDayIn(TimeZone.currentSystemDefault())
        .toEpochMilliseconds()
}.getOrNull()

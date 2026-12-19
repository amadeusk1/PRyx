package com.amadeusk.liftlog.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.amadeusk.liftlog.R
import com.amadeusk.liftlog.util.InputRules
import java.time.LocalDate

@Composable
fun BodyWeightDialog(
    title: String,
    confirmButtonText: String,
    initialWeight: String,
    initialDate: String,
    useKg: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (weight: String, date: String) -> Unit
) {
    var weight by remember { mutableStateOf(initialWeight) }
    var date by remember { mutableStateOf(initialDate.ifBlank { LocalDate.now().toString() }) }

    val unitLabel = if (useKg) "kg" else "lb"
    val weightProblem = InputRules.checkBodyWeight(weight, useKg)
    val isWeightValid = weightProblem == null

    val canSave = InputRules.checkDate(date) == null && isWeightValid

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = { onConfirm(InputRules.normalizeDecimal(weight), date.trim()) }
            ) { Text(confirmButtonText) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = weight,
                    onValueChange = { weight = it },
                    label = { Text("Weight (${if (useKg) "kg" else "lb"})") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = weight.isNotBlank() && !isWeightValid,
                    supportingText = {
                        when {
                            weight.isBlank() -> Text("Required")
                            weightProblem == InputRules.Problem.NOT_A_NUMBER ->
                                Text(stringResource(R.string.input_error_not_number))
                            weightProblem == null -> Text("")
                            else -> Text(
                                stringResource(
                                    R.string.input_error_bw_range,
                                    InputRules.minBodyWeightDisplay(useKg),
                                    InputRules.maxBodyWeightDisplay(useKg),
                                    unitLabel
                                )
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    )
                )

                DateTextFieldWithCalendar(
                    label = "Date",
                    dateText = date,
                    onDateTextChange = { date = it },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    )
}


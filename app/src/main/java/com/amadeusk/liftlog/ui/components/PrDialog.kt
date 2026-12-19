package com.amadeusk.liftlog.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
fun PrDialog(
    title: String,
    confirmButtonText: String,
    initialExercise: String,
    initialWeight: String,
    initialReps: String,
    initialDate: String,
    useKg: Boolean,
    exerciseSuggestions: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (exercise: String, weightStr: String, repsStr: String, date: String) -> Unit
) {
    val coreLifts = listOf("Bench Press", "Squat", "Deadlift")
    val allSuggestions = (coreLifts + exerciseSuggestions).distinct()

    var selectedExercise by remember {
        mutableStateOf(if (initialExercise in allSuggestions) initialExercise else "")
    }

    var customExerciseText by remember {
        mutableStateOf(if (initialExercise in allSuggestions) "" else initialExercise)
    }

    var weightText by remember { mutableStateOf(initialWeight) }
    var repsText by remember { mutableStateOf(initialReps) }
    var dateText by remember { mutableStateOf(initialDate.ifBlank { LocalDate.now().toString() }) }

    var dropdownExpanded by remember { mutableStateOf(false) }

    val weightLabel = if (useKg) "Weight (kg)" else "Weight (lb)"

    val unitLabel = if (useKg) "kg" else "lb"
    val weightProblem = InputRules.checkLiftWeight(weightText, useKg)
    val repsProblem = InputRules.checkReps(repsText)
    val dateProblem = InputRules.checkDate(dateText)

    val isWeightValid = weightProblem == null
    val isRepsValid = repsProblem == null

    val canSave = dateProblem == null && isWeightValid && isRepsValid

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    val finalExercise =
                        if (customExerciseText.isNotBlank()) customExerciseText.trim()
                        else selectedExercise.trim()

                    onConfirm(
                        finalExercise,
                        InputRules.normalizeDecimal(weightText),
                        repsText.trim(),
                        dateText.trim()
                    )
                }
            ) { Text(confirmButtonText) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = selectedExercise,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Exercise (from list)") },
                        supportingText = { Text("Tap to pick a common or previous exercise") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { dropdownExpanded = true },
                        trailingIcon = {
                            IconButton(onClick = { dropdownExpanded = true }) {
                                Icon(
                                    Icons.Filled.ArrowDropDown,
                                    contentDescription = "Open exercise list"
                                )
                            }
                        }
                    )

                    DropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        allSuggestions.forEach { suggestion ->
                            DropdownMenuItem(
                                text = { Text(suggestion) },
                                onClick = {
                                    selectedExercise = suggestion
                                    dropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = customExerciseText,
                    onValueChange = { customExerciseText = it },
                    label = { Text("Or custom exercise") },
                    supportingText = { Text("Overrides list selection if filled") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it },
                    label = { Text(weightLabel) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = weightText.isNotBlank() && !isWeightValid,
                    supportingText = {
                        when {
                            weightText.isBlank() -> Text("Required")
                            weightProblem == InputRules.Problem.NOT_A_NUMBER ->
                                Text(stringResource(R.string.input_error_not_number))
                            weightProblem == InputRules.Problem.TOO_LOW ->
                                Text(stringResource(R.string.input_error_weight_low))
                            weightProblem == InputRules.Problem.TOO_HIGH ->
                                Text(
                                    stringResource(
                                        R.string.input_error_lift_high,
                                        InputRules.maxLiftDisplay(useKg),
                                        unitLabel
                                    )
                                )
                            else -> Text("")
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    )
                )

                OutlinedTextField(
                    value = repsText,
                    onValueChange = { repsText = it },
                    label = { Text("Reps") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = repsText.isNotBlank() && !isRepsValid,
                    supportingText = {
                        when {
                            repsText.isBlank() -> Text("Required")
                            !isRepsValid -> Text(stringResource(R.string.input_error_reps))
                            else -> Text("")
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next
                    )
                )

                DateTextFieldWithCalendar(
                    label = "Date",
                    dateText = dateText,
                    onDateTextChange = { dateText = it },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    )
}


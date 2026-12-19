package com.amadeusk.liftlog.ui.components

import android.app.DatePickerDialog
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.amadeusk.liftlog.R
import com.amadeusk.liftlog.util.InputRules
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun DateTextFieldWithCalendar(
    label: String,
    dateText: String,
    onDateTextChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val formatter = remember { DateTimeFormatter.ISO_LOCAL_DATE }

    val initialDate = remember(dateText) {
        runCatching { LocalDate.parse(dateText.trim(), formatter) }
            .getOrElse { LocalDate.now(ZoneId.systemDefault()) }
    }

    // Same rule as the dialogs' save buttons: valid YYYY-MM-DD and not in the future.
    val problem = remember(dateText) { InputRules.checkDate(dateText) }
    val isValid = dateText.isNotBlank() && problem == null

    OutlinedTextField(
        value = dateText,
        onValueChange = { onDateTextChange(it) },
        label = { Text(label) },
        modifier = modifier,
        singleLine = true,
        isError = dateText.isNotBlank() && !isValid,
        supportingText = {
            when {
                dateText.isBlank() -> Text("Required (YYYY-MM-DD)")
                problem == InputRules.Problem.FUTURE_DATE ->
                    Text(stringResource(R.string.input_error_future_date))
                !isValid -> Text(stringResource(R.string.input_error_bad_date))
                else -> Text("")
            }
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done
        ),
        trailingIcon = {
            IconButton(
                onClick = {
                    DatePickerDialog(
                        context,
                        { _, year, month, dayOfMonth ->
                            val picked = LocalDate.of(year, month + 1, dayOfMonth)
                            onDateTextChange(picked.format(formatter))
                        },
                        initialDate.year,
                        initialDate.monthValue - 1,
                        initialDate.dayOfMonth
                    ).apply {
                        // Future dates aren't allowed, so don't offer them
                        datePicker.maxDate = System.currentTimeMillis()
                    }.show()
                }
            ) {
                Icon(Icons.Filled.DateRange, contentDescription = "Pick date")
            }
        }
    )
}


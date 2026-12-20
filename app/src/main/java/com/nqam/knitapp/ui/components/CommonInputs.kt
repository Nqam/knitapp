package com.nqam.knitapp.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nqam.knitapp.domain.model.NecklineType
import com.nqam.knitapp.domain.model.WarningSeverity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DecimalInputField(
    label: String,
    value: Double,
    suffix: String,
    onValueChange: (Double) -> Unit,
    modifier: Modifier = Modifier,
    decimals: Int = 1,
    allowNegative: Boolean = false,
    warningSeverity: WarningSeverity? = null,
    onFocusChange: (Boolean) -> Unit = {},
) {
    val formatted = remember(value, decimals) {
        String.format(Locale.US, "%.${decimals}f", value).trimEnd('0').trimEnd('.')
            .let { if (it.isEmpty() || it == "-") "0" else it }
    }
    var text by remember { mutableStateOf(formatted) }
    var isFocused by remember { mutableStateOf(false) }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(value, isFocused) {
        if (!isFocused) {
            val parsed = text.replace(',', '.').toDoubleOrNull()
            if (parsed == null || kotlin.math.abs(parsed - value) > 0.001) {
                text = formatted
            }
        }
    }

    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            val clean = raw.replace(',', '.')
            text = clean
            clean.toDoubleOrNull()?.let { v ->
                if (allowNegative || v >= 0.0) onValueChange(v)
            }
        },
        label = { Text(label, maxLines = 1) },
        suffix = { Text(suffix) },
        isError = warningSeverity == WarningSeverity.WARNING || warningSeverity == WarningSeverity.ERROR,
        trailingIcon = when (warningSeverity) {
            WarningSeverity.WARNING, WarningSeverity.ERROR -> {
                { Icon(Icons.Default.WarningAmber, contentDescription = "Требует внимания", tint = MaterialTheme.colorScheme.error) }
            }
            WarningSeverity.INFO -> {
                { Icon(Icons.Default.Info, contentDescription = "Совет", tint = MaterialTheme.colorScheme.primary) }
            }
            null -> null
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
            .bringIntoViewRequester(bringIntoViewRequester)
            .onFocusChanged { focusState ->
                isFocused = focusState.isFocused
                onFocusChange(focusState.isFocused)
                if (focusState.isFocused) {
                    scope.launch {
                        delay(180)
                        bringIntoViewRequester.bringIntoView()
                    }
                }
            },
    )
}

@Composable
fun SwatchCalculatorDialog(
    onDismiss: () -> Unit,
    onApply: (stitchesPerCm: Double, rowsPerCm: Double) -> Unit,
) {
    var widthCm by remember { mutableStateOf("10") }
    var stitches by remember { mutableStateOf("22") }
    var heightCm by remember { mutableStateOf("10") }
    var rows by remember { mutableStateOf("30") }

    val w = widthCm.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
    val s = stitches.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
    val h = heightCm.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
    val r = rows.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }

    val pp = if (w != null && s != null) s / w else null
    val pr = if (h != null && r != null) r / h else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Калькулятор образца") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Введите размеры связанного и отпаренного образца, чтобы точно вычислить плотность в 1 см.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = stitches,
                        onValueChange = { stitches = it },
                        label = { Text("Петель в образце") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = widthCm,
                        onValueChange = { widthCm = it },
                        label = { Text("Ширина (см)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rows,
                        onValueChange = { rows = it },
                        label = { Text("Рядов в образце") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = heightCm,
                        onValueChange = { heightCm = it },
                        label = { Text("Высота (см)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(4.dp))
                if (pp != null && pr != null) {
                    Text(
                        text = "Плотность: ${String.format(Locale.US, "%.2f", pp)} п./см  ×  ${String.format(Locale.US, "%.2f", pr)} р./см",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = pp != null && pr != null,
                onClick = {
                    if (pp != null && pr != null) {
                        onApply(pp, pr)
                        onDismiss()
                    }
                },
            ) {
                Text("Применить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        },
    )
}

@Composable
fun NecklineMiniIcon(
    neckline: NecklineType,
    tint: Color,
    modifier: Modifier = Modifier.size(34.dp),
) {
    Canvas(modifier = modifier.padding(2.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            if (neckline == NecklineType.BOAT) {
                moveTo(w * 0.1f, h * 0.35f)
                lineTo(w * 0.22f, h * 0.25f)
                quadraticTo(w * 0.5f, h * 0.38f, w * 0.78f, h * 0.25f)
                lineTo(w * 0.9f, h * 0.35f)
            } else {
                moveTo(w * 0.1f, h * 0.35f)
                lineTo(w * 0.3f, h * 0.22f)
                when (neckline) {
                    NecklineType.ROUND -> {
                        cubicTo(w * 0.35f, h * 0.58f, w * 0.65f, h * 0.58f, w * 0.7f, h * 0.22f)
                    }
                    NecklineType.V_NECK -> {
                        lineTo(w * 0.5f, h * 0.68f)
                        lineTo(w * 0.7f, h * 0.22f)
                    }
                    NecklineType.SQUARE -> {
                        lineTo(w * 0.3f, h * 0.55f)
                        lineTo(w * 0.7f, h * 0.55f)
                        lineTo(w * 0.7f, h * 0.22f)
                    }
                    NecklineType.TURTLENECK -> {
                        lineTo(w * 0.34f, h * 0.08f)
                        lineTo(w * 0.66f, h * 0.08f)
                        lineTo(w * 0.7f, h * 0.22f)
                    }
                    NecklineType.BOAT -> Unit
                }
                lineTo(w * 0.9f, h * 0.35f)
            }
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

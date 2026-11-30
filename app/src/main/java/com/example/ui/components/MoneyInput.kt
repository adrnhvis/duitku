package com.example.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalSemanticColors

/**
 * VisualTransformation untuk menampilkan pemisah ribuan bertitik ala Rupiah
 * saat pengguna mengetik angka (contoh: "35000" -> "35.000"), tanpa mengubah state digit mentah.
 */
class ThousandSeparatorVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        if (digits.isEmpty()) {
            return TransformedText(AnnotatedString(""), OffsetMapping.Identity)
        }

        val formattedBuilder = StringBuilder()
        val originalToTransformed = IntArray(digits.length + 1)
        val transformedToOriginal = mutableListOf<Int>()

        var digitsRemaining = digits.length
        for (i in digits.indices) {
            originalToTransformed[i] = formattedBuilder.length
            formattedBuilder.append(digits[i])
            transformedToOriginal.add(i)
            digitsRemaining--
            if (digitsRemaining > 0 && digitsRemaining % 3 == 0) {
                formattedBuilder.append('.')
                transformedToOriginal.add(i + 1)
            }
        }
        originalToTransformed[digits.length] = formattedBuilder.length
        transformedToOriginal.add(digits.length)

        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                return originalToTransformed[offset.coerceIn(0, digits.length)]
            }

            override fun transformedToOriginal(offset: Int): Int {
                val safeOffset = offset.coerceIn(0, transformedToOriginal.lastIndex)
                return transformedToOriginal[safeOffset]
            }
        }

        return TransformedText(AnnotatedString(formattedBuilder.toString()), mapping)
    }
}

/**
 * Komponen input nominal Rupiah dengan pemisah ribuan otomatis saat mengetik,
 * keypad angka, dan font monospace tabular.
 */
@Composable
fun MoneyInput(
    valueDigits: String,
    onValueDigitsChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "0",
    isLarge: Boolean = false,
    isError: Boolean = false,
    supportingText: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    onDone: (() -> Unit)? = null
) {
    val sem = LocalSemanticColors.current
    val textSize = if (isLarge) 26.sp else 18.sp
    val prefixSize = if (isLarge) 20.sp else 16.sp

    OutlinedTextField(
        value = valueDigits,
        onValueChange = { raw ->
            onValueDigitsChange(raw.filter { it.isDigit() }.take(12))
        },
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (isLarge) 64.dp else 56.dp),
        label = label?.let { { Text(it, style = MaterialTheme.typography.labelLarge) } },
        placeholder = {
            Text(
                text = placeholder,
                style = TextStyle(
                    fontFamily = JetBrainsMono,
                    fontSize = textSize,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                modifier = if (isLarge) Modifier.fillMaxWidth() else Modifier,
                textAlign = if (isLarge) TextAlign.End else TextAlign.Start
            )
        },
        prefix = {
            Text(
                text = "Rp ",
                style = TextStyle(
                    fontFamily = JetBrainsMono,
                    fontSize = prefixSize,
                    fontWeight = FontWeight.Bold,
                    color = sem.mutedText,
                    fontFeatureSettings = "tnum"
                )
            )
        },
        supportingText = supportingText?.let { msg ->
            {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        isError = isError,
        textStyle = TextStyle(
            fontFamily = JetBrainsMono,
            fontSize = textSize,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum",
            textAlign = if (isLarge) TextAlign.End else TextAlign.Start
        ),
        visualTransformation = ThousandSeparatorVisualTransformation(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = imeAction
        ),
        keyboardActions = KeyboardActions(
            onDone = { onDone?.invoke() }
        ),
        shape = MaterialTheme.shapes.medium
    )
}

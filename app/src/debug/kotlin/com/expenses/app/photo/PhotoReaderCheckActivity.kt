package com.expenses.app.photo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.expenses.app.ExpensesApplication
import com.expenses.app.R
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space
import com.expenses.parser.MoneySigns
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Debug builds only (not in the design): checks [MlKitPhotoReader] for real. It draws a made-up pharmacy bill (the
 * design's sample words, dated yesterday; never a real bill), gets the reader ready (the model download through Play
 * services on first use), reads the drawing and shows what [ReceiptRules] makes of it, on screen only: nothing read is
 * logged or sent.
 *
 *     adb shell am start -n <application id>/com.expenses.app.photo.PhotoReaderCheckActivity
 */
class PhotoReaderCheckActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as ExpensesApplication).container
        val reader = container.photoReader
        reader.prepare()
        setContent {
            AppTheme(dark = true) {
                val readiness by reader.readiness.collectAsState()
                var attempt by remember { mutableIntStateOf(0) }
                var outcome by remember { mutableStateOf<Outcome?>(null) }
                LaunchedEffect(readiness, attempt) {
                    if (readiness != PhotoReadiness.Ready) return@LaunchedEffect
                    val file = withContext(Dispatchers.IO) { drawBill(File(cacheDir, DevicePhotoFiles.CACHE_FOLDER)) }
                    val result = reader.read(file)
                    outcome = Outcome(
                        result = result,
                        read = (result as? PhotoReadResult.Read)?.let { ReceiptRules.read(it.text, LocalDate.now()) },
                    )
                    withContext(Dispatchers.IO) { file.delete() }
                }
                CheckScreen(
                    readiness = readiness,
                    outcome = outcome,
                    onAgain = {
                        reader.prepare()
                        outcome = null
                        attempt += 1
                    },
                )
            }
        }
    }

    private class Outcome(val result: PhotoReadResult, val read: PhotoRead?)

    @Composable
    private fun CheckScreen(readiness: PhotoReadiness, outcome: Outcome?, onAgain: () -> Unit) {
        Column(
            Modifier.fillMaxSize().background(AppTheme.colors.bgCanvas).systemBarsPadding().padding(Space.s16)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Space.s12),
        ) {
            val style = AppTheme.type.bodyL
            AppText(stringResource(R.string.photo_check_title), style = AppTheme.type.headingM)
            AppText(stringResource(R.string.photo_check_note), style = style, color = AppTheme.colors.textSecondary)
            AppText(stringResource(R.string.photo_check_readiness, readiness.toString()), style = style)
            val none = stringResource(R.string.photo_check_none)
            if (outcome != null) {
                val result = outcome.result
                AppText(stringResource(R.string.photo_check_result, result::class.simpleName.orEmpty()), style = style)
                if (result is PhotoReadResult.Read) {
                    val labels = result.text.labels.joinToString { "${it.name} ${"%.2f".format(it.confidence)}" }.ifEmpty { none }
                    AppText(stringResource(R.string.photo_check_lines, result.text.lines.size, labels), style = style)
                    AppText(stringResource(R.string.photo_check_text, result.text.lines.joinToString(" | ") { it.text }), style = style)
                }
                outcome.read?.let { read ->
                    AppText(
                        stringResource(
                            R.string.photo_check_amount,
                            read.amountMinor?.let { formatMoney(it, read.billCurrency ?: MoneySigns.INR) } ?: none,
                            read.billCurrency ?: none,
                            read.printedPrice.toString(),
                        ),
                        style = style,
                    )
                    val whatFor = when (val w = read.whatFor) {
                        is PhotoWhatFor.Read -> w.text
                        is PhotoWhatFor.Word -> stringResource(w.word)
                        null -> none
                    }
                    AppText(stringResource(R.string.photo_check_for, whatFor), style = style)
                    AppText(stringResource(R.string.photo_check_category, read.category.toString()), style = style)
                    AppText(stringResource(R.string.photo_check_date, read.date?.toString() ?: none), style = style)
                }
            }
            AppButton(label = stringResource(R.string.photo_check_again), onClick = onAgain)
        }
    }

    private companion object {
        /** Draws the made-up bill, upright, as a JPEG in [dir]. */
        fun drawBill(dir: File): File {
            dir.mkdirs()
            val bitmap = Bitmap.createBitmap(1_200, 1_600, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(AndroidColor.rgb(250, 248, 242))
            val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.rgb(30, 30, 30) }
            fun text(value: String, x: Float, y: Float, size: Float, bold: Boolean = false, right: Boolean = false) {
                ink.textSize = size
                ink.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.MONOSPACE
                ink.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
                canvas.drawText(value, x, y, ink)
            }
            val day = LocalDate.now().minusDays(1).format(DateTimeFormatter.ofPattern("dd/MM/yy"))
            text("APOLLO PHARMACY", 260f, 180f, 76f, bold = true)
            text("Bill 0482 \u00b7 $day", 360f, 260f, 44f)
            text("Dolo 650 Tablet 15s", 120f, 420f, 44f)
            text("30.50", 1_080f, 420f, 44f, right = true)
            text("Cough Syrup 100 ml", 120f, 500f, 44f)
            text("118.00", 1_080f, 500f, 44f, right = true)
            text("Vitamin C Chewable", 120f, 580f, 44f)
            text("463.90", 1_080f, 580f, 44f, right = true)
            text("Grand Total", 120f, 860f, 60f, bold = true)
            text("\u20b9612.40", 1_080f, 860f, 60f, bold = true, right = true)
            text("Thank you", 470f, 1_040f, 44f)
            val file = File(dir, UUID.randomUUID().toString() + ".jpg")
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            bitmap.recycle()
            return file
        }
    }
}

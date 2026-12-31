package com.vstechlabs.crewroof.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.vstechlabs.crewroof.R
import com.vstechlabs.crewroof.logic.KeyWords
import com.vstechlabs.crewroof.logic.Rupee
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Line icons on a 24 × 24 grid, drawn directly: smaller than an icon library and always in the theme's colour. */
object Ic {
    const val BACK = "M15 5l-7 7 7 7"
    const val TICK = "M5 13l4 4L19 7"
    const val WARN = "M12 7v6M12 17v.1"
    const val SETTINGS = "M4 7h9M19 7h1M4 17h1M11 17h9M13 7a3 3 0 1 0 6 0a3 3 0 1 0-6 0M5 17a3 3 0 1 0 6 0a3 3 0 1 0-6 0"
    const val SEARCH = "M5 11a6 6 0 1 0 12 0a6 6 0 1 0-12 0M16 16l4 4"
    const val LOCK = "M5 11h14v9H5zM8 11V8a4 4 0 0 1 8 0v3"
    const val PLUS = "M12 5v14M5 12h14"
    const val MINUS = "M5 12h14"
    const val NEXT = "M9 5l7 7-7 7"
    const val CLOSE = "M6 6l12 12M18 6L6 18"
    const val EDIT = "M4 20h4L19 9l-4-4L4 16z"
    const val BIN = "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v5M14 11v5"
    const val DATE = "M4 6h16v14H4zM4 11h16M8 3v4M16 3v4"
    const val TODAY = "M5 5h14v15H5zM9 3v4M15 3v4M8.500 13l2.500 2.500 4.500-4.500"
    const val CASH = "M3 7h18v11H3zM9.500 12.500a2.500 2.500 0 1 0 5 0a2.500 2.500 0 1 0-5 0M6 10v.1M18 15v.1"
    const val SITE = "M4 20V10l8-6 8 6v10zM10 20v-6h4v6"
    const val PHOTOS = "M4 5h16v14H4zM4 16l5-5 4 4 2-2 5 5M15 9v.1"
    const val TOOL = "M14 6a4.500 4.500 0 0 0-5.800 5.800L3.500 16.500l4 4 4.700-4.700A4.500 4.500 0 0 0 18 10l-2.800 2.800-2.500-.7-.7-2.500z"
    const val MORE = "M4 5h6v6H4zM14 5h6v6h-6zM4 15h6v5H4zM14 15h6v5h-6z"
    const val CHART = "M4 20h16M7 16v-5M12 16V6M17 16v-8"
    const val PAPER = "M6 3h9l4 4v14H6zM9 12h7M9 16h5"
    const val PEOPLE = "M5.500 8a3.500 3.500 0 1 0 7 0a3.500 3.500 0 1 0-7 0M3 20c0-5 3-6 6-6s6 1 6 6M15.500 5a3.200 3.200 0 0 1 0 6M17.500 14.500c2.500.5 3.500 2.500 3.500 5.500"
}

@Composable
fun Line(path: String, size: Dp, tint: Color, modifier: Modifier = Modifier, width: Float = 2f) {
    val p = remember(path) { PathParser().parsePathString(path).toPath() }
    Canvas(modifier.size(size)) {
        val k = this.size.width / 24
        scale(k, k, Offset.Zero) { drawPath(p, tint, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

/** A text with its key words in bold. Texts with stars must be shown through this. */
@Composable
fun rich(text: String, strong: Color = MaterialTheme.colorScheme.onSurface): AnnotatedString = buildAnnotatedString {
    KeyWords.split(text).forEach { (part, key) -> if (key) withStyle(SpanStyle(strong, fontWeight = FontWeight.ExtraBold)) { append(part) } else append(part) }
}

@Composable
fun rich(text: Int, strong: Color = MaterialTheme.colorScheme.onSurface) = rich(stringResource(text), strong)

/** One short promise with a lock, where the user may wonder about it. */
@Composable
fun PrivacyNote(text: Int, modifier: Modifier = Modifier, colour: Color = StatusColours(true).second) = Row(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Line(Ic.LOCK, 18.dp, colour)
    Text(rich(text, colour), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium), color = colour)
}

@Composable
fun SectionLabel(text: String) = Text(text, Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 10.dp), style = MaterialTheme.typography.titleMedium)

@Composable
fun Panel(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surfaceContainer, content: @Composable ColumnScope.() -> Unit) =
    Surface(modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(24.dp), color = color) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }

/** One tappable card of a list. */
@Composable
fun CardRow(title: String, note: String? = null, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) = Surface(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer,
) {
    Row(
        (if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = 68.dp).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

/** Pick one of a few. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choices(options: List<Pair<T, String>>, selected: T?, modifier: Modifier = Modifier, onPick: (T) -> Unit) =
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (v, label) -> Pill(label, v == selected) { onPick(v) } }
    }

/** Several of these can be chosen; [onPick] gets them in the order they were tapped. */
@Composable
fun Several(options: List<Pair<String, String>>, chosen: List<String>, onPick: (List<String>) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (v, label) -> Pill(label, v in chosen) { onPick(if (v in chosen) chosen - v else chosen + v) } }
    }

@Composable
fun Pill(label: String, on: Boolean, modifier: Modifier = Modifier, off: Color = MaterialTheme.colorScheme.primaryContainer, onClick: () -> Unit) = Box(
    modifier.clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primary else off).selectable(on, role = Role.RadioButton, onClick = onClick)
        .heightIn(min = 44.dp).padding(horizontal = 18.dp), Alignment.Center,
) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer) }

/** Two or three halves of one bar. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) =
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).padding(4.dp), Arrangement.spacedBy(4.dp)) {
        options.forEach { (v, label) ->
            val on = v == selected
            Box(
                Modifier.weight(1f).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { onPick(v) }.heightIn(min = 44.dp).padding(horizontal = 6.dp), Alignment.Center,
            ) { Label(label, color = MaterialTheme.colorScheme.onSurface) }
        }
    }

@Composable
fun RoundButton(icon: String, label: String, color: Color = MaterialTheme.colorScheme.surfaceContainer, tint: Color = MaterialTheme.colorScheme.onSurface, enabled: Boolean = true, onClick: () -> Unit) =
    Surface(onClick, Modifier.size(44.dp).semantics { contentDescription = label }, enabled, CircleShape, if (enabled) color else color.copy(alpha = color.alpha * 0.4f)) {
        Box(contentAlignment = Alignment.Center) { Line(icon, 20.dp, if (enabled) tint else tint.copy(alpha = 0.4f), width = 2.4f) }
    }

/** The one thing to do on a screen. */
@Composable
fun MainButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick, modifier.heightIn(min = 56.dp), enabled, CircleShape, ButtonDefaults.buttonColors(MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.onTertiary),
) { Text(label, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center) }

@Composable
fun SoftButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick, modifier.heightIn(min = 56.dp), enabled, CircleShape, ButtonDefaults.buttonColors(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer),
) { Text(label, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center) }

@Composable
fun ScreenTitle(title: String, note: String? = null, onBack: () -> Unit, actions: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    RoundButton(Ic.BACK, stringResource(R.string.back), onClick = onBack)
    Column(Modifier.weight(1f)) {
        Text(title, style = if (note == null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium)
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    actions()
}

/** Green when all is well, otherwise the warning colours. */
@Composable
fun StatusColours(good: Boolean): Pair<Color, Color> {
    val dark = MaterialTheme.colorScheme.background.let { it.red + it.green + it.blue < 1.5f }
    return when {
        !good -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        dark -> Color(0xFF14432B) to Color(0xFFC5F0D8)
        else -> Color(0xFFDDF3E6) to Color(0xFF125C38)
    }
}

/**
 * Today's date, also after the app was left open past midnight. The only place in the screens that asks the clock:
 * a date worked out once would go on showing yesterday's age or miss an instalment that is now late.
 */
@Composable
fun currentDay(): LocalDate {
    var day by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        day = LocalDate.now()
        onPauseOrDispose { }
    }
    LaunchedEffect(day) {
        val now = LocalDateTime.now()
        delay(Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMillis() + 500)
        day = LocalDate.now()
    }
    return day
}

/**
 * A label for a tight place. It may go on to a second line between words, but a word never breaks in the middle: the
 * text is drawn a little smaller instead. Use it for every name under an icon and on every narrow button.
 * Not BoxWithConstraints: that crashes inside parents that ask for a natural size first, such as dialogs and the bottom bar.
 */
@Composable
fun Label(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.labelLarge, maxLines: Int = 2, color: Color = Color.Unspecified) {
    val measurer = rememberTextMeasurer()
    val widest = remember(text, style, maxLines, measurer) {
        (if (maxLines == 1) listOf(text) else text.split(' ')).maxOf { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width } + 1
    }
    Text(
        text, modifier.layout { measurable, room ->
            if (widest <= room.maxWidth) measurable.measure(room).let { p -> layout(p.width, p.height) { p.place(0, 0) } }
            else {
                val scale = room.maxWidth.toFloat() / widest
                val p = measurable.measure(Constraints(maxWidth = widest))
                layout(room.maxWidth, (p.height * scale).roundToInt()) {
                    p.placeWithLayer(((room.maxWidth - p.width * scale) / 2).roundToInt(), 0) { scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f) }
                }
            }
        },
        style = style, textAlign = TextAlign.Center, maxLines = maxLines, color = color,
    )
}

/** The language the app is shown in, for the names of days and months. */
@Composable
fun locale(): Locale = LocalConfiguration.current.locales[0]

fun LocalDate.text(l: Locale, pattern: String = "EEE, d MMM"): String = format(DateTimeFormatter.ofPattern(pattern, l))
fun YearMonth.text(l: Locale): String = format(DateTimeFormatter.ofPattern("LLLL yyyy", l))
fun day(epoch: Long): LocalDate = LocalDate.ofEpochDay(epoch)

/** The deep coloured card at the top of a screen. */
@Composable
fun Hero(content: @Composable ColumnScope.() -> Unit) = Surface(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface,
) { Column(Modifier.padding(18.dp), Arrangement.spacedBy(12.dp), content = content) }

/** One figure of the deep card. */
@Composable
fun Figure(value: String, name: String, modifier: Modifier, strong: Boolean = false) = Column(modifier) {
    Text(value, style = if (strong) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge, color = if (strong) MaterialTheme.colorScheme.inversePrimary else MaterialTheme.colorScheme.inverseOnSurface)
    Text(name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.8f))
}

/** Back and forward through days, weeks or months. */
@Composable
fun Mover(title: String, note: String?, onBefore: () -> Unit, onNext: (() -> Unit)?, onTitle: (() -> Unit)? = null) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    val soft = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.14f); val on = MaterialTheme.colorScheme.inverseOnSurface
    RoundButton(Ic.BACK, stringResource(R.string.earlier), soft, on, onClick = onBefore)
    Column((if (onTitle != null) Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onTitle) else Modifier).weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = on.copy(alpha = 0.8f), textAlign = TextAlign.Center)
    }
    RoundButton(Ic.NEXT, stringResource(R.string.later), soft, on, onNext != null) { onNext?.invoke() }
}

/** A name on the left, what belongs to it on the right. */
@Composable
fun Pair2(name: String, value: String, strong: Boolean = false, color: Color = MaterialTheme.colorScheme.onSurface) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    val style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium
    Text(name, Modifier.weight(1f), style = style, color = if (strong) color else MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = style, color = color, fontWeight = FontWeight(if (strong) 800 else 700))
}

@Composable
fun Tag(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier.background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(8.dp)).padding(horizontal = 9.dp, vertical = 4.dp), MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.labelMedium,
)

/** Something needs a look: in the warning colours, with one thing to do about it. */
@Composable
fun Warning(text: String, action: String? = null, onClick: () -> Unit = {}) = Panel(color = MaterialTheme.colorScheme.errorContainer) {
    Text(text, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
    if (action != null) TextButton(onClick) { Text(action, color = MaterialTheme.colorScheme.onErrorContainer) }
}

/** An empty list says what belongs here. */
@Composable
fun Empty(text: String) = Text(text, Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 36.dp), MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)

/** Every text field of the app, so all behave the same. */
@Composable
fun Field(label: String, value: String, modifier: Modifier = Modifier.fillMaxWidth(), type: KeyboardType = KeyboardType.Text, last: Boolean = false, hint: String? = null, prefix: String? = null, onChange: (String) -> Unit) = OutlinedTextField(
    value, onChange, modifier, label = { Text(label) }, singleLine = true, prefix = prefix?.let { { Text(it) } }, supportingText = hint?.let { { Text(it) } }, shape = RoundedCornerShape(16.dp),
    keyboardOptions = KeyboardOptions(capitalization = if (type == KeyboardType.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None, keyboardType = type, imeAction = if (last) ImeAction.Done else ImeAction.Next),
)

/** An amount. Below it the same with commas, as 15000 and 1500 look alike while typing. */
@Composable
fun MoneyField(label: String, value: String, modifier: Modifier = Modifier.fillMaxWidth(), last: Boolean = false, hint: String? = null, onChange: (String) -> Unit) {
    val amount = Rupee.parse(value)
    Field(label, value, modifier, KeyboardType.Decimal, last, if (amount != null && amount >= 1000_00) Rupee.text(amount) else hint, "₹") { onChange(Rupee.clean(it)) }
}

/** The calendar. No later than [latest]: work that isn't done yet can't be counted. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickDate(date: LocalDate, latest: LocalDate, onClose: () -> Unit, onPick: (LocalDate) -> Unit) {
    val ms = 86_400_000L
    val state = rememberDatePickerState(
        initialSelectedDateMillis = date.toEpochDay() * ms, yearRange = 2020..latest.year,
        selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = Math.floorDiv(utcTimeMillis, ms) <= latest.toEpochDay() },
    )
    DatePickerDialog(
        onClose, confirmButton = { TextButton({ state.selectedDateMillis?.let { onPick(day(Math.floorDiv(it, ms))) }; onClose() }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
    ) { DatePicker(state) }
}

/** Asks once more before something that can't be taken back. */
@Composable
fun Sure(title: String, text: String?, yes: String, onClose: () -> Unit, onYes: () -> Unit) = androidx.compose.material3.AlertDialog(
    onClose, title = { Text(title) }, text = text?.let { { Text(it) } },
    confirmButton = { TextButton({ onClose(); onYes() }) { Text(yes) } }, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
)

/** A number with less and more beside it. */
@Composable
fun Stepper(label: String, value: String, onLess: () -> Unit, onMore: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
    val back = MaterialTheme.colorScheme.primaryContainer
    RoundButton(Ic.MINUS, stringResource(R.string.less, label), back, onClick = onLess)
    Text(value, Modifier.widthIn(min = 56.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    RoundButton(Ic.PLUS, stringResource(R.string.more, label), back, onClick = onMore)
}

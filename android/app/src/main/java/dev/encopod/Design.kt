package dev.encopod

import androidx.core.content.edit
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*

internal val Ink @Composable get() = MaterialTheme.colorScheme.onSurface
internal val Muted @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
internal val Accent @Composable get() = MaterialTheme.colorScheme.primary
internal val AccentSurface @Composable get() = MaterialTheme.colorScheme.primaryContainer
internal val Ice @Composable get() = MaterialTheme.colorScheme.background
internal val White @Composable get() = MaterialTheme.colorScheme.surface
internal val OnAccent @Composable get() = MaterialTheme.colorScheme.onPrimary
internal val RuleColor @Composable get() = MaterialTheme.colorScheme.outlineVariant

private val day = lightColorScheme(
    primary=Color(0xff161617), onPrimary=Color.White, primaryContainer=Color(0xffe2e2e5),
    onPrimaryContainer=Color(0xff171719), secondary=Color(0xff202022), secondaryContainer=Color(0xffe5e5e7),
    onSecondaryContainer=Color(0xff1a1a1b), surface=Color.White, surfaceTint=Color.Transparent,
    surfaceContainer=Color.White, surfaceContainerHigh=Color.White, onSurface=Color(0xff131315),
    surfaceVariant=Color(0xffededf0), onSurfaceVariant=Color(0xff515155), background=Color(0xffe8e8eb),
    onBackground=Color(0xff131315), outline=Color(0xff6b6b70), outlineVariant=Color(0xffd6d6d9))
private val night = darkColorScheme(
    primary=Color(0xfff5f5f7), onPrimary=Color(0xff111113), primaryContainer=Color(0xff404043),
    onPrimaryContainer=Color.White, secondary=Color(0xfff4f4f6), secondaryContainer=Color(0xff3b3b3e),
    onSecondaryContainer=Color.White, surface=Color(0xff232325), surfaceTint=Color.Transparent,
    surfaceContainer=Color(0xff262628), surfaceContainerHigh=Color(0xff303032), onSurface=Color(0xfffafafa),
    surfaceVariant=Color(0xff363638), onSurfaceVariant=Color(0xffc5c5ca), background=Color(0xff09090b),
    onBackground=Color.White, outline=Color(0xffa1a1a6), outlineVariant=Color(0xff424246))

@OptIn(ExperimentalTextApi::class)
private val face = FontFamily(*listOf(400,500,600,700,800).map {
    Font(R.font.manrope, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
}.toTypedArray())

private fun font(size: Int, weight: Int, line: Int, space: Float = 0f) = TextStyle(
    fontFamily = face, fontSize = size.sp, fontWeight = FontWeight(weight), lineHeight = line.sp, letterSpacing = space.sp)
private val typography = Typography(
    headlineLarge = font(25,700,33,-.9f), headlineMedium = font(25,700,34,-.6f),
    titleLarge = font(18,700,25,-.35f), titleMedium = font(16,700,23), titleSmall = font(14,700,21),
    bodyLarge = font(16,500,24), bodyMedium = font(14,500,21), bodySmall = font(12,500,18),
    labelLarge = font(15,700,21), labelMedium = font(13,700,18), labelSmall = font(11,700,16))
@Composable
fun EncoTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) night else day
    MaterialTheme(colorScheme=colors, typography=typography) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface,
            LocalIndication provides remember(dark) { GlassPress(colors.onSurface) }, content=content)
    }
}

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().glass().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}
@Composable
fun Section(title: String) {
    Text(title, style = typography.titleLarge, modifier = Modifier.padding(start = 5.dp, top = 8.dp).semantics { heading() })
}
@Composable internal fun Note(text: String) { Text(text, style = typography.bodyMedium, color = Muted) }
@Composable internal fun Label(text: String) { Text(text, style = typography.titleMedium) }
@Composable internal fun Action(text: String, primary: Boolean = false, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 50.dp),
        colors = ButtonDefaults.buttonColors(containerColor = if (primary) Accent else AccentSurface, contentColor = if (primary) OnAccent else Accent)) {
        Text(text, textAlign = TextAlign.Center)
    }
}
@Composable internal fun Toggle(label: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, Modifier.weight(1f), style = typography.titleMedium)
        EncoSwitch(on)
    }
}

@Composable internal fun Glyph(index: Int, tint: Color, size: Int = 23) {
    Canvas(Modifier.size(size.dp)) {
        val u = this.size.width / 24f
        val w = 1.65f * u
        fun line(x: Float, y: Float, a: Float, b: Float) = drawLine(tint,Offset(x*u,y*u),Offset(a*u,b*u),w,StrokeCap.Round)
        fun ring(x: Float,y: Float,r: Float) = drawCircle(tint,r*u,Offset(x*u,y*u),style=Stroke(w))
        when (index) {
            0 -> {
                drawRoundRect(tint,Offset(2*u,5*u),Size(20*u,15*u),CornerRadius(6*u),Stroke(w))
                line(3f,11f,21f,11f);line(11f,15f,13f,15f)
            }
            1 -> listOf(4,11,18,9,4).forEachIndexed { i,h -> line(2f+i*5,12f-h/2f,2f+i*5,12f+h/2f) }
            2 -> {ring(12f,12f,8f); ring(12f,12f,2.5f);line(12f,1f,12f,5f);line(12f,19f,12f,23f);line(1f,12f,5f,12f);line(19f,12f,23f,12f)}
            3 -> listOf(9f,16f,7f).forEachIndexed { i,x ->
                val y = 5f + i*7
                line(2f,y,x-3f,y);ring(x,y,2.6f);line(x+3f,y,22f,y)
            }
            7 -> {
                drawArc(tint,8f,320f,false,Offset(3.5f*u,3.5f*u),Size(17f*u,17f*u),style=Stroke(w,cap=StrokeCap.Round))
                line(19.5f,2.5f,19.5f,7.5f);line(14.5f,7.5f,19.5f,7.5f)
            }
            8 -> { line(9f,6f,15f,12f);line(15f,12f,9f,18f) }
            9 -> {
                drawRoundRect(tint,Offset(2*u,6*u),Size(20*u,12*u),CornerRadius(5*u),Stroke(w))
                line(6f,12f,10f,12f);line(8f,10f,8f,14f);ring(15.5f,13f,.45f);ring(18f,11f,.45f)
            }
            10 -> {
                drawRoundRect(tint,Offset(2*u,4*u),Size(10*u,16*u),CornerRadius(2*u),Stroke(w))
                drawRoundRect(tint,Offset(15*u,8*u),Size(7*u,12*u),CornerRadius(2*u),Stroke(w))
                line(6f,17f,8f,17f)
            }
            11 -> {
                ring(12f,12f,2f)
                for (r in listOf(6f,10f)) for (angle in listOf(120f,-60f))
                    drawArc(tint,angle,120f,false,Offset((12-r)*u,(12-r)*u),Size(2*r*u,2*r*u),style=Stroke(w,cap=StrokeCap.Round))
            }
            12 -> { line(15f,5f,8f,12f);line(8f,12f,15f,19f) }
            13 -> { ring(12f,12f,9f);line(12f,11f,12f,16f);line(12f,7.5f,12f,7.6f) }
            14 -> { line(4f,12.5f,9.5f,18f);line(9.5f,18f,20f,6f) }
            15 -> {
                line(5f,10f,19f,10f);line(19f,10f,19f,20f);line(19f,20f,5f,20f);line(5f,20f,5f,10f)
                drawArc(tint,180f,180f,false,Offset(8f*u,3f*u),Size(8f*u,10f*u),style=Stroke(w,cap=StrokeCap.Round))
                line(8f,8f,8f,10f);line(16f,8f,16f,10f);line(12f,14f,12f,16f)
            }
            4 -> {ring(12f,12f,8.5f);line(6f,18f,18f,6f)}
            5 -> {line(12f,3f,12f,21f);line(8f,7f,8f,17f);line(16f,7f,16f,17f);line(4f,10f,4f,14f);line(20f,10f,20f,14f)}
            6 -> {ring(12f,12f,3f); for (r in listOf(6.5f,10f)) for (angle in listOf(132f,-48f))
                drawArc(tint,angle,96f,false,Offset((12-r)*u,(12-r)*u),Size(2*r*u,2*r*u),style=Stroke(w,cap=StrokeCap.Round))}
        }
    }
}

@Composable internal fun EncoSwitch(on: Boolean) {
    Switch(on, null, colors = SwitchDefaults.colors(
        checkedTrackColor = Accent, checkedThumbColor = OnAccent,
        uncheckedTrackColor = Muted.copy(.42f), uncheckedThumbColor = Color.White,
        uncheckedBorderColor = Color.Transparent))
}

internal enum class NavigationMode { DOCK, RAIL, ICONS }

internal fun navigationMode(width: Dp, height: Dp, fontScale: Float) = when {
    width < 560.dp || height < 230.dp -> NavigationMode.DOCK
    height < 340.dp || fontScale > 1.35f -> NavigationMode.ICONS
    else -> NavigationMode.RAIL
}

private val destinations = listOf("Buds","Sound","Find","Setup")

@Composable
private fun Destination(index: Int, active: Boolean, labels: Boolean, modifier: Modifier, change: (Int) -> Unit) {
    val name = destinations[index]
    val tint = if (active) Ink else Muted
    val lens = if (active) Ink.copy(.14f) else Color.Transparent
    Column(modifier.heightIn(min=48.dp).clip(CircleShape).background(lens)
        .selectable(active,role=Role.Tab){change(index)}
        .semantics { if (!labels) contentDescription = name }
        .padding(vertical=6.dp), horizontalAlignment=Alignment.CenterHorizontally,
        verticalArrangement=Arrangement.Center) {
        Glyph(index,tint,22)
        if (labels) Text(name,style=typography.labelSmall,color=tint)
    }
}

/** Size against the app window, including tablets, folding screens and split-screen mode. */
@Composable
internal fun NavigationFrame(tab: Int, change: (Int) -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.TopCenter) {
        val mode = navigationMode(maxWidth,maxHeight,androidx.compose.ui.platform.LocalDensity.current.fontScale)
        val dock = mode == NavigationMode.DOCK
        Row(Modifier.widthIn(max=if (dock) 570.dp else 754.dp).fillMaxSize(),
            verticalAlignment=Alignment.CenterVertically) {
            if (!dock) {
                val labels = mode == NavigationMode.RAIL
                Column(Modifier.padding(start=12.dp).width(if(labels) 82.dp else 60.dp)
                    .glass(32,raised=true).padding(5.dp).selectableGroup(),
                    verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    destinations.indices.forEach { i ->
                        Destination(i,tab==i,labels,Modifier.fillMaxWidth(),change)
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                content()
                if (dock) {
                    Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=7.dp)
                        .glass(42,raised=true).padding(5.dp).selectableGroup(),
                        verticalAlignment=Alignment.CenterVertically) {
                        destinations.indices.forEach { i ->
                            Destination(i,tab==i,true,Modifier.weight(1f),change)
                        }
                    }
                }
            }
        }
    }
}

@Composable internal fun NoisePanel(mode: Int, choose: (Int) -> Unit) {
    Panel {
        Label("Noise control")
        Row(Modifier.fillMaxWidth().background(Ice.copy(.7f),RoundedCornerShape(23.dp))
            .padding(4.dp).selectableGroup(),verticalAlignment=Alignment.CenterVertically) {
            modes.forEachIndexed { i, name ->
                val active = mode == i
                val tint = if (active) OnAccent else Muted
                val fill = if (active) Accent else Color.Transparent
                Column(Modifier.weight(if (i == 2) 1.52f else 1f).clip(RoundedCornerShape(19.dp))
                    .background(fill).selectable(active,role=Role.RadioButton) { if (!active) choose(i) }
                    .padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Glyph(4+i,tint,22)
                    Spacer(Modifier.height(4.dp))
                    Text(name,style=typography.labelMedium,color=tint,textAlign=TextAlign.Center)
                }
            }
        }
    }
}

internal val LocalAppearance = staticCompositionLocalOf { mutableIntStateOf(2) }

@Composable internal fun AppearancePicker() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val choice = LocalAppearance.current
    Row(Modifier.fillMaxWidth().glass(32).padding(4.dp).selectableGroup()) {
        listOf("System","Silver","Graphite").forEachIndexed { i, label ->
            val active = i == choice.intValue
            Box(Modifier.weight(1f).clip(CircleShape).background(if(active) Accent else Color.Transparent)
                .selectable(active,role=Role.RadioButton) {
                    choice.intValue=i
                    context.prefs.edit { putInt("appearance",i) }
                }.heightIn(min=48.dp), contentAlignment=Alignment.Center) {
                Text(label,color=if(active) OnAccent else Muted,style=typography.labelMedium)
            }
        }
    }
}

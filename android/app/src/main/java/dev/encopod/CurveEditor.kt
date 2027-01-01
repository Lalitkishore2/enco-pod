package dev.encopod

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal const val DRAFT = "curve.draft"
private val CurveSaver = Saver<CustomEq,String>(save={ EqShape.encode(it) },restore=EqShape::decode)

@Composable internal fun StudioShortcut(open: () -> Unit) {
    val ctx = LocalContext.current
    val draft = remember { EqShape.decode(ctx.prefs.getString(DRAFT,null).orEmpty()) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role=Role.Button,onClick=open)
        .heightIn(min=62.dp).padding(vertical=4.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.background(AccentSurface,RoundedCornerShape(14.dp)).padding(8.dp)) {
            EqLine(draft ?: EqShape.start(Protocol.newEq,"Cinema"),Modifier.size(54.dp,36.dp))
        }
        Column(Modifier.weight(1f)) {
            Label("Custom EQ")
            Text(if(draft!=null) "Continue editing your sound" else "Bass, voices and treble",
                color=Muted,style=MaterialTheme.typography.bodySmall)
        }
        Glyph(8,Muted,18)
    }
}

@Composable internal fun EqLine(eq: CustomEq, modifier: Modifier, large: Boolean=false, selected: Int?=null) {
    val color = Accent
    val grid = Muted.copy(.22f)
    val paper = White
    Spacer(modifier.drawWithCache {
        val step = size.width / eq.gains.size
        val zero = size.height * eq.max / (eq.max-eq.min)
        val points = eq.gains.mapIndexed { i,gain ->
            Offset((i+.5f)*step, zero - gain*size.height/(eq.max-eq.min))
        }
        val line = Path().apply {
            moveTo(0f,points.first().y)
            lineTo(points.first().x,points.first().y)
            points.zipWithNext().forEach { (a,b) ->
                val mid = (a.x+b.x)/2
                cubicTo(mid,a.y,mid,b.y,b.x,b.y)
            }
            lineTo(size.width,points.last().y)
        }
        val fill = Path().apply { addPath(line); lineTo(size.width,size.height);lineTo(0f,size.height);close() }
        val shade = Brush.verticalGradient(listOf(color.copy(.24f),color.copy(.015f)))
        val stroke = Stroke(if(large) 2.7.dp.toPx() else 1.9.dp.toPx(),cap=StrokeCap.Round)
        onDrawBehind {
            if (large) {
                drawLine(grid,Offset.Zero,Offset(size.width,0f),1.dp.toPx())
                drawLine(grid,Offset(0f,zero),Offset(size.width,zero),1.dp.toPx())
                drawLine(grid,Offset(0f,size.height),Offset(size.width,size.height),1.dp.toPx())
            }
            drawPath(fill,shade)
            drawPath(line,color,style=stroke)
            if(large) points.forEachIndexed { i,p ->
                if (selected==i) drawCircle(color.copy(.18f),12.dp.toPx(),p)
                drawCircle(color,if(selected==i) 7.dp.toPx() else 4.8.dp.toPx(),p)
                drawCircle(paper,2.65.dp.toPx(),p)
            }
        }
    })
}

@Composable private fun EqGraph(eq: CustomEq, selected:Int?, change:(CustomEq)->Unit, finish:()->Unit, onSelect:(Int)->Unit) {
    val current by rememberUpdatedState(eq)
    val onMove by rememberUpdatedState(change)
    val select by rememberUpdatedState(onSelect)
    val summary = remember(eq) { eq.frequencies.indices.joinToString { "${eq.frequencies[it]} Hz ${EqShape.db(eq.gains[it])}" } }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxOf(maxWidth,48.dp * eq.gains.size)
        Box(Modifier.horizontalScroll(rememberScrollState())) {
            Box(Modifier.width(width).semantics { contentDescription=summary }) {
                EqLine(eq,Modifier.fillMaxWidth().height(116.dp).padding(vertical=12.dp),true,selected)
                Row(Modifier.fillMaxWidth().selectableGroup()) {
                    eq.frequencies.forEachIndexed { i,hz ->
                        val active=selected==i
                        Column(Modifier.weight(1f).pointerInput(i,eq.frequencies) {
                            var start = 0
                            var distance = 0f
                            detectVerticalDragGestures(
                                onDragStart={
                                    select(i)
                                    start=current.gains[i]
                                    distance=0f
                                },
                                onDragCancel=finish, onDragEnd=finish
                            ) { event,dy ->
                                event.consume()
                                distance+=dy
                                val gain=(start-distance/10.dp.toPx()).roundToInt().coerceIn(current.min,current.max)
                                if(current.gains[i]!=gain) onMove(EqShape.adjust(current,listOf(i),gain))
                            }
                        }.selectable(active,role=Role.RadioButton){onSelect(i)}
                            .semantics { contentDescription="$hz Hz";stateDescription=EqShape.db(eq.gains[i]) }
                            .padding(top=118.dp,bottom=5.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                            Text(EqShape.label(hz),style=MaterialTheme.typography.labelMedium,color=if(active) Accent else Muted)
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun Adjustment(label:String,group:List<Int>,eq:CustomEq,change:(CustomEq)->Unit,finish:()->Unit) {
    val gain = group.map { eq.gains[it] }.average().roundToInt()
    var base by remember(group) { mutableStateOf<CustomEq?>(null) }
    Row(Modifier.fillMaxWidth().heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Text(label,style=MaterialTheme.typography.titleSmall,modifier=Modifier.weight(.88f))
        ToneSlider(gain.toFloat(),{ value ->
            val source = base ?: eq.also { base=it }
            change(EqShape.adjust(source,group,value.roundToInt()))
        },modifier=Modifier.weight(2.05f).semantics {
            contentDescription=label+" gain"
            stateDescription=EqShape.db(gain)
        },valueRange=eq.min.toFloat()..eq.max.toFloat(), steps=eq.max-eq.min-1,
            onValueChangeFinished={ base=null; finish() })
        Text(EqShape.db(gain),style=MaterialTheme.typography.labelMedium,color=Accent,
            modifier=Modifier.widthIn(min=46.dp),textAlign=TextAlign.End)
    }
}

@Composable
internal fun CurveEditor(state: Status, source: CustomEq?, close: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.prefs
    val scope = rememberCoroutineScope()
    val key = remember(source) { if (source==null) DRAFT else "$DRAFT.${source.id}.${EqShape.encode(source).hashCode()}" }
    val initial = source ?: Protocol.newEq
    var eq by rememberSaveable(key,stateSaver=CurveSaver) {
        mutableStateOf(prefs.getString(key,null)?.let(EqShape::decode) ?: initial)
    }
    var prior by rememberSaveable(key) { mutableStateOf<String?>(null) }
    var fine by rememberSaveable { mutableStateOf(false) }
    var band by rememberSaveable { mutableIntStateOf(0) }
    var message by rememberSaveable { mutableStateOf("") }
    var dialog by rememberSaveable { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var name by rememberSaveable(key) {
        val stored=prefs.getString("$key.name",null)?.trim()
        mutableStateOf(stored?.takeIf { EqShape.invalidName(it,emptyList(),0)==null } ?: eq.name)
    }
    var candidate by rememberSaveable(key) { mutableStateOf("") }
    var origin by rememberSaveable(key) { mutableStateOf(source?.let(EqShape::encode)) }
    val target = remember(origin) { origin?.let(EqShape::decode) }
    var picking by remember { mutableStateOf(false) }
    var library by rememberSaveable { mutableStateOf(false) }
    var copies by remember { mutableStateOf(CurveCopies.read(prefs.getStringSet(CurveCopies.KEY,null))) }
    var keepOld by rememberSaveable { mutableStateOf(true) }
    var alsoUsePhone by rememberSaveable { mutableStateOf(prefs.getBoolean("alsoUsePhone",true)) }
    fun storeCopies(next: List<CustomEq>) {
        copies=next
        prefs.edit { putStringSet(CurveCopies.KEY,next.map(EqShape::encode).toSet()) }
    }
    val token = remember(key) { Any() }
    var applied by rememberSaveable(key) { mutableStateOf(false) }
    val slots = state.buds.custom
    val chooseSlot = state.audio && !state.connecting && target == null && (slots?.size ?: 0) >= 3
    val unavailable = when {
        !state.audio -> "Connect your earbuds to save a preset on them."
        state.connecting -> "Reading presets from your earbuds…"
        slots == null -> "The earbuds haven’t reported custom EQ support. You can still use phone EQ."
        chooseSlot -> "All three slots are full. Choose a slot to review before replacing it, or keep this sound on your phone."
        target != null && slots.none { EqShape.same(it,target) } -> "This preset changed. Reopen it from Enco Master EQ before saving."
        else -> null
    }
    val busy = state.awaiting || state.ringing || sending
    val unchanged = target != null && target.name == name && target.gains == eq.gains
    val alreadyActive = unchanged && target?.id == state.buds.activePreset?.id
    val starters = remember(initial) { EqShape.ideas.keys.associateWith { EqShape.start(initial,it) } }
    val selected = starters.entries.firstOrNull { it.value.gains == eq.gains }?.key
    val groups = remember(initial) { initial.frequencies.indices.groupBy { EqShape.band(initial.frequencies[it]) } }
    var dragging by remember { mutableStateOf(false) }
    fun persist() {
        prefs.edit { putString(key,EqShape.encode(eq)) }
        dragging=false
    }
    fun update(next: CustomEq, drag:Boolean=false, title:String?=null) {
        if (!dragging && (next.gains!=eq.gains || title!=null && title!=name)) {
            prior=EqShape.encode(eq.copy(name=name))
        }
        if (title!=null && title!=name) {
            name=title
            prefs.edit { putString("$key.name",title) }
        }
        message=""
        applied=false
        eq=next
        dragging=drag
        if (!drag) persist()
    }
    DisposableEffect(key) { onDispose { if (dragging) persist() } }

    val connected = state.audio && ListeningSession.address!=null
    CurveMonitor(eq,dragging,token,connected,applied) { applied=false;message="" }
    Panel {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (selected==null) "Custom" else "$selected EQ",style=MaterialTheme.typography.titleLarge)
                Text(if (target==null) "Edit a draft or choose a sound" else "Slot #${target.id} · ${target.name}",color=Muted,
                    style=MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick={ prior?.let(EqShape::decode)?.let { update(it,title=it.name);prior=null } },enabled=prior!=null) { Text("Undo") }
            TextButton(onClick={
                val restore=if(source!=null) target ?: initial else initial
                update(restore,title=restore.name)
            }) { Text("Reset") }
        }
        EqGraph(eq,band.takeIf { fine },{update(it,true)},::persist) { fine=true; band=it }
        Column(Modifier.selectableGroup(),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            EqShape.ideas.keys.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    row.forEach { title ->
                        val active = title==selected
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(if(active) Accent else AccentSurface.copy(.65f))
                            .selectable(active,role=Role.RadioButton) {
                                val rename = target==null && (name=="My EQ" || name in starters)
                                update(starters.getValue(title),title=title.takeIf { rename })
                            }
                            .heightIn(min=48.dp).padding(3.dp),contentAlignment=Alignment.Center) {
                            Text(title,textAlign=TextAlign.Center,color=if(active) OnAccent else Ink,
                                style=MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
    Panel {
        Row(Modifier.fillMaxWidth().background(Ice,CircleShape).padding(3.dp).selectableGroup()) {
            listOf("Easy","Fine tune").forEachIndexed { i,title ->
                val active = (i==1)==fine
                Box(Modifier.weight(1f).clip(CircleShape).background(if(active) AccentSurface else Ice)
                    .selectable(active,role=Role.Tab){fine=i==1}.heightIn(min=48.dp),contentAlignment=Alignment.Center) {
                    Text(title,style=MaterialTheme.typography.labelLarge,color=if(active) Accent else Muted)
                }
            }
        }
        Column {
            if (!fine) {
                groups.forEach { (label,ids) ->
                    Adjustment(label,ids,eq,{ update(it,true) },::persist)
                }
            } else {
                val i = band.coerceIn(eq.gains.indices)
                val label = "${eq.frequencies[i]} Hz"
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    TextButton({band=i-1}, enabled=i>0) { Text("Prev") }
                    Text(label,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,textAlign=TextAlign.Center)
                    TextButton({band=i+1},enabled=i<eq.gains.lastIndex) { Text("Next") }
                }
                Adjustment(label,listOf(i),eq,{update(it,true)},::persist)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                    for (step in listOf(-1,0,1)) {
                        val gain = if(step==0) 0 else eq.gains[i]+step
                        TextButton({ update(EqShape.adjust(eq,listOf(i),gain)) },enabled=gain in eq.min..eq.max) {
                            Text(when(step) { -1 -> "−1 dB"; 0 -> "Zero"; else -> "+1 dB" })
                        }
                    }
                }
            }
        }
    }
    fun stopPreview() {
        if (SoundMatchPreview.release(token)) ListeningSession.refresh(context)
    }
    val feedback = Modifier.fillMaxWidth().semantics { liveRegion=LiveRegionMode.Polite }
    if(message.isNotEmpty()) Text(message,feedback,style=MaterialTheme.typography.titleSmall,color=Accent)
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Button(onClick={
                val title = selected ?: name.trim().takeIf(PhoneCurve::validName) ?: "Custom"
                stopPreview()
                applied=context.applyPhoneCurve(title,eq.frequencies,eq.gains)
                message=if(applied) "Phone EQ enabled. Check the playback status above." else "Couldn’t apply this curve. Try resetting the draft."
            },modifier=Modifier.weight(1f).heightIn(min=52.dp),enabled=!sending,contentPadding=PaddingValues(8.dp)) {
                Text("Use phone EQ",textAlign=TextAlign.Center)
            }
            if (!state.generic) FilledTonalButton(onClick={
                stopPreview()
                if (chooseSlot) picking=true
                else if (unchanged) {
                    if (sending) return@FilledTonalButton
                    sending=true
                    scope.launch {
                        try {
                            message=if (BudsLink.savePreset(target,target)) "Earbuds report slot #${target.id} selected."
                                else "Selection unconfirmed. Refresh and try again."
                        } finally { sending=false }
                    }
                } else {
                    candidate=if (name=="My EQ" && selected!=null && target?.gains!=eq.gains) selected else name
                    keepOld=true
                    dialog=true
                }
            },enabled=(unavailable==null || chooseSlot) && !busy && !alreadyActive,
                modifier=Modifier.weight(1f).heightIn(min=52.dp),contentPadding=PaddingValues(8.dp)) {
                Text(when {
                    sending -> "Checking…"
                    chooseSlot -> "Choose slot"
                    alreadyActive -> "Active on buds"
                    unchanged -> "Use on buds"
                    else -> "Save to buds"
                },textAlign=TextAlign.Center)
            }
        }
        if (source==null && !chooseSlot && !slots.isNullOrEmpty()) {
            OutlinedButton({picking=true},enabled=!busy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {
                Text(target?.let { "Destination · ${it.shortTitle()}" } ?: "Choose earbud slot")
            }
        }
        Note(when {
            state.generic -> "Use phone EQ applies this draft to compatible players. My curves saves a copy."
            unavailable!=null -> unavailable
            else -> "Use phone EQ changes compatible players. Save to buds stores a preset on the earbuds. Both can affect playback."
        })
        if (connected) Panel { EqAudition(eq.frequencies,eq.gains) }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick={stopPreview();library=true},enabled=!busy) {
                Text("My curves" + if(copies.isEmpty()) "" else " · ${copies.size}")
            }
            Spacer(Modifier.weight(1f))
            TextButton(close) { Text("Done") }
        }
    }
    if (library) {
        val suggestion = if (name=="My EQ") selected ?: eq.curveLabel() ?: name else name
        CurveLibrary(eq,suggestion,copies,::storeCopies,
            load={ copy ->
                update(eq.copy(gains=copy.gains),title=copy.name)
                message="Loaded “${copy.name}” into your draft."
                library=false
            },
            savedCopy={ title ->
                message="Saved “$title” on this phone."
                library=false
            },close={library=false})
    }
    if (picking) {
        AlertDialog(onDismissRequest={picking=false},title={Text("Choose earbud slot")},text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Note("Your draft stays as it is. Review and confirm the replacement before saving.")
                slots.orEmpty().forEach { p ->
                    val fits = p.frequencies==eq.frequencies && p.max==eq.max && p.min==eq.min
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .clickable(enabled=fits,role=Role.Button,onClickLabel="Choose slot #${p.id}") {
                            origin=EqShape.encode(p)
                            if (name=="My EQ" || name in starters) name=selected ?: name
                            message=""
                            picking=false
                        }.heightIn(min=64.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        EqLine(p,Modifier.size(40.dp,24.dp))
                        SlotLabel(p,Modifier.weight(1f))
                        if (!fits) Text("Edit separately",style=MaterialTheme.typography.bodySmall)
                        else if (p.selected) Text("Active",style=MaterialTheme.typography.labelMedium)
                    }
                }
                if ((slots?.size ?: 3)<3) TextButton({origin=null;picking=false}) { Text("Use a free slot") }
            }
        },confirmButton={TextButton({picking=false}){Text("Cancel")}})
    }
    if(dialog) {
        val error = EqShape.invalidName(candidate,slots.orEmpty(),target?.id ?: 0)
        val backup = target?.takeIf { it.gains != eq.gains }?.let { CurveCopies.backup(copies,it) }
        AlertDialog(onDismissRequest={if(!sending) dialog=false},title={Text(if(target==null) "Save to buds" else "Replace preset?")},
            text={
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    Note(if(target==null) "This uses one of three slots and may switch the active EQ."
                        else "Replace “${target.name}” in slot #${target.id} with this curve? Both earbuds may switch to the new sound.")
                    if(target!=null) {
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                            horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            EqLine(target,Modifier.size(54.dp,32.dp))
                            Text(target.curveLabel() ?: target.name,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
                            Glyph(8,Muted,15)
                            EqLine(eq,Modifier.size(54.dp,32.dp))
                            Text(selected ?: "Custom",Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
                        }
                    }
                    val focus = LocalFocusManager.current
                    OutlinedTextField(candidate,{ candidate=it.take(80) },
                        label={Text("Preset name")},singleLine=true,enabled=!sending,isError=error!=null,
                        supportingText={Text(error ?: "${candidate.trim().encodeToByteArray().size} / 20 bytes")},
                        keyboardOptions=KeyboardOptions(imeAction=ImeAction.Done),keyboardActions=KeyboardActions(onDone={focus.clearFocus()}))
                    if (target!=null && target.gains!=eq.gains) {
                        when {
                            backup == null -> Note("My curves is full. Your old curve won’t be backed up.")
                            backup == copies -> Note("The previous curve is already in My curves.")
                            !sending -> Toggle("Keep old curve on phone",keepOld) {keepOld=it}
                        }
                    }
                    if (!sending) {
                        Toggle("Also use Phone EQ",alsoUsePhone) { alsoUsePhone=it }
                        Note("Some earbuds store custom bands but play them flat. This replaces your current phone curve with Undo. Phone EQ stays on independently. Turn this off if you already hear the earbud curve.")
                    }
                    if(unavailable!=null) Note(unavailable)
                    if(sending) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            confirmButton={
                Button(onClick={
                    if(sending || error!=null || unavailable!=null) return@Button
                    sending=true
                    if (keepOld && backup != null && backup != copies) storeCopies(backup)
                    name=candidate.trim()
                    prefs.edit { putString("$key.name",name) }
                    val request=eq.copy(id=target?.id ?: 0,name=name)
                    val device=context.selected
                    scope.launch {
                        val confirmed=BudsLink.savePreset(request,target)
                        val saved=BudsLink.status.value.buds.custom.orEmpty().singleOrNull { EqShape.confirmed(request,it) }
                        if(confirmed && saved!=null) {
                            origin=EqShape.encode(saved)
                            message="Saved “${saved.name}” in slot #${saved.id}. Earbuds report it selected."
                            prefs.edit { putBoolean("alsoUsePhone",alsoUsePhone) }
                            if (alsoUsePhone && context.selected==device) {
                                applied=context.applyPhoneCurve(saved.shortTitle(),saved.frequencies,saved.gains)
                                message+=if (applied) " Phone EQ enabled." else " Phone EQ couldn’t map the curve."
                            }
                        } else if (saved!=null) {
                            origin=EqShape.encode(saved)
                            message="Slot #${saved.id} matches the draft. Selection unconfirmed. Refresh, then try Use on buds."
                        } else message="Save unconfirmed. Your draft is safe. Refresh the earbud list before retrying."
                        dialog=false
                        sending=false
                    }
                },enabled=error==null && unavailable==null && !busy) { Text(if(sending) "Checking…" else "Save") }
            },dismissButton={ TextButton({dialog=false},enabled=!sending) { Text("Cancel") } })
    }
}

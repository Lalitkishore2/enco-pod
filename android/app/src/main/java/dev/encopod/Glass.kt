package dev.encopod

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.*
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** A fixed light source and a slim edge. No backdrop sampling, blur or animated shaders. */
@Composable internal fun Modifier.glass(radius: Int=26, raised:Boolean=false): Modifier {
    val dark = Ice.luminance()<.5f
    return this.then(remember(dark,radius,raised) {
        Modifier.drawWithCache {
            val r = minOf(radius.dp.toPx(),size.minDimension/2)
            val edge = .8.dp.toPx()
            val corners = CornerRadius(r,r)
            val inner = CornerRadius((r-edge/2).coerceAtLeast(0f))
            val inset = Offset(edge/2,edge/2)
            val bounds = Size((size.width-edge).coerceAtLeast(0f),(size.height-edge).coerceAtLeast(0f))
            val face = Brush.linearGradient(when {
                dark && raised -> listOf(Color(0xee424244),Color(0xe9252527),Color(0xf42e2e30))
                dark -> listOf(Color(0xd9313133),Color(0xda1b1b1d),Color(0xdb202022))
                raised -> listOf(Color(0xfeffffff),Color(0xccececee),Color(0xdfffffff))
                else -> listOf(Color(0xfaffffff),Color(0xcdffffff),Color(0xdbf8f8fa))
            },end=Offset(size.width*.76f,size.height))
            val rim = Brush.linearGradient(
                0f to Color.White.copy(if (dark) .37f else 1f),
                .28f to Color.White.copy(if (dark) .10f else .74f),
                .68f to if(dark) Color.White.copy(.04f) else Color.Black.copy(.07f),
                1f to Color.White.copy(if(dark) .18f else .92f))
            onDrawBehind {
                drawRoundRect(face,cornerRadius=corners)
                drawRoundRect(rim,inset,bounds,inner,style=Stroke(edge))
            }
        }
    })
}

@Composable internal fun Modifier.backdrop():Modifier {
    val dark=Ice.luminance()<.5f
    return this.then(remember(dark) {
        Modifier.drawWithCache {
            val light = Brush.radialGradient(
                if (dark) listOf(Color(0xff414143),Color(0xff171719),Color(0xff050506))
                else listOf(Color.White,Color(0xffebebed),Color(0xffdedee1)),
                center=Offset(size.width*.76f,-size.height*.06f),
                radius=maxOf(size.width*.96f,size.height*.64f,1f))
            onDrawBehind { drawRect(light) }
        }
    })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ToneSlider(
    value:Float, onValueChange:(Float)->Unit, modifier:Modifier=Modifier,
    valueRange:ClosedFloatingPointRange<Float>, steps:Int=0, onValueChangeFinished:(()->Unit)?=null
) {
    val source=remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val tint=Ink
    val rail=Muted.copy(.32f)
    val knob=remember { Brush.verticalGradient(listOf(Color.White,Color(0xffe6e6e8))) }
    Slider(value,onValueChange,modifier.heightIn(min=48.dp),interactionSource=source,
        valueRange=valueRange,steps=steps,onValueChangeFinished=onValueChangeFinished,
        thumb={
            Canvas(Modifier.size(32.dp,34.dp)) {
                val r=12.dp.toPx()
                if(focused) drawCircle(tint,15.dp.toPx(),style=Stroke(1.5.dp.toPx()))
                drawCircle(Color.Black.copy(.19f),r+1.dp.toPx(),center+Offset(0f,1.dp.toPx()))
                drawCircle(knob,r)
                drawCircle(Color.White,r-.6.dp.toPx(),style=Stroke(1.dp.toPx()))
            }
        },
        track={ state ->
            Canvas(Modifier.fillMaxWidth().height(5.dp)) {
                val f=((state.value-valueRange.start)/(valueRange.endInclusive-valueRange.start)).coerceIn(0f,1f)
                val rtl=layoutDirection==LayoutDirection.Rtl
                val a=Offset(if(rtl) size.width else 0f,center.y)
                val b=Offset(size.width-a.x,center.y)
                drawLine(rail,a,b,size.height,StrokeCap.Round)
                drawLine(tint,a,a+(b-a)*f,size.height,StrokeCap.Round)
            }
        })
}

/** Give Foundation controls immediate press, hover and keyboard feedback with no animation loop. */
internal data class GlassPress(val tint: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): Modifier.Node = Feedback(interactionSource, tint)

    private class Feedback(val source: InteractionSource, val tint: Color) : Modifier.Node(), DrawModifierNode {
        private var presses = 0
        private var focus = false
        private var hover = false

        override fun onAttach() {
            coroutineScope.launch {
                source.interactions.collect { event ->
                    when (event) {
                        is PressInteraction.Press -> presses++
                        is PressInteraction.Release, is PressInteraction.Cancel -> presses = (presses - 1).coerceAtLeast(0)
                        is FocusInteraction.Focus -> focus = true
                        is FocusInteraction.Unfocus -> focus = false
                        is HoverInteraction.Enter -> hover = true
                        is HoverInteraction.Exit -> hover = false
                    }
                    invalidateDraw()
                }
            }
        }

        override fun onDetach() {
            presses = 0
            focus = false
            hover = false
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            if (presses > 0 || hover) drawRect(tint.copy(alpha = if (presses > 0) .14f else .08f))
            if (focus) {
                drawRect(tint.copy(alpha = .12f))
                drawRect(tint.copy(alpha = .85f), style = Stroke(3.dp.toPx()))
            }
        }
    }
}

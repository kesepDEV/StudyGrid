package app.studygrid

import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.*
import kotlin.math.*

private val highlight=Brush.linearGradient(listOf(Color.White.copy(.86f),Color.White.copy(.10f),Color(0x66FFFFFF),Color.White.copy(.65f)))
private val polish=Brush.verticalGradient(listOf(Color.White.copy(.22f),Color.White.copy(.035f),Color.White.copy(.09f)))

@androidx.annotation.RequiresApi(33)
private fun refraction(width:Float,height:Float):RenderEffect{
 val shader=android.graphics.RuntimeShader("""
 uniform shader image;
 uniform float2 extent;
 half4 main(float2 p){
  float r=extent.y*.5;
  float2 v=p-float2(clamp(p.x,r,extent.x-r),r);
  float d=length(v);
  float t=clamp((d-r*.28)/(r*.72),0.,1.);
  float2 bend=v/max(d,.001)*(1.-sqrt(max(0.,1.-t*t)))*r*.4;
  half4 c=image.eval(clamp(p-bend,float2(.5),extent-float2(.5)));
  return c;
 }
 """)
 shader.setFloatUniform("extent",width,height)
 return android.graphics.RenderEffect.createRuntimeShaderEffect(shader,"image").asComposeRenderEffect()
}

@Composable private fun SceneSample(layer:GraphicsLayer,origin:Offset,magnify:Float,frost:Boolean){
 var pos by remember {mutableStateOf(Offset.Zero)}
 var extent by remember {mutableStateOf(IntSize.Zero)}
 val effect=remember(extent,frost){
  when{
   extent.width==0||extent.height==0 -> null
   Build.VERSION.SDK_INT>=33 -> refraction(extent.width.toFloat(),extent.height.toFloat())
   else -> null
  }
 }
 Canvas(Modifier.fillMaxSize().onGloballyPositioned{pos=it.positionInRoot();extent=it.size}
  .graphicsLayer {renderEffect=effect}
  .then(if(frost&&Build.VERSION.SDK_INT>=31)Modifier.blur(14.dp,BlurredEdgeTreatment.Unbounded) else Modifier)){
   fun sample(zoom:Float,dx:Float=0f,dy:Float=0f){
    scale(zoom,zoom,center){translate(origin.x-pos.x+dx,origin.y-pos.y+dy){drawLayer(layer)}}
   }
   sample(magnify)
   if(frost && Build.VERSION.SDK_INT<31){
    // Accumulate equally weighted samples of the live scene on older renderers.
    val radius=7.dp.toPx()
    repeat(12){i->
     val angle=i*Math.PI/6
     val paint=Paint().apply{alpha=1f/(i+2)}
     drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero,size),paint)
     sample(magnify,(cos(angle)*radius).toFloat(),(sin(angle)*radius).toFloat())
     drawContext.canvas.restore()
    }
   }
   if(Build.VERSION.SDK_INT<33 && !frost){
    // Nested capsule contours bend the sampling scale towards the perimeter.
    for(i in 0..6){
     val inset=size.height*.032f*i
     val rect=androidx.compose.ui.geometry.Rect(inset,inset,size.width-inset,size.height-inset)
     val path=Path().apply{addRoundRect(androidx.compose.ui.geometry.RoundRect(rect,androidx.compose.ui.geometry.CornerRadius(rect.height/2)))}
     clipPath(path){sample(magnify+(6-i)*(6-i)*.004f)}
    }
   }
 }
}

/** [tabs] are the screen indexes shown, in order (parent mode shows 자녀 and 설정 only); [titles] overrides labels by screen index. */
@Composable internal fun LiquidNavigation(screen:Int,scene:GraphicsLayer,origin:Offset,tabs:List<Int> = listOf(0,1,2,3,4),titles:Map<Int,String> = emptyMap(),select:(Int)->Unit){
 val count=tabs.size;val tab=tabs.indexOf(screen).coerceAtLeast(0)
 val choose by rememberUpdatedState(select);val pick={i:Int->choose(tabs[i])}
 val accent=Color(0xFFA78BFA)
 Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal=18.dp,vertical=10.dp),contentAlignment=Alignment.Center){
 BoxWithConstraints(Modifier.widthIn(max=456.dp).fillMaxWidth().height(64.dp).shadow(12.dp,CircleShape).clip(CircleShape)){
  SceneSample(scene,origin,1f,true)
  Box(Modifier.matchParentSize().background(Color.Black.copy(if(screen==2).38f else .18f)).background(polish).border(1.dp,highlight,CircleShape))
  val pitch=(maxWidth-8.dp)/count
  val density=androidx.compose.ui.platform.LocalDensity.current
  val px=with(density){pitch.toPx()}
  var drag by remember {mutableStateOf<Float?>(null)}
  var finger by remember {mutableFloatStateOf(0f)}
  val motion=remember {Animatable(tab.toFloat())}
  LaunchedEffect(drag,tab){motion.animateTo(drag?:tab.toFloat(),spring(dampingRatio=if(drag!=null).88f else .65f,stiffness=if(drag!=null)900f else 460f))}
  val sources=remember(count){List(count){MutableInteractionSource()}}
  val pressed by sources[tab].collectIsPressedAsState()
  val pressure by animateFloatAsState(if(pressed||drag!=null)1f else 0f,spring(dampingRatio=.72f,stiffness=720f),label="pressure")
  val stretch=min(abs(motion.velocity)*px/3000f,.17f)
  val width=pitch*(1+.14f*pressure)*(1+stretch)-2.dp
  val height=56.dp*(1+.18f*pressure)*(1-stretch*.5f)
  Box(Modifier.offset(x=4.dp+pitch*(motion.value+.5f)-width/2,y=(64.dp-height)/2).size(width,height).clip(CircleShape).background(Color.Black)){
   SceneSample(scene,origin,1.18f+.16f*pressure,false)
   Box(Modifier.matchParentSize().background(Color.Black.copy(if(screen==2).40f else .19f)).background(polish)
    .border(1.5.dp,Brush.linearGradient(listOf(Color.White,Color(0x88FFFFFF),Color.White.copy(.12f),Color(0x99FFFFFF),Color.White)),CircleShape))
  }
  Row(Modifier.fillMaxSize().padding(4.dp).selectableGroup().pointerInput(px){
   detectHorizontalDragGestures(onDragStart={finger=(it.x/px-.5f).coerceIn(0f,count-1f);drag=finger},
    onHorizontalDrag={event,dx->event.consume();finger=(finger+dx/px).coerceIn(0f,count-1f);drag=finger},
    onDragEnd={pick(finger.roundToInt().coerceIn(0,count-1));drag=null},onDragCancel={drag=null})
  }){
   val names=listOf("오늘","계획","기록","분석","설정")
   tabs.forEachIndexed {i,screenIndex->val title=titles[screenIndex]?:names[screenIndex]
    val ink=if(i==tab)accent else Color(0xFFCECDD6)
    Column(Modifier.weight(1f).fillMaxHeight().selectable(tab==i,interactionSource=sources[i],indication=null,role=Role.Tab,onClick={pick(i)}),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
     DockIcon(screenIndex,ink);Text(title,color=ink,style=MaterialTheme.typography.labelSmall)
    }
   }
  }
 }}
}


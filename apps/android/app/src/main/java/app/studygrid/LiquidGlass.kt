package app.studygrid

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/* StudyGrid 3.0 Liquid Glass — the same tokens as apps/web/app/liquid.css. */
internal val ink=Color(0xFFF5F5F7)
internal val ink2=Color(0xFFD4D4D8)
internal val faint=Color(0xFF71717A)
internal val violet=Color(0xFFA78BFA)
internal val violetInk=Color(0xFFC4B5FD)
internal val danger=Color(0xFFFCA5A5)

/** The page's blur source. Glass surfaces in the same window blur it; sheets and dialogs (other windows) get null. */
internal val LocalHaze=staticCompositionLocalOf<HazeState?>{null}

private val glassFill=Brush.linearGradient(listOf(Color.White.copy(.14f),Color.White.copy(.05f),Color.White.copy(.08f)))
private val glassRim=Brush.linearGradient(listOf(Color.White.copy(.42f),Color.White.copy(.10f),Color.White.copy(.04f),Color.White.copy(.22f)))
private val tintFill=Brush.linearGradient(listOf(Color(0xD1A78BFA),Color(0x997C5CF0)))
private val tintRim=Brush.linearGradient(listOf(Color.White.copy(.7f),Color(0x80DDD6FE),Color.White.copy(.2f)))

/** Liquid Glass material: background blur of the page (Haze), a soft white fill and a specular rim. */
internal fun Modifier.liquidGlass(shape:Shape=RoundedCornerShape(24.dp),tinted:Boolean=false):Modifier=composed{
 val haze=LocalHaze.current
 val base=clip(shape)
 val blurred=if(haze!=null)base.hazeEffect(haze){blurRadius=28.dp;tints=listOf(HazeTint(Color.White.copy(.04f)));noiseFactor=0f;backgroundColor=Color.Black}
  else base.background(Color(0xF0141418))
 blurred.background(if(tinted)tintFill else glassFill).border(1.dp,if(tinted)tintRim else glassRim,shape)
}

/** Light behind the glass: soft violet and blue glows (or one subject color) on OLED black. */
@Composable internal fun LightField(modifier:Modifier=Modifier,tint:Color?=null){
 Canvas(modifier.background(Color.Black)){
  if(tint!=null){
   drawCircle(Brush.radialGradient(listOf(tint.copy(.55f),tint.copy(.16f),Color.Transparent),Offset(size.width/2,size.height*.42f),size.maxDimension*.62f),size.maxDimension*.62f,Offset(size.width/2,size.height*.42f))
  }else{
   val r=size.maxDimension*.42f
   drawCircle(Brush.radialGradient(listOf(violet.copy(.24f),Color.Transparent),Offset(size.width*.92f,-size.height*.03f),r),r,Offset(size.width*.92f,-size.height*.03f))
   drawCircle(Brush.radialGradient(listOf(Color(0xFF60A5FA).copy(.12f),Color.Transparent),Offset(-size.width*.1f,size.height*.6f),r*.85f),r*.85f,Offset(-size.width*.1f,size.height*.6f))
  }
 }
}

/** A capsule or circle button made of glass (or tinted glass for the primary action). */
@Composable internal fun GlassButton(text:String,modifier:Modifier=Modifier,tinted:Boolean=false,enabled:Boolean=true,big:Boolean=false,color:Color=if(tinted)Color.White else ink,leading:(@Composable ()->Unit)?=null,onClick:()->Unit){
 Row(modifier.heightIn(min=if(big)56.dp else 44.dp).liquidGlass(CircleShape,tinted).clickable(enabled=enabled,role=Role.Button,onClick=onClick).padding(horizontal=if(big)24.dp else 18.dp),
  verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp,Alignment.CenterHorizontally)){
  leading?.invoke()
  Text(text,color=if(enabled)color else color.copy(.4f),fontSize=if(big)17.sp else 15.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
 }
}
@Composable internal fun GlassCircle(label:String,size:Dp=44.dp,tinted:Boolean=false,onClick:()->Unit,content:@Composable ()->Unit){
 Box(Modifier.size(size).liquidGlass(CircleShape,tinted).clickable(role=Role.Button,onClick=onClick).semantics{contentDescription=label},contentAlignment=Alignment.Center){content()}
}
@Composable internal fun PlayGlyph(tint:Color=Color.White,size:Dp=18.dp){
 Canvas(Modifier.size(size)){val p=Path().apply{moveTo(this@Canvas.size.width*.29f,this@Canvas.size.height*.19f);lineTo(this@Canvas.size.width*.84f,this@Canvas.size.height*.5f);lineTo(this@Canvas.size.width*.29f,this@Canvas.size.height*.81f);close()};drawPath(p,tint)}
}
@Composable internal fun LineGlyph(kind:String,tint:Color=ink,size:Dp=20.dp){
 Canvas(Modifier.size(size)){
  val s=this.size.width/24f;val pen=Stroke(1.9f*s,cap=StrokeCap.Round,join=StrokeJoin.Round)
  fun path(vararg pts:Float)=Path().apply{moveTo(pts[0]*s,pts[1]*s);for(i in 2 until pts.size step 2)lineTo(pts[i]*s,pts[i+1]*s)}
  when(kind){
   "down"->drawPath(path(6f,9f,12f,15f,18f,9f),tint,style=pen)
   "chevron"->drawPath(path(9f,5f,16f,12f,9f,19f),tint,style=pen)
   "check"->drawPath(path(5f,12.5f,9.5f,17f,19f,7.5f),tint,style=Stroke(3.2f*s,cap=StrokeCap.Round,join=StrokeJoin.Round))
   "moon"->drawPath(Path().apply{moveTo(20f*s,14.5f*s);cubicTo(17.5f*s,19f*s,10f*s,20f*s,6.5f*s,16f*s);cubicTo(3f*s,12f*s,4.5f*s,6f*s,9.5f*s,4f*s);cubicTo(8f*s,9f*s,12f*s,16f*s,20f*s,14.5f*s);close()},tint,style=pen)
   "stop"->drawRoundRect(tint,Offset(5f*s,5f*s),androidx.compose.ui.geometry.Size(14f*s,14f*s),androidx.compose.ui.geometry.CornerRadius(3f*s))
   "pause"->{drawRoundRect(tint,Offset(6f*s,5f*s),androidx.compose.ui.geometry.Size(4f*s,14f*s),androidx.compose.ui.geometry.CornerRadius(1.5f*s));drawRoundRect(tint,Offset(14f*s,5f*s),androidx.compose.ui.geometry.Size(4f*s,14f*s),androidx.compose.ui.geometry.CornerRadius(1.5f*s))}
   "calendar"->{drawRoundRect(tint,Offset(4f*s,5f*s),androidx.compose.ui.geometry.Size(16f*s,15f*s),androidx.compose.ui.geometry.CornerRadius(3f*s),style=pen);drawPath(path(4f,10f,20f,10f),tint,style=pen);drawPath(path(8f,3f,8f,7f),tint,style=pen);drawPath(path(16f,3f,16f,7f),tint,style=pen)}
   "plus"->{drawPath(path(12f,5f,12f,19f),tint,style=pen);drawPath(path(5f,12f,19f,12f),tint,style=pen)}
   "minus"->drawPath(path(5f,12f,19f,12f),tint,style=pen)
   "cloud"->drawPath(Path().apply{moveTo(7f*s,18f*s);cubicTo(3.5f*s,18f*s,2.5f*s,13f*s,6f*s,11.6f*s);cubicTo(6.4f*s,7.2f*s,12.8f*s,5.4f*s,15.4f*s,9.4f*s);cubicTo(19.6f*s,9.2f*s,21.6f*s,14.6f*s,18f*s,17.6f*s);close()},tint,style=pen)
  }
 }
}

@Composable internal fun SubjectChip(name:String,dot:Color,modifier:Modifier=Modifier,selected:Boolean=false,onClick:(()->Unit)?=null){
 Row(modifier.heightIn(min=if(onClick!=null)40.dp else 32.dp).liquidGlass(CircleShape,false).then(if(selected)Modifier.background(violet.copy(.28f)) else Modifier)
  .then(if(onClick!=null)Modifier.clickable(role=Role.Button,onClick=onClick) else Modifier).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
  Box(Modifier.size(8.dp).background(dot,CircleShape));Text(name,fontSize=13.sp,fontWeight=FontWeight.SemiBold,color=ink,maxLines=1)
 }
}

/** Large title, an optional caption above and assistant line below, and the save/sync state as one icon. */
@Composable internal fun ScreenHeader(caption:String?,title:String,status:String,statusClick:()->Unit,line:String?=null,trailing:(@Composable ()->Unit)?=null){
 Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(10.dp)){
  Column(Modifier.weight(1f)){
   if(caption!=null)Text(caption,fontSize=13.sp,fontWeight=FontWeight.SemiBold,color=MaterialTheme.colorScheme.onSurfaceVariant)
   Text(title,fontSize=28.sp,lineHeight=33.sp,fontWeight=FontWeight.Bold,letterSpacing=(-.03).em,color=ink,style=androidx.compose.ui.text.TextStyle(lineBreak=androidx.compose.ui.text.style.LineBreak(androidx.compose.ui.text.style.LineBreak.Strategy.Balanced,androidx.compose.ui.text.style.LineBreak.Strictness.Strict,androidx.compose.ui.text.style.LineBreak.WordBreak.Phrase)))
   if(line!=null)Text(line,fontSize=13.sp,lineHeight=18.sp,color=muted,modifier=Modifier.padding(top=3.dp))
  }
  val dot=if(status.contains("오류")||status.contains("오프라인"))Color(0xFFFBBF24) else if(status.contains("동기화"))Color(0xFF4ADE80) else faint
  Box(Modifier.size(40.dp).liquidGlass(CircleShape).clickable(role=Role.Button,onClick=statusClick).semantics{contentDescription="저장 상태: $status"},contentAlignment=Alignment.Center){
   LineGlyph("cloud",ink2,19.dp)
   Box(Modifier.align(Alignment.TopEnd).padding(top=8.dp,end=8.dp).size(7.dp).background(dot,CircleShape))
  }
  trailing?.invoke()
 }
}

internal fun greeting(vm:GridViewModel):String{
 val today=LocalDate.now();val ms=vm.todayMillis().values.sum();val goal=vm.dailyTarget
 val plans=vm.plans.filter{it.day==today};val next=plans.firstOrNull{!it.done};val hour=LocalTime.now().hour
 return when{
  vm.running!=null->"집중하고 있어요"
  goal>0&&ms/60000>=goal->"오늘 목표를 달성했어요"
  goal>0->"목표까지 "+hm(goal-ms/60000)
  plans.isNotEmpty()&&next==null->"계획을 모두 마쳤어요"
  ms>0->"잠시 숨을 고를 시간이에요"
  hour<5||hour>=23->"늦은 밤이에요"
  hour<12->"좋은 아침이에요"
  hour<18->"좋은 오후예요"
  else->"좋은 저녁이에요"
 }
}
internal fun todayCaption():String=LocalDate.now().format(DateTimeFormatter.ofPattern("M월 d일 EEEE",java.util.Locale.KOREAN))
/** 95 minutes → "1시간 35분", 40 → "40분", 360 → "6시간". */
internal fun hm(minutes:Long):String{val h=minutes/60;val m=minutes%60;return if(h>0)(if(m>0)"${h}시간 ${m}분" else "${h}시간") else "${m}분"}
internal fun stopwatchText(ms:Long):String{val s=ms/1000;return if(s>=3600)"%d:%02d:%02d".format(s/3600,s%3600/60,s%60) else "%02d:%02d".format(s/60,s%60)}

/** Today ring: one arc per subject, scaled to the day's goal (or the total when no goal is set). */
@Composable internal fun TodayRing(parts:List<Pair<Color,Long>>,goalMinutes:Long,label:String,caption:String,size:Dp=228.dp,width:Dp=16.dp){
 val total=parts.sumOf{it.second}
 val scale=maxOf(goalMinutes,total,1L).toFloat()
 Box(Modifier.size(size),contentAlignment=Alignment.Center){
  Canvas(Modifier.matchParentSize()){
   val stroke=width.toPx();val inset=stroke/2
   val arcSize=androidx.compose.ui.geometry.Size(this.size.width-stroke,this.size.height-stroke)
   drawArc(Color.White.copy(.08f),0f,360f,false,Offset(inset,inset),arcSize,style=Stroke(stroke))
   var start=-90f
   parts.filter{it.second>0}.forEach{(c,m)->
    val sweep=m/scale*360f;val gap=if(total>=scale)4f else 2.5f
    if(sweep>gap)drawArc(c,start+gap/2,sweep-gap,false,Offset(inset,inset),arcSize,style=Stroke(stroke,cap=StrokeCap.Round))
    start+=sweep
   }
  }
  Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(2.dp)){
   val small=size<160.dp
   if(!small)Text("오늘 공부",fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
   // "1시간 49분": units at .45em, and the whole label shrinks to fit inside the ring (12시간 59분 too).
   val max=if(small)26f else 52f
   androidx.compose.foundation.text.BasicText(ringLabel(label),Modifier.widthIn(max=size*.72f),maxLines=1,
    style=androidx.compose.ui.text.TextStyle(fontSize=max.sp,lineHeight=(max*1.08f).sp,fontWeight=FontWeight.ExtraLight,letterSpacing=(-.045).em,color=ink,fontFeatureSettings="tnum"),
    autoSize=androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize=(max*.4f).sp,maxFontSize=max.sp,stepSize=1.sp))
   if(!small)Text(caption,fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
  }
 }
}

/** Splits "1시간 49분" into large numbers and small units. */
internal fun ringLabel(text:String)=androidx.compose.ui.text.buildAnnotatedString{
 Regex("\\d+|[^\\d\\s]+").findAll(text).forEach{m->
  if(m.value[0].isDigit())append(m.value)
  else withStyle(androidx.compose.ui.text.SpanStyle(fontSize=.45.em,fontWeight=FontWeight.Normal,letterSpacing=0.em)){append("\u2009"+m.value+"\u2009")}
 }
}

/** Focus button shown next to the dock. */
@Composable internal fun FocusOrb(running:Boolean,minutes:Long,onClick:()->Unit){
 GlassCircle(if(running)"집중 화면 열기" else "집중 시작",64.dp,true,onClick){
  if(running)Text("%02d".format(minutes),fontSize=18.sp,fontWeight=FontWeight.Bold,color=Color.White) else PlayGlyph(Color.White,22.dp)
 }
}

/** Full-screen focus session that drives the existing timer (start, pause/resume, end). */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun FocusScreen(vm:GridViewModel,now:Long,selected:String?,choose:(String)->Unit,music:MediaLink,close:()->Unit,ambient:()->Unit){
 androidx.activity.compose.BackHandler(onBack=close)
 val run=vm.running
 val courses=vm.grid.subjects.filterNot{it.archived}
 val subjectId=run?.subject?:selected
 val subject=vm.grid.subjects.find{it.id==subjectId}
 val tint=subject?.let{color(it.color)}?:violet
 val plan=vm.plans.find{it.id==run?.planId}
 val next=if(run==null)vm.plans.firstOrNull{it.day==LocalDate.now()&&!it.done} else null
 val elapsed=run?.let{vm.elapsed(it)+0*now}?:0L
 val target=(plan?.estimate?:60)*60000L
 val progress=if(run==null)0f else ((if(plan!=null)elapsed else elapsed%3600000L).toFloat()/target).coerceIn(0f,1f)
 val today=vm.todayMillis().values.sum()
 Box(Modifier.fillMaxSize()){
  LightField(Modifier.matchParentSize(),tint)
  Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=20.dp).padding(top=24.dp,bottom=12.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(20.dp)){
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
    GlassCircle("닫기",onClick=close){LineGlyph("down")}
    GlassButton("Ambient",leading={LineGlyph("moon",ink,18.dp)},onClick=ambient)
   }
   Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)){
    SubjectChip((subject?.name?:"과목 선택")+" · "+when{run==null->"준비";run.paused->"일시정지";else->"집중 중"},tint)
    Text(plan?.title?:if(run!=null)"자유 집중" else "무엇을 공부할까요?",fontSize=17.sp,fontWeight=FontWeight.SemiBold,color=ink2)
    if(run==null)Text("고르는 순간 시작돼요",fontSize=13.sp,color=faint)
   }
   BoxWithConstraints(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){
    val dial=minOf(maxWidth*.82f,320.dp)
    Box(Modifier.size(dial).clip(CircleShape).background(Color.White.copy(.03f)).border(1.dp,Brush.linearGradient(listOf(Color.White.copy(.45f),Color.White.copy(.08f),Color.White.copy(.25f))),CircleShape),contentAlignment=Alignment.Center){
     Canvas(Modifier.matchParentSize().padding(10.dp)){
      val w=6.dp.toPx();val s=androidx.compose.ui.geometry.Size(size.width-w,size.height-w)
      drawArc(Color.White.copy(.1f),0f,360f,false,Offset(w/2,w/2),s,style=Stroke(w))
      if(progress>0f)drawArc(androidx.compose.ui.graphics.lerp(tint,Color.White,.45f),-90f,progress*360f,false,Offset(w/2,w/2),s,style=Stroke(w,cap=StrokeCap.Round))
     }
     Column(horizontalAlignment=Alignment.CenterHorizontally){
      Text(stopwatchText(elapsed),fontSize=72.sp,lineHeight=76.sp,fontWeight=FontWeight.ExtraLight,letterSpacing=(-.05).em,color=ink)
      Text(when{run==null->"시작하면 시간이 쌓여요";plan!=null->"계획 ${plan.estimate}분 중 ${(progress*100).toInt()}%"+((target-elapsed)/60000).let{if(it>0)" · 남은 ${hm(it)}" else " · 시간 넘김"};else->"자유 집중"},fontSize=14.sp,color=ink2)
     }
    }
   }
   vm.remoteFocus?.takeIf{run==null}?.let{r->Text("다른 기기에서 "+(courses.find{it.id==r.subject}?.name?:"공부")+" 집중 중이에요. 여기서 시작하면 그쪽은 자동으로 종료돼요.",fontSize=14.sp,color=ink2,textAlign=androidx.compose.ui.text.style.TextAlign.Center,modifier=Modifier.widthIn(max=420.dp))}
   FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp,Alignment.CenterHorizontally),verticalArrangement=Arrangement.spacedBy(8.dp)){
    courses.forEach{s->SubjectChip(s.name,color(s.color),selected=run?.subject==s.id){choose(s.id);if(run==null)vm.toggle(s.id) else if(run.subject!=s.id)vm.switchTo(s.id)}}
   }
   // Problems or pages done, right where the work happens.
   plan?.takeIf{it.target>0}?.let{p->
    Row(Modifier.fillMaxWidth().widthIn(max=440.dp).liquidGlass(RoundedCornerShape(20.dp)).padding(horizontal=14.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
     Text("진도",Modifier.weight(1f),fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=ink)
     GlassCircle("진도 하나 빼기",38.dp,onClick={vm.updatePlan(p.copy(progress=(p.progress-1).coerceAtLeast(0)))}){LineGlyph("minus",ink,16.dp)}
     Text("${p.progress} / ${p.target}",fontSize=17.sp,fontWeight=FontWeight.Bold,color=ink,modifier=Modifier.widthIn(min=70.dp),textAlign=androidx.compose.ui.text.style.TextAlign.Center)
     GlassCircle("진도 하나 더하기",38.dp,onClick={vm.updatePlan(p.copy(progress=(p.progress+1).coerceAtMost(p.target)))}){LineGlyph("plus",ink,16.dp)}
    }
   }
   LongRunCard(vm,now)
   if(run!=null)Row(Modifier.fillMaxWidth().widthIn(max=440.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
    GlassButton(if(run.paused)"재개" else "일시정지",Modifier.weight(1f),big=true,leading={if(run.paused)PlayGlyph(ink) else LineGlyph("pause",ink,18.dp)},onClick=vm::pauseResume)
    Row(Modifier.weight(1f).height(56.dp).clip(CircleShape).background(ink).clickable(role=Role.Button){vm.stop()}.semantics{contentDescription="종료하고 기록"},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp,Alignment.CenterHorizontally)){
     LineGlyph("stop",Color(0xFF15122A),14.dp);Text("종료",fontSize=17.sp,fontWeight=FontWeight.Bold,color=Color(0xFF15122A))
    }
   } else next?.let{p->Box(Modifier.widthIn(max=440.dp)){PrimaryButton("다음 계획 · "+p.title){choose(p.subject);vm.startPlan(p)}}}
   val after=vm.plans.filter{it.day==LocalDate.now()&&!it.done&&it.id!=run?.planId&&it.id!=next?.id}.sortedBy{it.startTime?:"99"}.firstOrNull()
   Text(listOfNotNull(after?.let{"다음 · "+(it.startTime?.let{t->"$t "}?:"")+it.title},"오늘 "+hm(today/60000)+(if(vm.dailyTarget>0)" (${today/600/vm.dailyTarget}%)" else "")).joinToString("  ·  ")+(if(run!=null)"\n다른 과목을 누르면 지금 기록을 마치고 바로 전환돼요" else ""),textAlign=androidx.compose.ui.text.style.TextAlign.Center,fontSize=13.sp,lineHeight=19.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
   Column(Modifier.fillMaxWidth().widthIn(max=440.dp).liquidGlass(RoundedCornerShape(28.dp)).padding(14.dp)){
    if(music.player?.track!=null)MusicRow(music,true,now) else {Text("음악",fontSize=12.sp,fontWeight=FontWeight.SemiBold,color=faint);Text(when(music.label){"연결됨"->"재생 중인 곡이 없어요";"미연결"->"설정 › 연동 서비스에서 켜요";else->music.label},color=ink2)}
   }
  }
 }
}

/** Small gray header above a grouped list (Apple settings style). */
@Composable internal fun GroupLabel(text:String)=Text(text,fontSize=13.sp,fontWeight=FontWeight.SemiBold,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(start=16.dp,top=6.dp))

package app.studygrid
import androidx.compose.runtime.Composable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import kotlin.math.*

@Composable internal fun DockIcon(i:Int,ink:Color){
 Canvas(Modifier.size(24.dp)){
 val pen=Stroke(1.7f,cap=StrokeCap.Round,join=StrokeJoin.Round)
 scale(size.width/24f,size.height/24f,Offset.Zero){
 fun line(vararg pts:Int){val p=Path();p.moveTo(pts[0].toFloat(),pts[1].toFloat());for(j in 2 until pts.size step 2)p.lineTo(pts[j].toFloat(),pts[j+1].toFloat());drawPath(p,ink,style=pen)}
 when(i){
  0->line(3,10,12,3,21,10,20,10,20,21,14,21,14,15,10,15,10,21,4,21,4,10,3,10)
  1->{for(y in listOf(6,12,18)){line(3,y,5,y+2,8,y-2);line(11,y,21,y)}}
  2->{line(4,6,20,6,20,21,4,21,4,6);line(4,10,20,10);line(8,3,8,7);line(16,3,16,7);drawCircle(ink,1f,Offset(9f,15f));drawCircle(ink,1f,Offset(15f,15f))}
  3->{line(3,3,3,21,21,21);line(8,17,8,12);line(13,17,13,5);line(18,17,18,9)}
  else->{val p=Path();for(j in 0 until 32){val a=j*Math.PI/16;val r=if(j%4 in 1..2)9.0 else 7.2;val x=(12+cos(a)*r).toFloat();val y=(12+sin(a)*r).toFloat();if(j==0)p.moveTo(x,y) else p.lineTo(x,y)};p.close();drawPath(p,ink,style=pen);drawCircle(ink,3f,Offset(12f,12f),style=pen)}
 }
 }}
}


package app.studygrid

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

class GridViewModel(app:Application):AndroidViewModel(app) {
 private val repo=Repository(app)
 var grid by mutableStateOf(repo.load());private set
 var running by mutableStateOf(repo.timer());private set
 var user by mutableStateOf(repo.user);private set
 var message by mutableStateOf("기기에 저장");private set
 var busy by mutableStateOf(false);private set
 val configured get()=repo.configured
 init { viewModelScope.launch {while(true){delay(30000);if(user!=null)sync()}} }
 private fun update(value:GridState){grid=value;repo.save(value)}
 fun paint(day:String,slot:Int,subject:String?){update(grid.paint(day,slot,subject))}
 fun addSubject(name:String){if(name.isBlank())return;update(grid.copy(subjects=grid.subjects+Subject(UUID.randomUUID().toString(),name.trim().take(40),listOf("#b45387","#0284c7","#7c3aed")[grid.subjects.size%3])))}
 fun toggle(subject:String?){val timer=running;if(timer!=null){update(grid.stop(timer));running=null;repo.saveTimer(null)}else if(subject!=null){running=Running(System.currentTimeMillis(),subject);repo.saveTimer(running)}else message="과목을 선택해 주세요."}
 fun login(email:String,password:String,signup:Boolean){if(busy)return;busy=true;viewModelScope.launch {try{val logged=repo.login(email,password,signup);if(logged){user=repo.user;grid=repo.load();running=repo.timer();message="로그인 완료"}else message="인증 메일을 확인해 주세요."}catch(e:Exception){message=e.message?:"로그인 실패"}finally{busy=false}}}
 fun logout(){if(busy)return;repo.logout();user=null;grid=repo.load();running=repo.timer();message="기기에 저장"}
 fun sync(){if(user==null||busy)return;busy=true;viewModelScope.launch {try{val remote=repo.sync(grid);update(grid.merge(remote));message="동기화 완료"}catch(e:Exception){message="동기화 대기: ${e.message}"}finally{busy=false}}}
}

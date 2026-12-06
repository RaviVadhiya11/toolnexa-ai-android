package com.pixelfirestudio.toolnexaai

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val BASE = "https://toolnexaai.com"
private val dark = darkColorScheme(primary=Color(0xFFB4BFFF), secondary=Color(0xFF67E8F9), background=Color(0xFF101324), surface=Color(0xFF1B2037), onSurface=Color(0xFFF1F3FF))
private val light = lightColorScheme(primary=Color(0xFF4549A9), secondary=Color(0xFF007E92))
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var darkMode by rememberSaveable { mutableStateOf(true) }
            MaterialTheme(colorScheme=if(darkMode) dark else light) {
                Surface(Modifier.fillMaxSize()) { Home(darkMode) { darkMode = !darkMode } }
            }
        }
    }
}
@Composable private fun Home(darkMode:Boolean, toggle:()->Unit) {
    val context=LocalContext.current
    var active by remember { mutableStateOf<Tool?>(null) }
    var category by rememberSaveable { mutableStateOf("All") }
    var query by rememberSaveable { mutableStateOf("") }
    var account by rememberSaveable { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    fun open(path:String) { try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BASE+path))) } catch(e:Exception) { message="No browser available." } }
    BackHandler(active!=null || account) { active=null; account=false }
    if(active!=null) {
        val tool=active!!
        if(tool.category=="Image" || tool.slug=="image-to-pdf") ImageTool(tool){active=null} else TextTool(tool){active=null}
        return
    }
    Scaffold(bottomBar={ NavigationBar {
        NavigationBarItem(selected=!account,onClick={account=false},icon={Text("⌂",fontSize=24.sp)},label={Text("Home")})
        NavigationBarItem(selected=account,onClick={account=true},icon={Text("◎",fontSize=24.sp)},label={Text("Account")})
    } }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal=18.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("TOOLNEXA AI",fontWeight=FontWeight.Black,fontSize=22.sp); Text("PixelFire Studio",fontSize=12.sp,color=MaterialTheme.colorScheme.primary) }
                TextButton(onClick=toggle){Text(if(darkMode) "Light" else "Dark")}
            }
            if(message.isNotEmpty()) Text(message,color=MaterialTheme.colorScheme.error)
            if(account) {
                LazyColumn(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    item { Text("Your workspace",fontSize=28.sp,fontWeight=FontWeight.Bold) }
                    item { Text("Sign in on the existing website. Native account sync and premium verification are not connected in this test version.") }
                    item { Button(onClick={open("/dashboard")},modifier=Modifier.fillMaxWidth()){Text("Open website account in browser")} }
                    item { OutlinedButton(onClick={open("")},modifier=Modifier.fillMaxWidth()){Text("Visit ToolNexa AI website")} }
                    item { Text("Version 0.1 • Native preview • No live billing or ads") }
                }
            } else {
                LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=16.dp)) {
                    item { Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF35347C),Color(0xFF16435E))),RoundedCornerShape(24.dp)).padding(20.dp)) {
                        Text("YOUR DIGITAL STUDIO",color=Color(0xFFB7F7FF),fontSize=11.sp,fontWeight=FontWeight.Bold)
                        Text("Create. Convert.\nGet more done.",color=Color.White,fontSize=30.sp,lineHeight=35.sp,fontWeight=FontWeight.Bold)
                        Spacer(Modifier.height(8.dp)); Text("74 tools & studios • 18 native previews",color=Color(0xFFE0E7FF),fontSize=13.sp)
                    } }
                    item { Text("Developer preview: local tools do not yet use shared account limits. Other tools open the website in your browser.",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant) }
                    item { OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("Search tools")},shape=RoundedCornerShape(18.dp)) }
                    item { LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) { items(listOf("All","Studio","Image","PDF","Business","Text","Developer","Creator")){c->FilterChip(selected=category==c,onClick={category=c},label={Text(c)})} } }
                    val filtered=catalog.filter{(category=="All"||it.category==category) && (it.title.contains(query,true)||it.slug.contains(query,true))}
                    item { Text(filtered.size.toString()+" tools",fontWeight=FontWeight.Bold,fontSize=18.sp) }
                    items(filtered,key={it.path}) { tool ->
                        Card(onClick={if(tool.native)active=tool else open(tool.path)},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp)) {
                            Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                                Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.primaryContainer){Text(when(tool.category){"Studio"->"✦";"Image"->"▧";"PDF"->"▤";"Business"->"₹";"Developer"->"<>";else->"Aa"},Modifier.padding(12.dp),fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onPrimaryContainer)}
                                Column(Modifier.weight(1f).padding(horizontal=12.dp)){Text(tool.title,fontWeight=FontWeight.SemiBold);Text(if(tool.native) "Native • Local preview" else tool.category+" • Opens website",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                                Text(if(tool.native) "›" else "↗",fontSize=22.sp)
                            }
                        }
                    }
                    if(filtered.isEmpty()) item {Text("No matching tools")}
                }
            }
        }
    }
}
@Composable internal fun EditorHeader(tool:Tool,back:()->Unit) {
    TextButton(onClick=back){Text("‹ Back to tools")}
    Text(tool.title,fontSize=26.sp,fontWeight=FontWeight.Bold)
    Text("Native local preview",color=MaterialTheme.colorScheme.primary,fontSize=12.sp)
}

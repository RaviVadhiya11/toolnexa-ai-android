package com.pixelfirestudio.toolnexaai

import android.util.Base64
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID

@Composable internal fun TextTool(tool:Tool,back:()->Unit) {
    var input by remember {mutableStateOf("")};var second by remember {mutableStateOf("")};var result by remember {mutableStateOf("")};var mode by remember {mutableStateOf(false)}
    val clipboard=LocalClipboardManager.current
    val numeric=tool.slug in setOf("gst-calculator","percentage-calculator","profit-margin")
    val generator=tool.slug in setOf("uuid-generator","password-generator")
    LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        item{EditorHeader(tool,back)}
        if(!generator) item{OutlinedTextField(input,{input=it},modifier=Modifier.fillMaxWidth(),label={Text(if(numeric)if(tool.slug=="profit-margin")"Cost" else "Amount" else "Input text")},minLines=if(numeric)1 else 4)}
        if(numeric) item{OutlinedTextField(second,{second=it},modifier=Modifier.fillMaxWidth(),label={Text(if(tool.slug=="profit-margin")"Selling price" else "Rate (%)")},singleLine=true)}
        if(tool.slug in setOf("base64-encoder","url-encoder","case-converter","gst-calculator")) item{ Row(verticalAlignment=Alignment.CenterVertically){Switch(mode,{mode=it});Spacer(Modifier.width(8.dp));Text(when(tool.slug){"case-converter"->if(mode)"Lowercase" else "Uppercase";"gst-calculator"->if(mode)"GST inclusive" else "GST exclusive";else->if(mode)"Decode" else "Encode"})} }
        item{Button(onClick={result=try{runText(tool.slug,input,second,mode)}catch(e:Exception){"Error: "+(e.message ?: "Invalid input")}},modifier=Modifier.fillMaxWidth()){Text(if(generator)"Generate" else "Process")}}
        if(result.isNotEmpty()) item{Card(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text("Result",fontWeight=FontWeight.Bold);Spacer(Modifier.height(8.dp));Text(result);TextButton(onClick={clipboard.setText(AnnotatedString(result))}){Text("Copy result")}}}}
    }
}
private fun runText(id:String,s:String,b:String,mode:Boolean):String {
    require(s.length<=200000){"Input too large"}
    return when(id){
        "word-counter"->"Words: "+s.trim().split(Regex("\\s+")).count{it.isNotEmpty()}+"\nCharacters: "+s.codePointCount(0,s.length)+"\nLines: "+(if(s.isEmpty())0 else s.lines().size)
        "case-converter"->if(mode)s.lowercase(Locale.ROOT) else s.uppercase(Locale.ROOT)
        "text-reverser"->s.reversed()
        "text-sorter"->s.lines().distinct().sorted().joinToString("\n")
        "uuid-generator"->UUID.randomUUID().toString()
        "password-generator"->{val chars="ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#%&*";val rng=SecureRandom();(1..24).map{chars[rng.nextInt(chars.length)]}.joinToString("")}
        "json-formatter"->if(s.trim().startsWith("["))JSONArray(s).toString(2) else JSONObject(s).toString(2)
        "base64-encoder"->if(mode)String(Base64.decode(s,Base64.DEFAULT),Charsets.UTF_8) else Base64.encodeToString(s.toByteArray(Charsets.UTF_8),Base64.NO_WRAP)
        "url-encoder"->if(mode)URLDecoder.decode(s,"UTF-8") else URLEncoder.encode(s,"UTF-8").replace("+","%20")
        "percentage-calculator","gst-calculator","profit-margin"->{
            val x=s.toDouble();val y=b.toDouble();require(x.isFinite()&&y.isFinite()&&x>=0&&y>=0){"Enter valid nonnegative numbers"}
            fun fmt(v:Double):String = String.format(Locale.ROOT,"%.2f",v)
            when(id){
                "percentage-calculator"->fmt(x*y/100)
                "gst-calculator"->{val base=if(mode)x/(1+y/100) else x;val tax=base*y/100;"Taxable amount: "+fmt(base)+"\nGST: "+fmt(tax)+"\nTotal: "+fmt(base+tax)}
                else->{require(y>0){"Selling price must be greater than zero"};"Profit: "+fmt(y-x)+"\nMargin: "+fmt((y-x)/y*100)+"%"}
            }
        }
        else->error("Unsupported local operation")
    }
}

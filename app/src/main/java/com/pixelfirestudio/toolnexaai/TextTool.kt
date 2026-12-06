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
    var third by remember {mutableStateOf("")}
    var ready by remember {mutableStateOf(false)}
    var success by remember {mutableStateOf(false)}
    val numeric=tool.slug in setOf("gst-calculator","percentage-calculator","profit-margin","emi-calculator")
    val doubleInput=numeric || tool.slug in setOf("date-difference","text-compare")
    val inputLabel=when(tool.slug){"emi-calculator"->"Loan amount";"age-calculator"->"Birth date (YYYY-MM-DD)";"date-difference"->"Start date (YYYY-MM-DD)";"hex-rgb-converter"->"HEX (#RRGGBB) or R,G,B";"timestamp-converter"->"Unix seconds or ISO instant";"jwt-decoder"->"JWT token (decoded, not verified)";"text-compare"->"Original text";"profit-margin"->"Cost";else->if(numeric)"Amount" else "Input text"}
    val secondLabel=when(tool.slug){"profit-margin"->"Selling price";"date-difference"->"End date (YYYY-MM-DD)";"text-compare"->"Revised text";"emi-calculator"->"Annual interest (%)";else->"Rate (%)"}
    if(ready) AlertDialog(onDismissRequest={ready=false},title={Text("Result ready")},text={Text("Your result is ready to copy.")},confirmButton={Button(onClick={clipboard.setText(AnnotatedString(result));ready=false}){Text("Copy result")}},dismissButton={TextButton(onClick={ready=false}){Text("View result")}})
    val generator=tool.slug in setOf("uuid-generator","password-generator")
    LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        item{EditorHeader(tool,back)}
        if(!generator) item{OutlinedTextField(input,{input=it},modifier=Modifier.fillMaxWidth(),label={Text(inputLabel)},minLines=if(numeric || tool.slug in setOf("age-calculator","date-difference","hex-rgb-converter","timestamp-converter"))1 else 4)}
        if(doubleInput) item{OutlinedTextField(second,{second=it},modifier=Modifier.fillMaxWidth(),label={Text(secondLabel)},singleLine=tool.slug!="text-compare",minLines=if(tool.slug=="text-compare")3 else 1)}
        if(tool.slug=="emi-calculator") item{OutlinedTextField(third,{third=it},modifier=Modifier.fillMaxWidth(),label={Text("Loan term (months)")},singleLine=true)}
        if(tool.slug in setOf("base64-encoder","url-encoder","case-converter","gst-calculator")) item{ Row(verticalAlignment=Alignment.CenterVertically){Switch(mode,{mode=it});Spacer(Modifier.width(8.dp));Text(when(tool.slug){"case-converter"->if(mode)"Lowercase" else "Uppercase";"gst-calculator"->if(mode)"GST inclusive" else "GST exclusive";else->if(mode)"Decode" else "Encode"})} }
        item{Button(onClick={result=try{runText(tool.slug,input,second,mode,third).also{success=true;ready=true}}catch(e:Exception){success=false;"Error: "+(e.message ?: "Invalid input")}},modifier=Modifier.fillMaxWidth()){Text(if(generator)"Generate" else "Process")}}
        if(result.isNotEmpty()) item{Card(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text("Result",fontWeight=FontWeight.Bold);Spacer(Modifier.height(8.dp));Text(result);TextButton(enabled=success,onClick={clipboard.setText(AnnotatedString(result))}){Text("Copy result")}}}}
    }
}
private fun runText(id:String,s:String,b:String,mode:Boolean,third:String):String {
    require(s.length<=200000 && b.length<=200000){"Input too large"}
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
        "hex-rgb-converter"->{
            val p=s.trim()
            if(p.contains(",")){val v=p.split(",").map{it.trim().toInt()};require(v.size==3&&v.all{it in 0..255}){"Use three RGB values from 0 to 255"};String.format(Locale.ROOT,"#%02X%02X%02X",v[0],v[1],v[2])}
            else {val h=p.removePrefix("#");require(h.matches(Regex("[0-9a-fA-F]{6}"))){"Use six hexadecimal digits"}; "RGB: "+listOf(h.substring(0,2),h.substring(2,4),h.substring(4,6)).joinToString(", "){it.toInt(16).toString()}}
        }
        "timestamp-converter"->{val p=s.trim();val n=p.toLongOrNull();if(n!=null)java.time.Instant.ofEpochSecond(n).toString() else java.time.Instant.parse(p).epochSecond.toString()}
        "jwt-decoder"->{val p=s.trim().split(".");require(p.size==3){"Expected three JWT segments"};fun decode(v:String):String = JSONObject(String(Base64.decode(v,Base64.URL_SAFE or Base64.NO_WRAP),Charsets.UTF_8)).toString(2)
            "Signature not verified. Do not trust decoded claims.\n\nHeader:\n"+decode(p[0])+"\n\nPayload:\n"+decode(p[1])}
        "age-calculator"->{val birth=java.time.LocalDate.parse(s.trim());val now=java.time.LocalDate.now();require(!birth.isAfter(now)){"Birth date is in the future"};val p=java.time.Period.between(birth,now);"${p.years} years, ${p.months} months, ${p.days} days"}
        "date-difference"->{val start=java.time.LocalDate.parse(s.trim());val end=java.time.LocalDate.parse(b.trim());val days=java.time.temporal.ChronoUnit.DAYS.between(start,end);"$days days"}
        "emi-calculator"->{val principal=s.toDouble();val rate=b.toDouble();val months=third.toInt();require(principal.isFinite()&&principal>0&&rate.isFinite()&&rate in 0.0..100.0&&months in 1..1200){"Enter a positive amount, interest 0–100 and months 1–1200"};val r=rate/1200;val payment=if(r==0.0)principal/months else principal*r/(-Math.expm1(-months*Math.log1p(r)));val total=payment*months;require(total.isFinite()){"Amount too large"};String.format(Locale.ROOT,"Monthly EMI: %.2f\nTotal interest: %.2f\nTotal repayment: %.2f",payment,total-principal,total)}
        "text-compare"->{val a=s.lines();val revised=b.lines();val differences=(0 until maxOf(a.size,revised.size)).filter{a.getOrNull(it)!=revised.getOrNull(it)};if(differences.isEmpty())"Texts are identical" else differences.take(100).joinToString("\n\n",prefix="${differences.size} differing line positions (first 100 shown)\n\n"){i->"Line ${i+1}\n− "+(a.getOrNull(i)?:"[missing]")+"\n+ "+(revised.getOrNull(i)?:"[missing]")}}
        else->error("Unsupported local operation")
    }
}

package com.pixelfirestudio.toolnexaai

import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfDocument
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale

@Composable internal fun ImageTool(tool:Tool,back:()->Unit) {
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    var uri by remember{mutableStateOf<Uri?>(null)};var width by remember{mutableStateOf("1080")};var quality by remember{mutableStateOf(80f)};var output by remember{mutableStateOf<ByteArray?>(null)};var busy by remember{mutableStateOf(false)};var msg by remember{mutableStateOf("")}
    var exportReady by remember{mutableStateOf(false)}
    var savedReady by remember{mutableStateOf(false)}
    val mime=when(tool.slug){"image-to-png"->"image/png";"image-to-webp"->"image/webp";"image-to-pdf"->"application/pdf";else->"image/jpeg"}
    val extension=when(mime){"image/png"->"png";"image/webp"->"webp";"application/pdf"->"pdf";else->"jpg"}
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){u->if(u!=null){uri=u;output=null;msg="Image selected"}}
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)){dest->val bytes=output;if(dest!=null&&bytes!=null){busy=true;scope.launch{try{withContext(Dispatchers.IO){context.contentResolver.openOutputStream(dest)?.use{it.write(bytes)}?:error("Cannot open destination")};msg="Saved successfully";savedReady=true}catch(e:Exception){msg="Save failed: "+e.message}finally{busy=false}}}}
    if(exportReady) AlertDialog(onDismissRequest={exportReady=false},title={Text("Export ready")},text={Text(msg)},confirmButton={Button(onClick={exportReady=false;save.launch("ToolNexa-"+System.currentTimeMillis()+"."+extension)}){Text("Save file")}},dismissButton={TextButton(onClick={exportReady=false}){Text("Not now")}})
    if(savedReady) AlertDialog(onDismissRequest={savedReady=false},title={Text("File saved")},text={Text("Your file was saved to the location you selected.")},confirmButton={Button(onClick={savedReady=false}){Text("Done")}})
    LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        item{EditorHeader(tool,back)}
        item{Text("Choose one image. Files stay on this device. Preview is limited to a maximum 4096px input decode.")}
        item{OutlinedButton(onClick={pick.launch("image/*")},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Choose image")}}
        if(tool.slug=="image-resizer")item{OutlinedTextField(width,{width=it;output=null},label={Text("Output width (px)")},singleLine=true,enabled=!busy)}
        if(tool.slug=="image-compressor")item{Text("JPEG quality: "+quality.toInt()+"%");Slider(quality,{quality=it;output=null},valueRange=10f..100f,enabled=!busy)}
        item{Button(enabled=uri!=null&&!busy,onClick={val source=uri!!;output=null;busy=true;scope.launch{try{val bytes=withContext(Dispatchers.IO){processImage(context,source,tool.slug,width,quality.toInt())};output=bytes;msg=if(bytes.size>=1048576)String.format(Locale.ROOT,"Ready • %.2f MB",bytes.size/1048576.0) else String.format(Locale.ROOT,"Ready • %.2f KB",bytes.size/1024.0);exportReady=true}catch(e:Exception){msg="Processing failed: "+e.message}finally{busy=false}}},modifier=Modifier.fillMaxWidth()){Text(if(busy)"Working…" else "Process image")}}
        if(msg.isNotBlank())item{Text(msg)}
        item{Button(enabled=output!=null&&!busy,onClick={save.launch("ToolNexa-"+System.currentTimeMillis()+"."+extension)},modifier=Modifier.fillMaxWidth()){Text("Save file")}}
    }
}
private fun processImage(context:android.content.Context,uri:Uri,id:String,width:String,quality:Int):ByteArray {
    val resolver=context.contentResolver
    val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    (resolver.openInputStream(uri)?:error("Cannot read image")).use{BitmapFactory.decodeStream(it,null,bounds)}
    require(bounds.outWidth>0&&bounds.outHeight>0){"Invalid image"}
    var sample=1;while(maxOf(bounds.outWidth,bounds.outHeight)/sample>4096)sample*=2
    val bmp=resolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})}?:error("Cannot decode image")
    var scaled:Bitmap?=null
    var flattened:Bitmap?=null
    val out=ByteArrayOutputStream()
    try {
        if(id=="image-to-pdf") {
            val pdf=PdfDocument()
            try{val page=pdf.startPage(PdfDocument.PageInfo.Builder(bmp.width,bmp.height,1).create());page.canvas.drawColor(AndroidColor.WHITE);page.canvas.drawBitmap(bmp,0f,0f,null);pdf.finishPage(page);pdf.writeTo(out)}finally{pdf.close()}
        } else {
            val image=if(id=="image-resizer"){val w=width.toInt();require(w in 1..4096){"Width must be 1–4096"};val h=(bmp.height.toDouble()*w/bmp.width).toInt().coerceAtLeast(1);require(h<=4096){"Height exceeds 4096"};Bitmap.createScaledBitmap(bmp,w,h,true).also{scaled=it}}else bmp
            @Suppress("DEPRECATION") val format=when(id){"image-to-png"->Bitmap.CompressFormat.PNG;"image-to-webp"->Bitmap.CompressFormat.WEBP;else->Bitmap.CompressFormat.JPEG}
            val finalImage=if(format==Bitmap.CompressFormat.JPEG && image.hasAlpha()){Bitmap.createBitmap(image.width,image.height,Bitmap.Config.ARGB_8888).also{white->Canvas(white).apply{drawColor(AndroidColor.WHITE);drawBitmap(image,0f,0f,null)};flattened=white}}else image
            check(finalImage.compress(format,if(id=="image-compressor")quality else 95,out)){"Export failed"}
        }
        return out.toByteArray()
    }finally{flattened?.recycle();if(scaled!==bmp)scaled?.recycle();bmp.recycle()}
}

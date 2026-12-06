package com.pixelfirestudio.toolnexaai

import android.content.Context
import android.net.Uri
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val MAX_ZIP_BYTES=100L*1024*1024
@Composable internal fun FileStudio(tool:Tool,back:()->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val clipboard=LocalClipboardManager.current
    val zip=tool.slug=="zip-maker"
    val checksum=tool.slug=="sha-file-checker"
    val mime=if(zip)"application/zip" else "application/pdf"
    var files by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var input by remember { mutableStateOf("") }
    var expected by remember { mutableStateOf("") }
    var sha512 by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var output by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    fun reset(){output?.delete();output=null;result="";ready=false;error=false}
    DisposableEffect(Unit){onDispose{output?.delete()}}
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()){uris->if(uris.isNotEmpty()){reset();files=uris.distinct().take(if(zip)100 else 1)}}
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)){dest->
        val source=output
        if(dest!=null&&source!=null){busy=true;scope.launch{
            try{withContext(Dispatchers.IO){context.contentResolver.openOutputStream(dest,"w")?.use{out->source.inputStream().use{it.copyTo(out)}}?:error("Cannot open destination")};result="File saved successfully";error=false;ready=true}
            catch(e:Exception){result="Save failed: "+e.message;error=true}
            finally{busy=false}
        }}
    }
    fun saveFile(){save.launch(if(zip)"ToolNexa-Archive.zip" else "ToolNexa-Document.pdf")}
    if(ready) AlertDialog(onDismissRequest={ready=false},title={Text(if(result=="File saved successfully")"Saved successfully" else "Result ready")},text={Text(if(checksum)result else if(result=="File saved successfully")result else "Your export is ready. Choose a folder to save it.")},confirmButton={Button(onClick={ready=false;if(checksum)clipboard.setText(AnnotatedString(result)) else if(result!="File saved successfully")saveFile()}){Text(if(checksum)"Copy" else if(result=="File saved successfully")"Done" else "Save file")}},dismissButton={TextButton(onClick={ready=false}){Text("Close")}})
    LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        item{EditorHeader(tool,back)}
        item{Card(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text("PRIVATE • ON DEVICE",color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold);Text(if(zip)"Select up to 100 files. Total uncompressed limit 100 MB." else if(checksum)"Compute SHA-256 or SHA-512 without uploading the file." else "Create a multi-page text PDF locally. Basic Latin text is supported.")}}}
        if(zip||checksum) item{OutlinedButton(onClick={pick.launch("*/*")},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(if(zip)"Choose files" else "Choose file")};Text(if(files.isEmpty())"No file selected" else files.size.toString()+" file(s) selected")}
        if(checksum) item{Row{FilterChip(selected=!sha512,onClick={if(!busy){reset();sha512=false}},label={Text("SHA-256")});Spacer(Modifier.width(8.dp));FilterChip(selected=sha512,onClick={if(!busy){reset();sha512=true}},label={Text("SHA-512")})};OutlinedTextField(expected,{expected=it;result="";error=false},enabled=!busy,modifier=Modifier.fillMaxWidth(),label={Text("Expected hash (optional)")})}
        if(!zip&&!checksum)item{OutlinedTextField(input,{input=it;reset()},enabled=!busy,modifier=Modifier.fillMaxWidth(),label={Text("Document text")},minLines=8)}
        item{Button(enabled=!busy&&(if(zip||checksum)files.isNotEmpty() else input.isNotBlank()),onClick={
            reset();busy=true
            scope.launch{
                try{
                    if(checksum){
                        val digest=withContext(Dispatchers.IO){hashFile(context,files.first(),if(sha512)"SHA-512" else "SHA-256")}
                        result=digest+if(expected.isBlank())"" else if(digest.equals(expected.trim(),true))"\n\nChecksum matches" else "\n\nChecksum does not match"
                    }else{
                        output=withContext(Dispatchers.IO){if(zip)makeZip(context,files) else makeTextPdf(context,input)}
                        result="Export ready • "+String.format(Locale.ROOT,"%.2f KB",output!!.length()/1024.0)
                    }
                    ready=true
                }catch(e:Exception){result="Error: "+(e.message?:"Operation failed");error=true}
                finally{busy=false}
            }
        },modifier=Modifier.fillMaxWidth()){Text(if(busy)"Processing…" else if(checksum)"Calculate checksum" else "Create file")}}
        if(result.isNotBlank())item{Card(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text(result,color=if(error)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface);if(checksum&&!error)TextButton(onClick={clipboard.setText(AnnotatedString(result))}){Text("Copy result")}}}}
        if(!checksum)item{OutlinedButton(enabled=output!=null&&!busy,onClick={saveFile()},modifier=Modifier.fillMaxWidth()){Text("Save file")}}
    }
}

private fun hashFile(context:Context,uri:Uri,algorithm:String):String {
    val digest=MessageDigest.getInstance(algorithm)
    (context.contentResolver.openInputStream(uri)?:error("Cannot read file")).use{input->
        val bytes=ByteArray(65536)
        while(true){val n=input.read(bytes);if(n<0)break;digest.update(bytes,0,n)}
    }
    return digest.digest().joinToString(""){String.format(Locale.ROOT,"%02x",it.toInt() and 255)}
}
private fun makeZip(context:Context,uris:List<Uri>):File {
    val file=File.createTempFile("toolnexa-",".zip",context.cacheDir)
    try{
        val names=mutableSetOf<String>()
        var total=0L
        ZipOutputStream(FileOutputStream(file)).use{zip->
            uris.forEachIndexed{i,uri->
                val original=context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{c->if(c.moveToFirst())c.getString(0) else null}
                val safe=original.orEmpty().substringAfterLast('/').substringAfterLast('\\').replace(Regex("[\\p{Cntrl}]"),"_").take(180).let{if(it.isBlank()||it=="."||it=="..")"file-"+(i+1) else it}
                var name=safe;var n=2
                while(!names.add(name)){name=(n++).toString()+"-"+safe}
                zip.putNextEntry(ZipEntry(name))
                (context.contentResolver.openInputStream(uri)?:error("Cannot read "+safe)).use{input->
                    val bytes=ByteArray(65536)
                    while(true){val read=input.read(bytes);if(read<0)break;total+=read;require(total<=MAX_ZIP_BYTES){"100 MB total input limit exceeded"};zip.write(bytes,0,read)}
                }
                zip.closeEntry()
            }
        }
        return file
    }catch(e:Exception){file.delete();throw e}
}
private fun makeTextPdf(context:Context,input:String):File {
    require(input.length<=100000){"Text limit is 100,000 characters"}
    require(input.all{it=='\n'||it=='\r'||it=='\t'||it.code in 32..126}){"This preview supports basic Latin text only"}
    val file=File.createTempFile("toolnexa-",".pdf",context.cacheDir)
    val doc=PdfDocument()
    try{
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{textSize=12f;typeface=Typeface.create(Typeface.MONOSPACE,Typeface.NORMAL)}
        val lines=input.replace("\r\n","\n").replace('\r','\n').replace("\t","    ").lines().flatMap{if(it.isEmpty())listOf("") else it.chunked(70)}
        lines.chunked(44).forEachIndexed{i,group->
            val page=doc.startPage(PdfDocument.PageInfo.Builder(595,842,i+1).create())
            group.forEachIndexed{j,line->page.canvas.drawText(line,40f,55f+j*16f,paint)}
            page.canvas.drawText("Page "+(i+1),40f,805f,paint)
            doc.finishPage(page)
        }
        file.outputStream().use{doc.writeTo(it)}
        return file
    }catch(e:Exception){file.delete();throw e}finally{doc.close()}
}

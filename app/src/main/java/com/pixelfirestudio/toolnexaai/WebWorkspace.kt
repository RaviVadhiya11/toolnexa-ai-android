package com.pixelfirestudio.toolnexaai

import android.net.Uri
import android.graphics.Bitmap
import android.webkit.*
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val ORIGIN="https://toolnexaai.com"
private const val MAX_EXPORT=16*1024*1024
private const val EDITOR_CHROME_SCRIPT = """(function(){if(window.top!==window.self||location.origin!=='https://toolnexaai.com')return;const apply=()=>{if(document.getElementById('nexa-native-workspace-css'))return;const root=document.head||document.documentElement;if(!root)return;const s=document.createElement('style');s.id='nexa-native-workspace-css';s.textContent="html body .premium-shell > #flagship-workspace-drawer,\nhtml body .premium-shell > .premium-menu-backdrop,\nhtml body .premium-shell > .site-skip-link,\nhtml body .premium-shell > .premium-mobile-nav,\nhtml body .premium-shell > .premium-main > .flagship-top,\nhtml body .premium-shell > .premium-main > .editorial-footer,\nhtml body .premium-shell > .premium-main > .studio-premium-nav,\nhtml body .tool-search-guide .tool-related-grid { display:none !important; }\nhtml body .premium-shell { display:block !important; min-height:100vh !important; padding:0 !important; }\nhtml body .premium-shell > .premium-main { width:100% !important; max-width:none !important; margin:0 !important; padding:14px 12px 24px !important; min-width:0 !important; }\n";root.appendChild(s);};apply();if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',apply,{once:true});})();"""
private fun trusted(uri:Uri):Boolean =
    uri.scheme=="https" && uri.host=="toolnexaai.com" && (uri.port==-1||uri.port==443) && uri.userInfo==null
private fun blockedPath(uri:Uri):Boolean {
    val p=uri.path.orEmpty().lowercase()
    return listOf("/pricing","/checkout","/subscribe","/billing","/api/paypal").any{p==it||p.startsWith("$it/")}
}
@Composable internal fun WebWorkspace(tool:Tool,back:()->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var view by remember { mutableStateOf<WebView?>(null) }
    var chooser by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var showMenu by remember { mutableStateOf(false) }
    var confirmReload by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var payload by remember { mutableStateOf<ByteArray?>(null) }
    var exportName by remember { mutableStateOf("ToolNexa-export") }
    var exporting by remember { mutableStateOf(false) }
    var closed by remember { mutableStateOf(false) }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){result->
        chooser?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.resultCode,result.data))
        chooser=null
    }
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->
        val bytes=payload
        if(uri!=null&&bytes!=null) {
            exporting=true
            scope.launch{
                try{withContext(Dispatchers.IO){context.contentResolver.openOutputStream(uri,"w")?.use{it.write(bytes)}?:error("Unable to open file")};message="File saved successfully"}
                catch(e:Exception){message="Save failed: "+(e.message?:"Unknown error")}
                finally{payload=null;exporting=false}
            }
        }else {payload=null;exporting=false}
    }
    fun goBack(){val w=view;if(w!=null&&w.canGoBack())w.goBack() else back()}
    BackHandler {goBack()}
    DisposableEffect(Unit){onDispose{
        closed=true
        chooser?.onReceiveValue(null);chooser=null
        view?.apply{stopLoading();setDownloadListener(null);webChromeClient=null;destroy()}
        payload=null
    }}
    if(payload!=null&&!exporting) AlertDialog(onDismissRequest={payload=null},title={Text("Export ready")},text={Text("Save "+exportName+" to a folder on your device.")},confirmButton={Button(onClick={exporting=true;save.launch(exportName)}){Text("Save file")}},dismissButton={TextButton(onClick={payload=null}){Text("Cancel")}})
    if(confirmReload) AlertDialog(onDismissRequest={confirmReload=false},title={Text("Refresh workspace?")},text={Text("Unsaved edits may be lost.")},confirmButton={Button(onClick={confirmReload=false;message="";exporting=false;view?.reload()}){Text("Refresh")}},dismissButton={TextButton(onClick={confirmReload=false}){Text("Cancel")}})
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Surface(tonalElevation=3.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal=8.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically){
                TextButton(onClick=back){Text("‹ Tools")}
                Column(Modifier.weight(1f)){
                    Text(tool.title,fontWeight=FontWeight.Bold,maxLines=2)
                    Text("TOOLNEXA • STUDIO",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                }
                Box {
                    TextButton(onClick={showMenu=true}){Text("Options")}
                    DropdownMenu(expanded=showMenu,onDismissRequest={showMenu=false}) {
                        DropdownMenuItem(text={Text("Refresh workspace")},onClick={showMenu=false;confirmReload=true})
                        DropdownMenuItem(text={Text("Return to tools")},onClick={showMenu=false;back()})
                    }
                }
            }
        }
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(message.isNotBlank()) Surface(color=MaterialTheme.colorScheme.secondaryContainer){
            Row(Modifier.fillMaxWidth().padding(8.dp),verticalAlignment=Alignment.CenterVertically){
                Text(message,Modifier.weight(1f),color=MaterialTheme.colorScheme.onSecondaryContainer,style=MaterialTheme.typography.bodySmall)
                TextButton(onClick={message=""}){Text("Close")}
            }
        }
        AndroidView(modifier=Modifier.weight(1f).fillMaxWidth(),factory={ctx->
            WebView(ctx).apply{
                settings.javaScriptEnabled=true
                settings.domStorageEnabled=true
                settings.allowFileAccess=false
                settings.allowContentAccess=false
                settings.mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.javaScriptCanOpenWindowsAutomatically=false
                settings.setSupportMultipleWindows(false)
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this,false)
                if(WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    WebViewCompat.addDocumentStartJavaScript(this,EDITOR_CHROME_SCRIPT,setOf(ORIGIN))
                }
                webViewClient=object:WebViewClient(){
                    override fun shouldOverrideUrlLoading(v:WebView,request:WebResourceRequest):Boolean{
                        val u=request.url
                        if(!request.isForMainFrame)return false
                        if(!trusted(u)||blockedPath(u)){message="This link is unavailable inside the test workspace.";return true}
                        return false
                    }
                    override fun onPageStarted(v:WebView,url:String?,favicon:Bitmap?){loading=true;if(url!=null&&(!trusted(Uri.parse(url))||blockedPath(Uri.parse(url)))){v.stopLoading();message="Navigation blocked.";loading=false}}
                    override fun onPageFinished(v:WebView,url:String?){
                        if(url!=null&&trusted(Uri.parse(url)))v.evaluateJavascript(EDITOR_CHROME_SCRIPT,null)
                        loading=false
                    }
                    override fun onReceivedError(v:WebView,request:WebResourceRequest,error:WebResourceError){if(request.isForMainFrame){loading=false;message="Unable to load the online workspace. Check your connection and reload."}}
                    override fun onReceivedHttpError(v:WebView,request:WebResourceRequest,response:WebResourceResponse){if(request.isForMainFrame){loading=false;message="Workspace returned HTTP "+response.statusCode}}
                }
                webChromeClient=object:WebChromeClient(){
                    override fun onShowFileChooser(v:WebView,callback:ValueCallback<Array<Uri>>,params:FileChooserParams):Boolean{
                        chooser?.onReceiveValue(null);chooser=callback
                        return try{picker.launch(params.createIntent());true}catch(e:Exception){chooser?.onReceiveValue(null);chooser=null;message="No compatible file picker.";true}
                    }
                    override fun onPermissionRequest(request:PermissionRequest){request.deny();message="Camera or microphone access is not enabled for online tools in this preview."}
                }
                if(WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)){
                    WebViewCompat.addWebMessageListener(this,"NexaExport",setOf(ORIGIN)){_,msg,source,isMain,_->
                        if(isMain&&trusted(source)&&!closed){
                            try{
                                val data=msg.data.orEmpty()
                                require(data.length<=MAX_EXPORT*4/3+8192){"Export exceeds 16 MB"}
                                val obj=JSONObject(data)
                                if(obj.has("error")){message=obj.getString("error").take(240);exporting=false}
                                else if(exporting&&payload==null){
                                    val bytes=Base64.decode(obj.getString("data"),Base64.DEFAULT)
                                    require(bytes.size<=MAX_EXPORT){"Export exceeds 16 MB"}
                                    exportName=obj.optString("name","ToolNexa-export").replace(Regex("[^a-zA-Z0-9._ -]"),"_").take(120).let{if(it.isBlank()||it=="."||it=="..")"ToolNexa-export" else it}
                                    payload=bytes;exporting=false
                                }
                            }catch(e:Exception){message="Export unavailable: "+(e.message?:"Invalid file");exporting=false}
                        }
                    }
                    setDownloadListener{url,_,disposition,_,length->
                        if(exporting||payload!=null){message="Complete the current export first."}
                        else if(length>MAX_EXPORT){message="Online exports are limited to 16 MB in this preview."}
                        else if(!trusted(Uri.parse(this.url.orEmpty()))){message="Untrusted workspace."}
                        else {
                            val safeUrl=Uri.parse(url)
                            if(!trusted(safeUrl)&&!url.startsWith("blob:"+ORIGIN+"/")&&!url.startsWith("data:")){message="External downloads are not supported."}
                            else{
                                exporting=true
                                val name=URLUtil.guessFileName(url,disposition,null)
                                val js="(async()=>{try{const response=await fetch("+JSONObject.quote(url)+");if(!response.ok)throw new Error('Download failed');const blob=await response.blob();if(blob.size>"+MAX_EXPORT+")throw new Error('Export exceeds 16 MB');const reader=new FileReader();reader.onload=()=>NexaExport.postMessage(JSON.stringify({name:"+JSONObject.quote(name)+",data:String(reader.result).split(',')[1]}));reader.onerror=()=>NexaExport.postMessage(JSON.stringify({error:'Unable to read file'}));reader.readAsDataURL(blob);}catch(e){NexaExport.postMessage(JSON.stringify({error:String(e.message||e)}));}})();"
                                evaluateJavascript(js,null)
                            }
                        }
                    }
                }else setDownloadListener{_,_,_,_,_->message="Update Android System WebView to enable in-app file exports."}
                view=this
                loadUrl(ORIGIN+tool.path)
            }
        })
    }
}

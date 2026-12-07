package br.com.ale.minhasfinancas;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.webkit.*;
import android.view.*;
import android.widget.*;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.util.Base64;
import java.io.*;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final String URL = "https://aleservicosesolucoes-cmyk.github.io/financas-do-casal/";
    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private boolean receiptChooser;
    private Uri cameraUri;
    private void clearCamera(){if(cameraUri!=null){try{getContentResolver().delete(cameraUri,null,null);}catch(Exception ignored){}cameraUri=null;}}
    private String shareMime, sharePayload;
    private int shareGeneration;
    private boolean delivering;
    private static final int MAX_RECEIPT=15*1024*1024;
    private boolean trusted(Uri u) {
        return u!=null && "https".equals(u.getScheme()) && "aleservicosesolucoes-cmyk.github.io".equals(u.getHost()) && u.getPath()!=null && u.getPath().startsWith("/financas-do-casal/");
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        BankNotifications.disable(this);
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(249,234,243));
        setContentView(web);
        if(android.os.Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::handleAppBack);
        if(android.os.Build.VERSION.SDK_INT>=35) web.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets s=i.getInsets(WindowInsets.Type.systemBars());v.setPadding(s.left,s.top,s.right,s.bottom);return i;});
        WebSettings s=web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true);
        s.setUserAgentString(s.getUserAgentString()+" MinhasFinancasNative/4");
        s.setAllowFileAccess(false); s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        CookieManager.getInstance().setAcceptCookie(true);
        web.setWebViewClient(new WebViewClient(){
            @Override public void onPageFinished(WebView v,String url){super.onPageFinished(v,url);deliverShare();}
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
                if(!r.isForMainFrame() || trusted(r.getUrl())) return false;
                Uri target=r.getUrl();
                if("minhasfinancas".equals(target.getScheme())){
                    if(v.getUrl()!=null && trusted(Uri.parse(v.getUrl())) && "assistente".equals(target.getHost())){
                        String action=target.getPath();
                        if("/lembrete-ativar".equals(action)) enableReminder();
                        else if("/lembrete-desativar".equals(action)){ReminderReceiver.cancel(MainActivity.this);Toast.makeText(MainActivity.this,"Lembrete desativado.",Toast.LENGTH_SHORT).show();}
                        else if("/voz".equals(action)) startVoice();
                        else if("/camera".equals(action)) {try{openCamera();}catch(Exception e){clearCamera();Toast.makeText(MainActivity.this,"Não foi possível abrir a câmera.",Toast.LENGTH_LONG).show();}}
                        else if("/galeria".equals(action)||"/pdf".equals(action)) openReceiptPicker("/pdf".equals(action)?"application/pdf":"image/*");
                    }
                    return true;
                }
                if("https".equals(r.getUrl().getScheme())) new AlertDialog.Builder(MainActivity.this).setTitle("Abrir no navegador").setMessage("Links externos abrem no navegador. Para entrar neste APK, prefira e-mail e senha.").setPositiveButton("Abrir",(d,w)->{try{startActivity(new Intent(Intent.ACTION_VIEW,r.getUrl()));}catch(Exception e){}}).setNegativeButton("Cancelar",null).show();
                return true;
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){
                if(r.isForMainFrame()) new AlertDialog.Builder(MainActivity.this).setTitle("Sem acesso ao aplicativo").setMessage("Verifique sua conexão e tente novamente.").setPositiveButton("Recarregar",(d,w)->web.loadUrl(URL)).setNegativeButton("Fechar",null).show();
            }
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams params){
                if(fileCallback!=null)fileCallback.onReceiveValue(null);
                fileCallback=cb;
                receiptChooser=false;
                for(String type:params.getAcceptTypes())if(type!=null && type.contains("application/pdf"))receiptChooser=true;
                try{
                    if(receiptChooser){
                        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        pick.addCategory(Intent.CATEGORY_OPENABLE);
                        pick.setType("*/*");
                        pick.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","application/pdf"});
                        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivityForResult(pick,101);
                    }else if(params.isCaptureEnabled()){
                        receiptChooser=true;
                        openCamera();
                    }else startActivityForResult(params.createIntent(),101);
                    return true;
                }catch(Exception e){clearCamera();fileCallback=null;receiptChooser=false;cb.onReceiveValue(null);Toast.makeText(MainActivity.this,"Não foi possível abrir o seletor de arquivos ou a câmera.",Toast.LENGTH_LONG).show();return true;}
            }
        });
        web.setDownloadListener((url,ua,disposition,mime,length)->{
            Toast.makeText(this,"Para exportar o backup, use a versão web por enquanto.",Toast.LENGTH_LONG).show();
        });
        if(state==null || web.restoreState(state)==null) web.loadUrl(URL);
        if(state==null) receiveShare(getIntent());
    }
    private void enableReminder(){
        if(android.os.Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},205);return;}
        ReminderReceiver.enable(this);Toast.makeText(this,"Lembrete diário ativado.",Toast.LENGTH_SHORT).show();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){super.onRequestPermissionsResult(code,permissions,results);if(code==205&&results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)enableReminder();}
    private void openCamera() throws Exception {
        clearCamera();
        Intent capture=new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
        if(android.os.Build.VERSION.SDK_INT>=29){
            android.content.ContentValues values=new android.content.ContentValues();
            values.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME,"minhas-financas-"+System.currentTimeMillis()+".jpg");
            values.put(android.provider.MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
            values.put(android.provider.MediaStore.Images.Media.IS_PENDING,1);
            cameraUri=getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
            if(cameraUri!=null){
                capture.putExtra(android.provider.MediaStore.EXTRA_OUTPUT,cameraUri);
                capture.setClipData(android.content.ClipData.newRawUri("comprovante",cameraUri));
                capture.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            }
        }
        startActivityForResult(capture,102);
    }
    private void openReceiptPicker(String type){
        try{
            Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType(type);
            pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(pick,104);
        }catch(Exception e){Toast.makeText(this,"Não foi possível abrir os arquivos.",Toast.LENGTH_LONG).show();}
    }
    private void startVoice(){
        try{
            Intent speech=new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            speech.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            speech.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE,"pt-BR");
            speech.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT,"Fale seu lançamento");
            speech.putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS,1);
            startActivityForResult(speech,103);
        }catch(Exception e){Toast.makeText(this,"Reconhecimento de voz indisponível. Ative o serviço de voz do Android ou use o microfone do teclado.",Toast.LENGTH_LONG).show();}
    }
    @Override protected void onSaveInstanceState(Bundle b){web.saveState(b);super.onSaveInstanceState(b);}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);
        if(req==103){
            if(result==RESULT_OK&&data!=null){
                java.util.ArrayList<String> words=data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
                if(words!=null&&!words.isEmpty()&&web.getUrl()!=null&&trusted(Uri.parse(web.getUrl()))){
                    String voice=words.get(0);
                    if(voice.length()>500)voice=voice.substring(0,500);
                    web.evaluateJavascript("if(typeof window.financeReceiveVoice==='function')window.financeReceiveVoice("+JSONObject.quote(voice)+")",null);
                }
            }
            return;
        }
        if(req==104){if(result==RESULT_OK&&data!=null&&data.getData()!=null)queueReceipt(data.getData(),null);return;}
        if(req==102){
            if(fileCallback!=null){fileCallback.onReceiveValue(null);fileCallback=null;}
            receiptChooser=false;
            if(result==RESULT_OK){
                if(cameraUri!=null){
                    Uri uri=cameraUri;cameraUri=null;queueReceipt(uri,"image/jpeg",true);
                }else{
                    Bitmap bitmap=data!=null&&data.getExtras()!=null?(Bitmap)data.getExtras().get("data"):null;
                    if(bitmap!=null){try(ByteArrayOutputStream out=new ByteArrayOutputStream()){bitmap.compress(Bitmap.CompressFormat.JPEG,90,out);shareGeneration++;shareMime="image/jpeg";sharePayload=Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);deliverShare();}catch(Exception e){Toast.makeText(this,"Não foi possível abrir a foto.",Toast.LENGTH_LONG).show();}finally{bitmap.recycle();}}
                }
            }else clearCamera();
            return;
        }
        if(req==101 && fileCallback!=null){Uri[] selected=WebChromeClient.FileChooserParams.parseResult(result,data);ValueCallback<Uri[]> cb=fileCallback;fileCallback=null;if(receiptChooser && selected!=null && selected.length>0){cb.onReceiveValue(null);queueReceipt(selected[0],null);}else cb.onReceiveValue(selected);receiptChooser=false;}}

    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);receiveShare(intent);}
    private void receiveShare(Intent intent){
        if(intent==null||!Intent.ACTION_SEND.equals(intent.getAction()))return;
        try{
            Uri uri=(Uri)intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if(uri==null&&intent.getClipData()!=null&&intent.getClipData().getItemCount()>0)uri=intent.getClipData().getItemAt(0).getUri();
            if(uri!=null){queueReceipt(uri,intent.getType());return;}
            CharSequence text=intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if(text!=null&&!text.toString().trim().isEmpty()){shareGeneration++;shareMime="text/plain";sharePayload=text.toString().substring(0,Math.min(500,text.length()));deliverShare();}
            else Toast.makeText(this,"Nenhum comprovante recebido.",Toast.LENGTH_LONG).show();
        }catch(Exception e){Toast.makeText(this,"Não foi possível receber o comprovante.",Toast.LENGTH_LONG).show();}
    }
    private byte[] readBounded(Uri uri)throws IOException{
        if(uri==null||!"content".equals(uri.getScheme()))throw new IOException("URI inválida");
        try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            if(in==null)throw new IOException("Arquivo indisponível");
            byte[] buffer=new byte[8192];int n,total=0;while((n=in.read(buffer))!=-1){total+=n;if(total>MAX_RECEIPT)throw new IOException("Arquivo muito grande");out.write(buffer,0,n);}return out.toByteArray();
        }
    }
    private Bitmap receiptBitmap(byte[] bytes,String mime)throws IOException{
        if("application/pdf".equals(mime)||(bytes.length>=5&&bytes[0]==37&&bytes[1]==80&&bytes[2]==68&&bytes[3]==70&&bytes[4]==45)){
            File temp=File.createTempFile("receipt-",".pdf",getCacheDir());
            try{
                try(FileOutputStream out=new FileOutputStream(temp)){out.write(bytes);}
                try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(temp,ParcelFileDescriptor.MODE_READ_ONLY);PdfRenderer renderer=new PdfRenderer(fd)){
                    if(renderer.getPageCount()<1)throw new IOException("PDF vazio");
                    try(PdfRenderer.Page page=renderer.openPage(0)){
                        double scale=Math.min(2.5,1800.0/Math.max(page.getWidth(),page.getHeight()));
                        Bitmap bitmap=Bitmap.createBitmap(Math.max(1,(int)(page.getWidth()*scale)),Math.max(1,(int)(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                        bitmap.eraseColor(Color.WHITE);page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);return bitmap;
                    }
                }
            }finally{temp.delete();}
        }
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
        if(bounds.outWidth<1||bounds.outHeight<1)throw new IOException("Imagem inválida");
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=1;while(Math.max(bounds.outWidth,bounds.outHeight)/opts.inSampleSize>2000)opts.inSampleSize*=2;
        Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);if(bitmap==null)throw new IOException("Imagem inválida");return bitmap;
    }
    private void queueReceipt(Uri uri,String hint){queueReceipt(uri,hint,false);}
    private void queueReceipt(Uri uri,String hint,boolean deleteAfter){
        final int generation=++shareGeneration;shareMime=null;sharePayload=null;
        new Thread(()->{try{
            String mime=getContentResolver().getType(uri);if(mime==null)mime=hint;
            byte[] bytes=readBounded(uri);Bitmap bitmap=receiptBitmap(bytes,mime);
            String encoded;try(ByteArrayOutputStream out=new ByteArrayOutputStream()){if(!bitmap.compress(Bitmap.CompressFormat.JPEG,85,out))throw new IOException("Imagem inválida");encoded=Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);}finally{bitmap.recycle();}
            runOnUiThread(()->{if(generation!=shareGeneration||isFinishing())return;shareMime="image/jpeg";sharePayload=encoded;deliverShare();});
        }catch(Exception e){runOnUiThread(()->{if(generation==shareGeneration)Toast.makeText(this,"Não foi possível abrir o comprovante. Use uma imagem ou PDF de até 15 MB.",Toast.LENGTH_LONG).show();});}finally{if(deleteAfter)try{getContentResolver().delete(uri,null,null);}catch(Exception ignored){}}}).start();
    }
    private void deliverShare(){
        if(delivering||sharePayload==null||web==null||web.getUrl()==null||!trusted(Uri.parse(web.getUrl())))return;
        final int generation=shareGeneration;
        delivering=true;
        web.evaluateJavascript("(typeof window.financeReceiveShared==='function' && window.financeReceiveShared("+JSONObject.quote(shareMime)+","+JSONObject.quote(sharePayload)+"))",result->{
            delivering=false;
            if(generation==shareGeneration&&"true".equals(result)){sharePayload=null;shareMime=null;}
            if(sharePayload!=null&&!isFinishing())web.postDelayed(this::deliverShare,700);
        });
    }
    private boolean handlingBack;
    private void navigateBack(){if(web.canGoBack())web.goBack();else new AlertDialog.Builder(this).setMessage("Fechar Minhas Finanças?").setPositiveButton("Sim",(d,w)->finish()).setNegativeButton("Não",null).show();}
    @Override public void onBackPressed(){handleAppBack();}
    private void handleAppBack(){
        if(handlingBack||isFinishing())return;
        if(web==null||web.getUrl()==null||!trusted(Uri.parse(web.getUrl()))){if(web!=null)navigateBack();return;}
        handlingBack=true;
        web.evaluateJavascript("(function(){try{if(typeof window.financeHandleBack==='function'&&window.financeHandleBack())return true;var chat=document.getElementById('financeChatDialog');if(chat&&chat.open){chat.close();return true;}}catch(e){}return false;})()",result->{handlingBack=false;if(!isFinishing()&&!"true".equals(result))navigateBack();});
    }
}

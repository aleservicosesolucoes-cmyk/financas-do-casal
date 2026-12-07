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
    private String shareMime, sharePayload;
    private int shareGeneration;
    private boolean delivering;
    private static final int MAX_RECEIPT=15*1024*1024;
    private boolean trusted(Uri u) {
        return u!=null && "https".equals(u.getScheme()) && "aleservicosesolucoes-cmyk.github.io".equals(u.getHost()) && u.getPath()!=null && u.getPath().startsWith("/financas-do-casal/");
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(249,234,243));
        setContentView(web);
        if(android.os.Build.VERSION.SDK_INT>=35) web.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets s=i.getInsets(WindowInsets.Type.systemBars());v.setPadding(s.left,s.top,s.right,s.bottom);return i;});
        WebSettings s=web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false); s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        CookieManager.getInstance().setAcceptCookie(true);
        web.setWebViewClient(new WebViewClient(){
            @Override public void onPageFinished(WebView v,String url){super.onPageFinished(v,url);deliverShare();}
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
                if(!r.isForMainFrame() || trusted(r.getUrl())) return false;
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
                try{startActivityForResult(params.createIntent(),101);return true;}catch(Exception e){fileCallback=null;cb.onReceiveValue(null);return false;}
            }
        });
        web.setDownloadListener((url,ua,disposition,mime,length)->{
            Toast.makeText(this,"Para exportar o backup, use a versão web por enquanto.",Toast.LENGTH_LONG).show();
        });
        if(state==null || web.restoreState(state)==null) web.loadUrl(URL);
        if(state==null) receiveShare(getIntent());
    }
    @Override protected void onSaveInstanceState(Bundle b){web.saveState(b);super.onSaveInstanceState(b);}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==101 && fileCallback!=null){Uri[] selected=WebChromeClient.FileChooserParams.parseResult(result,data);ValueCallback<Uri[]> cb=fileCallback;fileCallback=null;if(receiptChooser && selected!=null && selected.length>0){cb.onReceiveValue(null);queueReceipt(selected[0],null);}else cb.onReceiveValue(selected);receiptChooser=false;}}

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
    private void queueReceipt(Uri uri,String hint){
        final int generation=++shareGeneration;shareMime=null;sharePayload=null;
        new Thread(()->{try{
            String mime=getContentResolver().getType(uri);if(mime==null)mime=hint;
            byte[] bytes=readBounded(uri);Bitmap bitmap=receiptBitmap(bytes,mime);
            String encoded;try(ByteArrayOutputStream out=new ByteArrayOutputStream()){if(!bitmap.compress(Bitmap.CompressFormat.JPEG,85,out))throw new IOException("Imagem inválida");encoded=Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);}finally{bitmap.recycle();}
            runOnUiThread(()->{if(generation!=shareGeneration||isFinishing())return;shareMime="image/jpeg";sharePayload=encoded;deliverShare();});
        }catch(Exception e){runOnUiThread(()->{if(generation==shareGeneration)Toast.makeText(this,"Não foi possível abrir o comprovante. Use uma imagem ou PDF de até 15 MB.",Toast.LENGTH_LONG).show();});}}).start();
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
    @Override public void onBackPressed(){if(web.canGoBack())web.goBack();else new AlertDialog.Builder(this).setMessage("Fechar Minhas Finanças?").setPositiveButton("Sim",(d,w)->finish()).setNegativeButton("Não",null).show();}
}

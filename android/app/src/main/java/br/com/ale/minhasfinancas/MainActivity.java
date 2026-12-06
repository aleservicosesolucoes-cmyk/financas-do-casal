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

public class MainActivity extends Activity {
    private static final String URL = "https://aleservicosesolucoes-cmyk.github.io/financas-do-casal/";
    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private boolean trusted(Uri u) {
        return "https".equals(u.getScheme()) && "aleservicosesolucoes-cmyk.github.io".equals(u.getHost()) && u.getPath()!=null && u.getPath().startsWith("/financas-do-casal/");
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
                try{startActivityForResult(params.createIntent(),101);return true;}catch(Exception e){fileCallback=null;cb.onReceiveValue(null);return false;}
            }
        });
        web.setDownloadListener((url,ua,disposition,mime,length)->{
            Toast.makeText(this,"Para exportar o backup, use a versão web por enquanto.",Toast.LENGTH_LONG).show();
        });
        if(state==null || web.restoreState(state)==null) web.loadUrl(URL);
    }
    @Override protected void onSaveInstanceState(Bundle b){web.saveState(b);super.onSaveInstanceState(b);}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==101 && fileCallback!=null){fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result,data));fileCallback=null;}}
    @Override public void onBackPressed(){if(web.canGoBack())web.goBack();else new AlertDialog.Builder(this).setMessage("Fechar Minhas Finanças?").setPositiveButton("Sim",(d,w)->finish()).setNegativeButton("Não",null).show();}
}

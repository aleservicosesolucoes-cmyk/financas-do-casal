package br.com.ale.minhasfinancas;
import android.app.Notification;
import android.content.Context;
import android.content.SharedPreferences;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import org.json.*;
import java.util.*;
import java.util.regex.*;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.nio.charset.StandardCharsets;

public class BankNotifications extends NotificationListenerService {
    static final String[] NAMES={"Nubank","Inter","Banco do Brasil","Itaú","Santander","Bradesco","Caixa"};
    static final String[] PACKAGES={"com.nu.production","br.com.intermedium","br.com.bb.android","com.itau","com.santander.app","com.bradesco","br.com.gabba.Caixa"};
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("bank_import_v1",Context.MODE_PRIVATE);}
    static boolean validAccount(String a){return a!=null&&a.matches("[0-9a-fA-F-]{36}:[0-9a-fA-F-]{36}");}
    static synchronized void configure(Context c,String account,Set<String> banks){
        SharedPreferences p=prefs(c); SharedPreferences.Editor e=p.edit();
        if(!account.equals(p.getString("account","")))e.remove("queue").remove("seen");
        e.putString("account",account).putStringSet("banks",new HashSet<>(banks)).putBoolean("enabled",!banks.isEmpty()).apply();
    }
    static synchronized void disable(Context c){prefs(c).edit().clear().apply();}
    static JSONArray array(String s){try{return new JSONArray(s);}catch(Exception e){return new JSONArray();}}
    static synchronized JSONArray pending(Context c,String account){
        SharedPreferences p=prefs(c);JSONArray out=new JSONArray();
        if(!validAccount(account)||!account.equals(p.getString("account",""))||!p.getBoolean("enabled",false))return out;
        JSONArray a=array(p.getString("queue","[]"));long cutoff=System.currentTimeMillis()-7L*86400000L;
        for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&o.optLong("time")>=cutoff)out.put(o);}
        p.edit().putString("queue",out.toString()).apply();return out;
    }
    static synchronized void ack(Context c,String account,String ids){
        SharedPreferences p=prefs(c);if(!account.equals(p.getString("account","")))return;
        Set<String> done=new HashSet<>(Arrays.asList(ids.split(",")));JSONArray a=pending(c,account),out=new JSONArray();
        for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&!done.contains(o.optString("id")))out.put(o);}
        p.edit().putString("queue",out.toString()).apply();
    }
    static String norm(String s){return Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT);}
    static JSONObject parse(String bank,String title,String body,long time,String key)throws Exception{
        String raw=(title+" "+body).trim(); if(raw.length()>500)return null;
        String s=norm(raw);
        if(s.matches(".*\\b(codigo|senha|token|otp|autenticacao|verificacao|estorno|cancelad[ao]|recusad[ao]|negad[ao]|tentativa|suspeita|limite|saldo|fatura|transferencia|recebid[ao]|agendad[ao])\\b.*"))return null;
        if(!s.matches(".*\\b(compra (?:aprovada|realizada|confirmada)|pagamento (?:pix )?(?:realizado|confirmado|aprovado))\\b.*"))return null;
        Matcher a=Pattern.compile("R\\$\\s*([0-9]{1,3}(?:\\.[0-9]{3})*|[0-9]+),([0-9]{2})(?![0-9])",Pattern.CASE_INSENSITIVE).matcher(raw);
        if(!a.find())return null;long cents=Long.parseLong(a.group(1).replace(".",""))*100+Integer.parseInt(a.group(2));if(cents<=0||cents>100000000L||a.find())return null;
        String method=s.matches(".*\\bdebito\\b.*")?"Débito":s.matches(".*\\bcredito\\b.*")?"Crédito":s.matches(".*\\bpagamento pix\\b.*")?"Pix":"";
        Matcher m=Pattern.compile("(?iu)\\b(?:em|no estabelecimento|na loja)\\s+([\\p{L}][\\p{L} &.'-]{1,59})(?=\\s*(?:[,;!]|\\d|R\\$|$))").matcher(raw);
        String merchant=m.find()?m.group(1).trim():"";
        merchant=merchant.replaceAll("(?iu)\\s+(?:no|na|com|via|às|as)\\s+.*$","").trim();
        if(merchant.length()<2||norm(merchant).matches(".*\\b(cartao|conta|senha|codigo|token|debito|credito|pix|reais)\\b.*"))merchant="";
        int parts=0;Matcher installments=Pattern.compile("\\b([1-9][0-9]?)\\s*(?:x|vezes|parcelas)\\b").matcher(s);if(installments.find())parts=Integer.parseInt(installments.group(1));else if(s.contains("a vista"))parts=1;
        String id=UUID.nameUUIDFromBytes((bank+"|"+key+"|"+(time/60000L)+"|"+cents+"|"+merchant+"|"+method+"|"+parts).getBytes(StandardCharsets.UTF_8)).toString();
        return new JSONObject().put("id",id).put("bank",bank).put("merchant",merchant).put("method",method).put("parts",parts).put("cents",cents).put("time",time).put("date",new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date(time)));
    }
    @Override public void onNotificationPosted(StatusBarNotification n){
        try{
            if(n==null)return;SharedPreferences p=prefs(this);
            if(!p.getBoolean("enabled",false))return;String account=p.getString("account","");if(!validAccount(account))return;
            String pkg=n.getPackageName();if(!p.getStringSet("banks",Collections.emptySet()).contains(pkg))return;
            int index=Arrays.asList(PACKAGES).indexOf(pkg);if(index<0)return;
            Notification note=n.getNotification();if(note==null||note.extras==null||(note.flags&Notification.FLAG_GROUP_SUMMARY)!=0)return;
            CharSequence t=note.extras.getCharSequence(Notification.EXTRA_TITLE),b=note.extras.getCharSequence(Notification.EXTRA_BIG_TEXT);if(b==null)b=note.extras.getCharSequence(Notification.EXTRA_TEXT);
            JSONObject item=parse(NAMES[index],t==null?"":t.toString(),b==null?"":b.toString(),n.getPostTime(),n.getKey());
            if(item!=null)enqueue(this,account,pkg,item);
        }catch(Exception ignored){}
    }
    private static synchronized void enqueue(Context c,String account,String pkg,JSONObject item)throws Exception{
        SharedPreferences p=prefs(c);if(!account.equals(p.getString("account",""))||!p.getBoolean("enabled",false)||!p.getStringSet("banks",Collections.emptySet()).contains(pkg))return;
        JSONArray q=pending(c,account);JSONObject seen;try{seen=new JSONObject(p.getString("seen","{}"));}catch(Exception e){seen=new JSONObject();}
        long now=System.currentTimeMillis();Iterator<String> it=seen.keys();while(it.hasNext()){String k=it.next();if(seen.optLong(k)<now-86400000L)it.remove();}
        String id=item.getString("id");if(seen.has(id)||q.length()>=100)return;for(int i=0;i<q.length();i++){if(id.equals(q.optJSONObject(i).optString("id")))return;}
        q.put(item);seen.put(id,now);p.edit().putString("queue",q.toString()).putString("seen",seen.toString()).apply();
    }
}
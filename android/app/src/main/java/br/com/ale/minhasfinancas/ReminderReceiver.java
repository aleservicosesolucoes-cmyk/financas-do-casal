package br.com.ale.minhasfinancas;
import android.app.*;
import android.content.*;
import android.os.Build;
import java.util.Calendar;
public class ReminderReceiver extends BroadcastReceiver {
    private static final String CHANNEL="finance_daily_reminder";
    private static final String ACTION="br.com.ale.minhasfinancas.DAILY_REMINDER";
    private static PendingIntent alarm(Context c){return PendingIntent.getBroadcast(c,207,new Intent(c,ReminderReceiver.class).setAction(ACTION),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    static void enable(Context c){c.getSharedPreferences("reminder",0).edit().putBoolean("enabled",true).apply();schedule(c);}
    static void cancel(Context c){c.getSharedPreferences("reminder",0).edit().putBoolean("enabled",false).apply();((AlarmManager)c.getSystemService(Context.ALARM_SERVICE)).cancel(alarm(c));((NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(207);}
    static void schedule(Context c){Calendar time=Calendar.getInstance();time.set(Calendar.HOUR_OF_DAY,9);time.set(Calendar.MINUTE,0);time.set(Calendar.SECOND,0);time.set(Calendar.MILLISECOND,0);if(time.getTimeInMillis()<=System.currentTimeMillis())time.add(Calendar.DAY_OF_YEAR,1);((AlarmManager)c.getSystemService(Context.ALARM_SERVICE)).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,time.getTimeInMillis(),alarm(c));}
    @Override public void onReceive(Context c,Intent intent){if(!c.getSharedPreferences("reminder",0).getBoolean("enabled",false))return;schedule(c);if(!ACTION.equals(intent.getAction()))return;if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
        NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);if(Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Lembretes financeiros",NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent open=PendingIntent.getActivity(c,208,new Intent(c,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,CHANNEL):new Notification.Builder(c);
        nm.notify(207,b.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Minhas Finanças").setContentText("Confira suas contas, orçamento e lançamentos de hoje.").setContentIntent(open).setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).build());}
}
package br.com.minhastarefas;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.database.DatabaseUtils;
import android.os.Build;

import java.util.Calendar;

/** Lembrete diário: "Você tem X tarefas pendentes". */
public class Lembrete extends BroadcastReceiver {
    static final int HORA = 9;
    private static final String CANAL = "lembrete";

    /** Agenda (ou reagenda) o alarme diário. Chamar ao abrir o app e após reiniciar o aparelho. */
    static void agendar(Context context) {
        Calendar quando = Calendar.getInstance();
        quando.set(Calendar.HOUR_OF_DAY, HORA);
        quando.set(Calendar.MINUTE, 0);
        quando.set(Calendar.SECOND, 0);
        if (quando.getTimeInMillis() <= System.currentTimeMillis()) quando.add(Calendar.DAY_OF_MONTH, 1);
        PendingIntent pi = PendingIntent.getBroadcast(context, 0, new Intent(context, Lembrete.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        // Janela de 30 min (o repetitivo inexato deixava atrasar até 18 h); o próximo dia é agendado em onReceive.
        ((AlarmManager) context.getSystemService(Context.ALARM_SERVICE))
                .setWindow(AlarmManager.RTC_WAKEUP, quando.getTimeInMillis(), 30 * 60 * 1000L, pi);
    }

    static String texto(long n) {
        return n == 1 ? "Você tem 1 tarefa pendente" : "Você tem " + n + " tarefas pendentes";
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        agendar(context);
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        long n;
        try (MainActivity.Banco db = new MainActivity.Banco(context)) {
            n = DatabaseUtils.longForQuery(db.getReadableDatabase(), "SELECT COUNT(*) FROM tarefa WHERE feita = 0", null);
        }
        if (n == 0) return;

        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(CANAL, "Lembrete diário", NotificationManager.IMPORTANCE_DEFAULT));
            b = new Notification.Builder(context, CANAL);
        } else {
            b = new Notification.Builder(context);
        }
        PendingIntent abrir = PendingIntent.getActivity(context, 0, new Intent(context, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        nm.notify(1, b.setSmallIcon(R.drawable.ic_notificacao)
                .setContentTitle("Tarefas")
                .setContentText(texto(n))
                .setContentIntent(abrir)
                .setAutoCancel(true)
                .build());
    }
}

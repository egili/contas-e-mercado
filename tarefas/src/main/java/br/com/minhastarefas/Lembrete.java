package br.com.minhastarefas;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.os.Build;

import java.util.Calendar;

/** Lembrete diário ("Você tem X tarefas pendentes") e, na Agenda Médica, aviso na véspera de cada item. */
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

    @Override
    public void onReceive(Context context, Intent intent) {
        agendar(context);
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        Calendar amanha = Calendar.getInstance();
        amanha.add(Calendar.DAY_OF_MONTH, 1);
        try (MainActivity.Banco db = new MainActivity.Banco(context)) {
            int n = (int) DatabaseUtils.longForQuery(db.getReadableDatabase(), "SELECT COUNT(*) FROM tarefa WHERE feita = 0", null);
            if (n > 0) avisar(context, 1, MainActivity.plural(context, R.plurals.lembrete, n));
            try (Cursor c = db.getReadableDatabase().rawQuery("SELECT id, descricao, hora FROM tarefa WHERE feita = 0 AND data = ?",
                    new String[]{MainActivity.iso(amanha)})) {
                // Um aviso por item, com id próprio para não substituir os outros.
                while (c.moveToNext()) avisar(context, 1000 + c.getInt(0),
                        "Amanhã" + (c.getString(2).isEmpty() ? "" : " às " + c.getString(2)) + ": " + c.getString(1));
            }
        }
    }

    private static void avisar(Context context, int id, String texto) {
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
        nm.notify(id, b.setSmallIcon(R.drawable.ic_notificacao)
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(texto)
                .setContentIntent(abrir)
                .setAutoCancel(true)
                .build());
    }
}

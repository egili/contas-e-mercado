package br.com.minhascontas;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.os.Bundle;
import android.view.View;
import android.widget.CheckBox;
import android.widget.ListView;
import android.widget.SimpleCursorAdapter;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends Activity {
    private final Calendar mes = Calendar.getInstance();
    private Db db;
    private SimpleCursorAdapter adapter;
    private TextView txtMes;
    private TextView txtTotal;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        db = new Db(this);
        mes.set(Calendar.DAY_OF_MONTH, 1);
        txtMes = findViewById(R.id.mes);
        txtTotal = findViewById(R.id.total);

        adapter = new SimpleCursorAdapter(this, R.layout.item_pagamento, null,
                new String[]{"descricao", "data", "centavos", "pago"},
                new int[]{R.id.descricao, R.id.detalhe, R.id.valor, R.id.pago}, 0);
        boolean marcarPago = getResources().getBoolean(R.bool.marcar_pago);
        adapter.setViewBinder((view, c, coluna) -> {
            String nome = c.getColumnName(coluna);
            if (nome.equals("data")) {
                String banco = c.getString(c.getColumnIndexOrThrow("banco"));
                String quem = c.getString(c.getColumnIndexOrThrow("quem"));
                ((TextView) view).setText(Db.dataBr(c.getString(coluna))
                        + (quem.isEmpty() ? "" : "  •  " + quem)
                        + (banco.isEmpty() ? "" : "  •  " + banco));
                return true;
            }
            if (nome.equals("centavos")) {
                ((TextView) view).setText(Db.reais(c.getLong(coluna)));
                // Previsão (não paga) fica cinza, porque não entra no total.
                ((TextView) view).setTextColor(c.getInt(c.getColumnIndexOrThrow("pago")) == 1 ? 0xFF222222 : 0xFF999999);
                return true;
            }
            if (nome.equals("pago")) {
                CheckBox caixa = (CheckBox) view;
                long id = c.getLong(c.getColumnIndexOrThrow("_id"));
                caixa.setVisibility(marcarPago ? View.VISIBLE : View.GONE);
                caixa.setChecked(c.getInt(coluna) == 1);
                caixa.setText(caixa.isChecked() ? "Pago" : "Não pago");
                caixa.setOnClickListener(v -> {
                    ContentValues valores = new ContentValues();
                    valores.put("pago", caixa.isChecked() ? 1 : 0);
                    db.getWritableDatabase().update("pagamento", valores, "id = ?", new String[]{String.valueOf(id)});
                    carregar();
                });
                return true;
            }
            return false;
        });
        ListView lista = findViewById(R.id.lista);
        lista.setEmptyView(findViewById(R.id.vazio));
        lista.setAdapter(adapter);
        lista.setOnItemClickListener((pai, v, pos, id) -> abrir(id));

        findViewById(R.id.anotar).setOnClickListener(v -> abrir(0));
        findViewById(R.id.anterior).setOnClickListener(v -> mudarMes(-1));
        findViewById(R.id.proximo).setOnClickListener(v -> mudarMes(1));
        findViewById(R.id.porBanco).setOnClickListener(v -> mostrarPorBanco());
        if (!getResources().getBoolean(R.bool.pedir_forma)) findViewById(R.id.porBanco).setVisibility(View.GONE);
        findViewById(R.id.enviar).setOnClickListener(v -> enviarCopia());
    }

    @Override
    protected void onResume() {
        super.onResume();
        carregar();
    }

    @Override
    protected void onDestroy() {
        adapter.changeCursor(null);
        db.close();
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        // Mostra o mês do pagamento que acabou de ser salvo.
        if (resultCode == RESULT_OK && data != null && data.hasExtra("data")) {
            String iso = data.getStringExtra("data");
            mes.set(Integer.parseInt(iso.substring(0, 4)), Integer.parseInt(iso.substring(5, 7)) - 1, 1);
        }
    }

    private void abrir(long id) {
        startActivityForResult(new Intent(this, EditActivity.class).putExtra("id", id), 1);
    }

    private void mudarMes(int quantos) {
        mes.add(Calendar.MONTH, quantos);
        carregar();
    }

    private String[] filtroMes() {
        return new String[]{String.format(Locale.US, "%04d-%02d%%", mes.get(Calendar.YEAR), mes.get(Calendar.MONTH) + 1)};
    }

    private String nomeMes() {
        String t = new SimpleDateFormat("MMMM 'de' yyyy", Db.BR).format(mes.getTime());
        return t.substring(0, 1).toUpperCase(Db.BR) + t.substring(1);
    }

    private void carregar() {
        txtMes.setText(nomeMes());
        adapter.changeCursor(db.getReadableDatabase().rawQuery(
                "SELECT id AS _id, descricao, data, banco, quem, centavos, pago FROM pagamento"
                        + " WHERE data LIKE ? ORDER BY data DESC, id DESC", filtroMes()));
        txtTotal.setText(Db.reais(DatabaseUtils.longForQuery(db.getReadableDatabase(),
                "SELECT COALESCE(SUM(centavos), 0) FROM pagamento WHERE pago = 1 AND data LIKE ?", filtroMes())));
    }

    private void mostrarPorBanco() {
        StringBuilder texto = new StringBuilder();
        try (Cursor c = db.getReadableDatabase().rawQuery(
                "SELECT banco, SUM(centavos) FROM pagamento WHERE pago = 1 AND banco <> '' AND data LIKE ? GROUP BY banco ORDER BY 2 DESC", filtroMes())) {
            while (c.moveToNext()) {
                texto.append(c.getString(0)).append(":  ").append(Db.reais(c.getLong(1))).append("\n\n");
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(nomeMes())
                .setMessage(texto.length() == 0 ? getString(R.string.vazio) : texto.toString().trim())
                .setPositiveButton("OK", null)
                .show();
    }

    // shortcut: envia o mês como texto (sem restaurar de volta); trocar por arquivo + importação se precisar restaurar.
    private void enviarCopia() {
        boolean marcarPago = getResources().getBoolean(R.bool.marcar_pago);
        boolean pedirForma = getResources().getBoolean(R.bool.pedir_forma);
        boolean pedirQuem = getResources().getBoolean(R.bool.pedir_quem);
        StringBuilder csv = new StringBuilder(nomeMes() + "\nData;Descrição;" + (pedirQuem ? "Quem comprou;" : "")
                + (pedirForma ? "Forma de pagamento;" : "") + "Valor" + (marcarPago ? ";Pago" : "") + "\n");
        try (Cursor c = db.getReadableDatabase().rawQuery(
                "SELECT data, descricao, banco, quem, centavos, pago FROM pagamento WHERE data LIKE ? ORDER BY data, id", filtroMes())) {
            while (c.moveToNext()) {
                csv.append(Db.dataBr(c.getString(0))).append(';')
                        .append(c.getString(1).replace(';', ',')).append(';');
                if (pedirQuem) csv.append(c.getString(3).replace(';', ',')).append(';');
                if (pedirForma) csv.append(c.getString(2).replace(';', ',')).append(';');
                csv.append(Db.paraCampo(c.getLong(4)));
                if (marcarPago) csv.append(c.getInt(5) == 1 ? ";Sim" : ";Não");
                csv.append('\n');
            }
        }
        StringBuilder total = new StringBuilder("Total pago no mês");
        for (int i = 0; i < 2 + (pedirQuem ? 1 : 0) + (pedirForma ? 1 : 0); i++) total.append(';');
        csv.append(total).append(txtTotal.getText());
        Intent envio = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.app_name) + " - " + nomeMes())
                .putExtra(Intent.EXTRA_TEXT, csv.toString());
        startActivity(Intent.createChooser(envio, "Enviar cópia por..."));
    }
}

package br.com.minhastarefas;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.ContentValues;
import android.content.Context;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SimpleCursorAdapter;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends Activity {
    static final Locale BR = new Locale("pt", "BR");
    private static final String SEM_HORA = "Hora (opcional, toque aqui)";

    private Banco db;
    private SimpleCursorAdapter adapter;
    private TextView txtColuna;
    private TextView txtContagem;
    private TextView txtVazio;
    private EditText texto;
    private Button botaoData;
    private Button botaoHora;
    private boolean pedirData;
    private boolean dataObrigatoria;
    /** Data escolhida para o novo item (yyyy-MM-dd), ou "" se ainda não escolheu. */
    private String dataNova = "";
    /** Hora escolhida para o novo item (HH:mm), ou "" se não tiver. */
    private String horaNova = "";
    /** 0 = em aberto (Pendentes / A fazer), 1 = feitas (Resolvidos / Realizados). */
    private int coluna;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        db = new Banco(this);
        pedirData = getResources().getBoolean(R.bool.pedir_data);
        dataObrigatoria = getResources().getBoolean(R.bool.data_obrigatoria);
        txtColuna = findViewById(R.id.coluna);
        txtContagem = findViewById(R.id.contagem);
        txtVazio = findViewById(R.id.vazio);
        texto = findViewById(R.id.texto);
        botaoData = findViewById(R.id.data);
        if (pedirData) {
            botaoData.setVisibility(View.VISIBLE);
            botaoData.setText(R.string.dica_data);
            botaoData.setOnClickListener(v -> escolherData(dataNova, iso -> {
                dataNova = iso;
                botaoData.setText(textoData(iso));
            }));
            botaoHora = findViewById(R.id.hora);
            botaoHora.setVisibility(View.VISIBLE);
            botaoHora.setText(SEM_HORA);
            botaoHora.setOnClickListener(v -> escolherHora(horaNova, h -> {
                horaNova = h;
                botaoHora.setText(h.isEmpty() ? SEM_HORA : "Às " + h);
            }));
        }

        adapter = new SimpleCursorAdapter(this, R.layout.item_tarefa, null,
                new String[]{"feita", "descricao", "data", "_id"},
                new int[]{R.id.feita, R.id.descricao, R.id.detalhe, R.id.apagar}, 0);
        adapter.setViewBinder((view, c, col) -> {
            if (view.getId() == R.id.detalhe) {
                String iso = c.getString(col);
                view.setVisibility(iso.isEmpty() ? View.GONE : View.VISIBLE);
                String hora = c.getString(c.getColumnIndexOrThrow("hora"));
                ((TextView) view).setText(iso.isEmpty() ? "" : dataTexto(iso, Calendar.getInstance()) + (hora.isEmpty() ? "" : " às " + hora));
                return true;
            }
            if (view.getId() == R.id.apagar) {
                long id = c.getLong(col);
                view.setOnClickListener(v -> confirmarApagar(id));
                return true;
            }
            if (view.getId() != R.id.feita) return false;
            CheckBox caixa = (CheckBox) view;
            long id = c.getLong(c.getColumnIndexOrThrow("_id"));
            caixa.setChecked(c.getInt(col) == 1);
            caixa.setOnClickListener(v -> marcar(id, caixa.isChecked()));
            return true;
        });
        ListView lista = findViewById(R.id.lista);
        lista.setEmptyView(txtVazio);
        lista.setAdapter(adapter);
        lista.setOnItemClickListener((pai, v, pos, id) -> alterar(id));

        findViewById(R.id.anterior).setOnClickListener(v -> mudarColuna(0));
        findViewById(R.id.proximo).setOnClickListener(v -> mudarColuna(1));
        findViewById(R.id.adicionar).setOnClickListener(v -> adicionar());
        texto.setOnEditorActionListener((v, acao, e) -> {
            if (acao != EditorInfo.IME_ACTION_DONE) return false;
            adicionar();
            return true;
        });
        carregar();

        Lembrete.agendar(this);
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // "Hoje"/"Amanhã" mudam com o dia.
        carregar();
    }

    @Override
    protected void onDestroy() {
        adapter.changeCursor(null);
        db.close();
        super.onDestroy();
    }

    /** "HOJE", "AMANHÃ" ou o dia da semana, seguido da data. */
    static String dataTexto(String iso, Calendar hoje) {
        Calendar d = Calendar.getInstance();
        d.clear();
        d.set(Integer.parseInt(iso.substring(0, 4)), Integer.parseInt(iso.substring(5, 7)) - 1, Integer.parseInt(iso.substring(8, 10)));
        String data = iso.substring(8, 10) + "/" + iso.substring(5, 7) + "/" + iso.substring(0, 4);
        if (iso.equals(iso(hoje))) return "HOJE, " + data;
        Calendar amanha = (Calendar) hoje.clone();
        amanha.add(Calendar.DAY_OF_MONTH, 1);
        if (iso.equals(iso(amanha))) return "AMANHÃ, " + data;
        return new SimpleDateFormat("EEEE", BR).format(d.getTime()) + ", " + data;
    }

    /** O Android trata o zero como singular em português ("0 tarefa"); aqui só o 1 é singular. */
    static String plural(Context context, int id, int n) {
        return context.getResources().getQuantityString(id, n == 1 ? 1 : 2, n);
    }

    static String iso(Calendar c) {
        return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    interface AoEscolher {
        void data(String iso);
    }

    private void escolherData(String atual, AoEscolher ao) {
        Calendar c = Calendar.getInstance();
        if (!atual.isEmpty()) {
            c.set(Integer.parseInt(atual.substring(0, 4)), Integer.parseInt(atual.substring(5, 7)) - 1, Integer.parseInt(atual.substring(8, 10)));
        }
        DatePickerDialog d = new DatePickerDialog(this, (picker, ano, mes, dia) -> {
            c.set(ano, mes, dia);
            ao.data(iso(c));
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        // Data opcional: "Sem data" limpa a data escolhida.
        if (!dataObrigatoria) d.setButton(DatePickerDialog.BUTTON_NEUTRAL, "Sem data", (x, w) -> ao.data(""));
        d.show();
    }

    private String textoData(String iso) {
        return iso.isEmpty() ? getString(R.string.dica_data) : dataTexto(iso, Calendar.getInstance());
    }

    /** Relógio de 24 h; "Sem hora" apaga a hora escolhida. */
    private void escolherHora(String atual, AoEscolher ao) {
        int h = atual.isEmpty() ? 8 : Integer.parseInt(atual.substring(0, 2));
        int m = atual.isEmpty() ? 0 : Integer.parseInt(atual.substring(3, 5));
        TimePickerDialog d = new TimePickerDialog(this,
                (picker, hora, min) -> ao.data(String.format(Locale.US, "%02d:%02d", hora, min)), h, m, true);
        d.setButton(TimePickerDialog.BUTTON_NEUTRAL, "Sem hora", (x, w) -> ao.data(""));
        d.show();
    }

    private void mudarColuna(int nova) {
        coluna = nova;
        carregar();
    }

    private void carregar() {
        boolean aberta = coluna == 0;
        txtColuna.setText(aberta ? R.string.coluna_aberta : R.string.coluna_feita);
        // Só existem duas colunas: esconde a seta que levaria para fora delas.
        findViewById(R.id.anterior).setVisibility(aberta ? View.INVISIBLE : View.VISIBLE);
        findViewById(R.id.proximo).setVisibility(aberta ? View.VISIBLE : View.INVISIBLE);
        findViewById(R.id.novaTarefa).setVisibility(aberta ? View.VISIBLE : View.GONE);
        txtVazio.setText(aberta ? R.string.vazio_aberta : R.string.vazio_feita);

        String[] filtro = {String.valueOf(coluna)};
        adapter.changeCursor(db.getReadableDatabase().rawQuery(
                "SELECT id AS _id, descricao, feita, data, hora FROM tarefa WHERE feita = ? ORDER BY "
                        + (aberta ? "data, hora, id" : "resolvida_em DESC, id DESC"), filtro));
        int n = (int) DatabaseUtils.longForQuery(db.getReadableDatabase(),
                "SELECT COUNT(*) FROM tarefa WHERE feita = ?", filtro);
        txtContagem.setText(plural(this, aberta ? R.plurals.contagem_aberta : R.plurals.contagem_feita, n));
    }

    private void adicionar() {
        String t = texto.getText().toString().trim();
        if (t.isEmpty()) {
            texto.setError(getString(R.string.erro_vazio));
            texto.requestFocus();
            return;
        }
        if (pedirData && dataObrigatoria && dataNova.isEmpty()) {
            Toast.makeText(this, "Escolha a data", Toast.LENGTH_LONG).show();
            botaoData.performClick();
            return;
        }
        ContentValues v = new ContentValues();
        v.put("descricao", t);
        v.put("data", dataNova);
        v.put("hora", horaNova);
        db.getWritableDatabase().insertOrThrow("tarefa", null, v);
        texto.setText("");
        if (pedirData) {
            dataNova = "";
            horaNova = "";
            botaoData.setText(R.string.dica_data);
            botaoHora.setText(SEM_HORA);
        }
        ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(texto.getWindowToken(), 0);
        Toast.makeText(this, R.string.adicionada, Toast.LENGTH_SHORT).show();
        carregar();
    }

    private void marcar(long id, boolean feita) {
        ContentValues v = new ContentValues();
        v.put("feita", feita ? 1 : 0);
        v.put("resolvida_em", feita ? System.currentTimeMillis() : 0);
        db.getWritableDatabase().update("tarefa", v, "id = ?", new String[]{String.valueOf(id)});
        Toast.makeText(this, feita ? R.string.movida_feita : R.string.movida_aberta, Toast.LENGTH_SHORT).show();
        carregar();
    }

    private void alterar(long id) {
        String[] arg = {String.valueOf(id)};
        String[] data = {DatabaseUtils.stringForQuery(db.getReadableDatabase(), "SELECT data FROM tarefa WHERE id = ?", arg)};
        String[] hora = {DatabaseUtils.stringForQuery(db.getReadableDatabase(), "SELECT hora FROM tarefa WHERE id = ?", arg)};
        LinearLayout campos = new LinearLayout(this);
        campos.setOrientation(LinearLayout.VERTICAL);
        int margem = (int) (20 * getResources().getDisplayMetrics().density);
        campos.setPadding(margem, margem / 2, margem, 0);
        EditText campo = new EditText(this);
        campo.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        campo.setTextSize(22);
        campo.setText(DatabaseUtils.stringForQuery(db.getReadableDatabase(), "SELECT descricao FROM tarefa WHERE id = ?", arg));
        campos.addView(campo);
        if (pedirData) {
            Button botao = new Button(this);
            botao.setAllCaps(false);
            botao.setTextSize(20);
            botao.setText(textoData(data[0]));
            botao.setOnClickListener(v -> escolherData(data[0], iso -> {
                data[0] = iso;
                botao.setText(textoData(iso));
            }));
            campos.addView(botao);
            Button botaoH = new Button(this);
            botaoH.setAllCaps(false);
            botaoH.setTextSize(20);
            botaoH.setText(hora[0].isEmpty() ? SEM_HORA : "Às " + hora[0]);
            botaoH.setOnClickListener(v -> escolherHora(hora[0], h -> {
                hora[0] = h;
                botaoH.setText(h.isEmpty() ? SEM_HORA : "Às " + h);
            }));
            campos.addView(botaoH);
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.alterar)
                .setView(campos)
                .setPositiveButton("Salvar", (d, w) -> {
                    String t = campo.getText().toString().trim();
                    if (t.isEmpty()) return;
                    ContentValues v = new ContentValues();
                    v.put("descricao", t);
                    v.put("data", data[0]);
                    v.put("hora", hora[0]);
                    db.getWritableDatabase().update("tarefa", v, "id = ?", arg);
                    carregar();
                })
                .setNeutralButton("Apagar", (d, w) -> confirmarApagar(id))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void confirmarApagar(long id) {
        String[] arg = {String.valueOf(id)};
        new AlertDialog.Builder(this)
                .setTitle(R.string.pergunta_apagar)
                .setMessage(DatabaseUtils.stringForQuery(db.getReadableDatabase(), "SELECT descricao FROM tarefa WHERE id = ?", arg))
                .setPositiveButton("Sim, apagar", (d, w) -> {
                    db.getWritableDatabase().delete("tarefa", "id = ?", arg);
                    Toast.makeText(this, R.string.apagada, Toast.LENGTH_SHORT).show();
                    carregar();
                })
                .setNegativeButton("Não", null)
                .show();
    }

    static class Banco extends SQLiteOpenHelper {
        Banco(Context context) {
            super(context, "tarefas.db", null, 3);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE tarefa (id INTEGER PRIMARY KEY AUTOINCREMENT, descricao TEXT NOT NULL,"
                    + " feita INTEGER NOT NULL DEFAULT 0, resolvida_em INTEGER NOT NULL DEFAULT 0, data TEXT NOT NULL DEFAULT '',"
                    + " hora TEXT NOT NULL DEFAULT '')");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int antiga, int nova) {
            if (antiga < 2) db.execSQL("ALTER TABLE tarefa ADD COLUMN data TEXT NOT NULL DEFAULT ''");
            if (antiga < 3) db.execSQL("ALTER TABLE tarefa ADD COLUMN hora TEXT NOT NULL DEFAULT ''");
        }
    }
}

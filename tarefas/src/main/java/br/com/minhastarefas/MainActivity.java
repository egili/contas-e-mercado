package br.com.minhastarefas;

import android.app.Activity;
import android.app.AlertDialog;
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
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.SimpleCursorAdapter;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private Banco db;
    private SimpleCursorAdapter adapter;
    private TextView txtColuna;
    private TextView txtContagem;
    private TextView txtVazio;
    private EditText texto;
    /** 0 = Pendentes, 1 = Resolvidos. */
    private int coluna;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        db = new Banco(this);
        txtColuna = findViewById(R.id.coluna);
        txtContagem = findViewById(R.id.contagem);
        txtVazio = findViewById(R.id.vazio);
        texto = findViewById(R.id.texto);

        adapter = new SimpleCursorAdapter(this, R.layout.item_tarefa, null,
                new String[]{"feita", "descricao", "_id"}, new int[]{R.id.feita, R.id.descricao, R.id.apagar}, 0);
        adapter.setViewBinder((view, c, col) -> {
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
    protected void onDestroy() {
        adapter.changeCursor(null);
        db.close();
        super.onDestroy();
    }

    private void mudarColuna(int nova) {
        coluna = nova;
        carregar();
    }

    private void carregar() {
        boolean pendentes = coluna == 0;
        txtColuna.setText(pendentes ? "Pendentes" : "Resolvidos");
        // Só existem duas colunas: esconde a seta que levaria para fora delas.
        findViewById(R.id.anterior).setVisibility(pendentes ? View.INVISIBLE : View.VISIBLE);
        findViewById(R.id.proximo).setVisibility(pendentes ? View.VISIBLE : View.INVISIBLE);
        findViewById(R.id.novaTarefa).setVisibility(pendentes ? View.VISIBLE : View.GONE);
        txtVazio.setText(pendentes ? "Nenhuma tarefa pendente" : "Nenhuma tarefa resolvida");

        String[] filtro = {String.valueOf(coluna)};
        adapter.changeCursor(db.getReadableDatabase().rawQuery(
                "SELECT id AS _id, descricao, feita FROM tarefa WHERE feita = ? ORDER BY "
                        + (pendentes ? "id" : "resolvida_em DESC, id DESC"), filtro));
        long n = DatabaseUtils.longForQuery(db.getReadableDatabase(),
                "SELECT COUNT(*) FROM tarefa WHERE feita = ?", filtro);
        txtContagem.setText(n + (pendentes ? (n == 1 ? " tarefa pendente" : " tarefas pendentes")
                : (n == 1 ? " tarefa resolvida" : " tarefas resolvidas")));
    }

    private void adicionar() {
        String t = texto.getText().toString().trim();
        if (t.isEmpty()) {
            texto.setError("Escreva a tarefa. Ex: Pagar a luz");
            texto.requestFocus();
            return;
        }
        ContentValues v = new ContentValues();
        v.put("descricao", t);
        db.getWritableDatabase().insertOrThrow("tarefa", null, v);
        texto.setText("");
        ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(texto.getWindowToken(), 0);
        Toast.makeText(this, "Tarefa adicionada!", Toast.LENGTH_SHORT).show();
        carregar();
    }

    private void marcar(long id, boolean feita) {
        ContentValues v = new ContentValues();
        v.put("feita", feita ? 1 : 0);
        v.put("resolvida_em", feita ? System.currentTimeMillis() : 0);
        db.getWritableDatabase().update("tarefa", v, "id = ?", new String[]{String.valueOf(id)});
        Toast.makeText(this, feita ? "Movida para Resolvidos" : "Voltou para Pendentes", Toast.LENGTH_SHORT).show();
        carregar();
    }

    private void alterar(long id) {
        String[] arg = {String.valueOf(id)};
        EditText campo = new EditText(this);
        campo.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        campo.setTextSize(22);
        campo.setText(DatabaseUtils.stringForQuery(db.getReadableDatabase(), "SELECT descricao FROM tarefa WHERE id = ?", arg));
        new AlertDialog.Builder(this)
                .setTitle("Alterar tarefa")
                .setView(campo)
                .setPositiveButton("Salvar", (d, w) -> {
                    String t = campo.getText().toString().trim();
                    if (t.isEmpty()) return;
                    ContentValues v = new ContentValues();
                    v.put("descricao", t);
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
                .setTitle("Apagar esta tarefa?")
                .setMessage(DatabaseUtils.stringForQuery(db.getReadableDatabase(), "SELECT descricao FROM tarefa WHERE id = ?", arg))
                .setPositiveButton("Sim, apagar", (d, w) -> {
                    db.getWritableDatabase().delete("tarefa", "id = ?", arg);
                    Toast.makeText(this, "Tarefa apagada", Toast.LENGTH_SHORT).show();
                    carregar();
                })
                .setNegativeButton("Não", null)
                .show();
    }

    static class Banco extends SQLiteOpenHelper {
        Banco(Context context) {
            super(context, "tarefas.db", null, 1);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE tarefa (id INTEGER PRIMARY KEY AUTOINCREMENT, descricao TEXT NOT NULL,"
                    + " feita INTEGER NOT NULL DEFAULT 0, resolvida_em INTEGER NOT NULL DEFAULT 0)");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int antiga, int nova) {
        }
    }
}

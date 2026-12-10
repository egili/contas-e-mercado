package br.com.minhascontas;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class EditActivity extends Activity {
    private String OUTRO;
    private final Calendar data = Calendar.getInstance();
    private Db db;
    private long id;
    private EditText valor;
    private AutoCompleteTextView descricao;
    private AutoCompleteTextView quem;
    private Spinner banco;
    private Button botaoData;
    private CheckBox pago;
    private ArrayAdapter<String> bancos;
    private int bancoAnterior;
    private boolean pedirForma;
    private boolean pedirQuem;
    private String formaNenhuma;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit);
        db = new Db(this);
        id = getIntent().getLongExtra("id", 0);
        valor = findViewById(R.id.valor);
        // O teclado numérico do Samsung só tem ".", então mostra vírgula no lugar.
        valor.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int inicio, int antes, int depois) {
            }

            @Override
            public void onTextChanged(CharSequence s, int inicio, int antes, int depois) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                int i = TextUtils.indexOf(s, '.');
                if (i >= 0) s.replace(i, i + 1, ",");
            }
        });
        descricao = findViewById(R.id.descricao);
        banco = findViewById(R.id.banco);
        pedirForma = getResources().getBoolean(R.bool.pedir_forma);
        if (!pedirForma) {
            banco.setVisibility(View.GONE);
            findViewById(R.id.rotuloForma).setVisibility(View.GONE);
        }
        pedirQuem = getResources().getBoolean(R.bool.pedir_quem);
        quem = findViewById(R.id.quem);
        if (pedirQuem) {
            quem.setAdapter(new ArrayAdapter<>(this, R.layout.item_lista,
                    lista("SELECT DISTINCT quem FROM pagamento WHERE quem <> '' ORDER BY quem")));
        } else {
            quem.setVisibility(View.GONE);
            findViewById(R.id.rotuloQuem).setVisibility(View.GONE);
        }
        botaoData = findViewById(R.id.data);
        pago = findViewById(R.id.pago);
        if (!getResources().getBoolean(R.bool.marcar_pago)) pago.setVisibility(View.GONE);
        OUTRO = getString(R.string.outra_forma);
        String descricaoFixa = getString(R.string.descricao_fixa);
        if (!descricaoFixa.isEmpty()) {
            descricao.setText(descricaoFixa);
            descricao.setVisibility(View.GONE);
            findViewById(R.id.rotuloDescricao).setVisibility(View.GONE);
        }

        descricao.setAdapter(new ArrayAdapter<>(this, R.layout.item_lista,
                lista("SELECT DISTINCT descricao FROM pagamento ORDER BY descricao")));

        List<String> nomes = new ArrayList<>(Arrays.asList(getResources().getStringArray(R.array.formas)));
        formaNenhuma = getString(R.string.forma_nenhuma);
        if (!formaNenhuma.isEmpty()) nomes.add(0, formaNenhuma);
        for (String b : lista("SELECT DISTINCT banco FROM pagamento ORDER BY banco")) {
            if (!b.isEmpty() && !nomes.contains(b)) nomes.add(b);
        }
        if (!OUTRO.isEmpty()) nomes.add(OUTRO);
        bancos = new ArrayAdapter<>(this, R.layout.item_lista, nomes);
        banco.setAdapter(bancos);
        banco.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> pai, View v, int pos, long l) {
                if (OUTRO.equals(bancos.getItem(pos))) pedirBanco();
                else bancoAnterior = pos;
            }

            @Override
            public void onNothingSelected(AdapterView<?> pai) {
            }
        });

        String bancoInicial = null;
        if (id != 0) {
            setTitle(R.string.titulo_editar);
            try (Cursor c = db.getReadableDatabase().rawQuery(
                    "SELECT data, descricao, banco, centavos, pago, quem FROM pagamento WHERE id = ?", new String[]{String.valueOf(id)})) {
                if (c.moveToFirst()) {
                    String iso = c.getString(0);
                    data.set(Integer.parseInt(iso.substring(0, 4)), Integer.parseInt(iso.substring(5, 7)) - 1,
                            Integer.parseInt(iso.substring(8, 10)));
                    descricao.setText(c.getString(1), false);
                    bancoInicial = c.getString(2);
                    valor.setText(Db.paraCampo(c.getLong(3)));
                    pago.setChecked(c.getInt(4) == 1);
                    quem.setText(c.getString(5), false);
                }
            }
            View apagar = findViewById(R.id.apagar);
            apagar.setVisibility(View.VISIBLE);
            apagar.setOnClickListener(v -> confirmarApagar());
        } else {
            setTitle(R.string.titulo_novo);
            List<String> ultimo = lista("SELECT banco FROM pagamento ORDER BY id DESC LIMIT 1");
            if (!ultimo.isEmpty()) bancoInicial = ultimo.get(0);
        }
        if (bancoInicial != null) {
            int posicao = bancos.getPosition(bancoInicial);
            if (posicao < 0 && bancoInicial.isEmpty() && !formaNenhuma.isEmpty()) posicao = 0;
            if (posicao >= 0) banco.setSelection(posicao);
        }

        mostrarData();
        botaoData.setOnClickListener(v -> new DatePickerDialog(this, (picker, ano, mes, dia) -> {
            data.set(ano, mes, dia);
            mostrarData();
        }, data.get(Calendar.YEAR), data.get(Calendar.MONTH), data.get(Calendar.DAY_OF_MONTH)).show());
        findViewById(R.id.salvar).setOnClickListener(v -> salvar());
    }

    @Override
    protected void onDestroy() {
        db.close();
        super.onDestroy();
    }

    private List<String> lista(String sql) {
        List<String> itens = new ArrayList<>();
        try (Cursor c = db.getReadableDatabase().rawQuery(sql, null)) {
            while (c.moveToNext()) itens.add(c.getString(0));
        }
        return itens;
    }

    private void mostrarData() {
        botaoData.setText(new SimpleDateFormat("EEEE, dd/MM/yyyy", Db.BR).format(data.getTime()));
    }

    private void pedirBanco() {
        EditText campo = new EditText(this);
        campo.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        campo.setTextSize(22);
        new AlertDialog.Builder(this)
                .setTitle(R.string.nome_forma)
                .setView(campo)
                .setPositiveButton("OK", (d, w) -> {
                    String nome = campo.getText().toString().trim();
                    if (nome.isEmpty()) {
                        banco.setSelection(bancoAnterior);
                        return;
                    }
                    int pos = bancos.getPosition(nome);
                    if (pos < 0) {
                        pos = bancos.getCount() - 1;
                        bancos.insert(nome, pos);
                    }
                    banco.setSelection(pos);
                })
                .setNegativeButton("Cancelar", (d, w) -> banco.setSelection(bancoAnterior))
                .setOnCancelListener(d -> banco.setSelection(bancoAnterior))
                .show();
    }

    private void salvar() {
        long centavos = Db.centavos(valor.getText().toString());
        if (centavos <= 0) {
            valor.setError(getString(R.string.erro_valor));
            valor.requestFocus();
            return;
        }
        String desc = descricao.getText().toString().trim();
        if (desc.isEmpty()) {
            descricao.setError(getString(R.string.erro_descricao));
            descricao.requestFocus();
            return;
        }
        String comprador = pedirQuem ? quem.getText().toString().trim() : "";
        if (pedirQuem && comprador.isEmpty()) {
            quem.setError(getString(R.string.erro_quem));
            quem.requestFocus();
            return;
        }
        String nomeBanco = pedirForma ? (String) banco.getSelectedItem() : "";
        if (!OUTRO.isEmpty() && OUTRO.equals(nomeBanco)) {
            Toast.makeText(this, "Escolha o banco", Toast.LENGTH_LONG).show();
            return;
        }
        if (nomeBanco.equals(formaNenhuma)) nomeBanco = "";
        String iso = String.format(Locale.US, "%04d-%02d-%02d",
                data.get(Calendar.YEAR), data.get(Calendar.MONTH) + 1, data.get(Calendar.DAY_OF_MONTH));

        ContentValues v = new ContentValues();
        v.put("data", iso);
        v.put("descricao", desc);
        v.put("banco", nomeBanco);
        v.put("centavos", centavos);
        v.put("pago", pago.isChecked() ? 1 : 0);
        v.put("quem", comprador);
        if (id == 0) db.getWritableDatabase().insertOrThrow("pagamento", null, v);
        else db.getWritableDatabase().update("pagamento", v, "id = ?", new String[]{String.valueOf(id)});

        Toast.makeText(this, R.string.salvo, Toast.LENGTH_SHORT).show();
        setResult(RESULT_OK, new Intent().putExtra("data", iso));
        finish();
    }

    private void confirmarApagar() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.pergunta_apagar)
                .setPositiveButton("Sim, apagar", (d, w) -> {
                    db.getWritableDatabase().delete("pagamento", "id = ?", new String[]{String.valueOf(id)});
                    Toast.makeText(this, R.string.apagado, Toast.LENGTH_SHORT).show();
                    setResult(RESULT_OK);
                    finish();
                })
                .setNegativeButton("Não", null)
                .show();
    }
}

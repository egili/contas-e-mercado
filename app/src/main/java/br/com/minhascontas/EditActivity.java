package br.com.minhascontas;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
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
    private final Calendar dataPagamento = Calendar.getInstance();
    private Db db;
    private long id;
    private boolean venda;
    private EditText valor;
    private AutoCompleteTextView descricao;
    private AutoCompleteTextView quem;
    private Spinner banco;
    private Button botaoData;
    private Button botaoDataPagamento;
    private CheckBox pago;
    private LinearLayout produtos;
    private TextView total;
    private List<String> nomesProdutos;
    private ArrayAdapter<String> bancos;
    private int bancoAnterior;
    private boolean pedirForma;
    private boolean pedirQuem;
    private String formaNenhuma;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        venda = getResources().getBoolean(R.bool.venda);
        setContentView(venda ? R.layout.activity_venda : R.layout.activity_edit);
        db = new Db(this);
        id = getIntent().getLongExtra("id", 0);
        // Só existe nas telas que perguntam a data do pagamento (Vendas e Contas simples).
        botaoDataPagamento = findViewById(R.id.dataPagamento);
        if (venda) {
            produtos = findViewById(R.id.produtos);
            total = findViewById(R.id.total);
            nomesProdutos = lista("SELECT DISTINCT produto FROM item ORDER BY produto");
            findViewById(R.id.adicionar).setOnClickListener(v -> adicionarProduto("", 0).requestFocus());
        } else {
            valor = findViewById(R.id.valor);
            virgula(valor);
            descricao = findViewById(R.id.descricao);
            String descricaoFixa = getString(R.string.descricao_fixa);
            if (!descricaoFixa.isEmpty()) {
                descricao.setText(descricaoFixa);
                descricao.setVisibility(View.GONE);
                findViewById(R.id.rotuloDescricao).setVisibility(View.GONE);
            }
            if (getResources().getBoolean(R.bool.descricao_primeiro)) {
                ViewGroup tela = (ViewGroup) descricao.getParent();
                View rotulo = findViewById(R.id.rotuloDescricao);
                tela.removeView(rotulo);
                tela.removeView(descricao);
                tela.addView(rotulo, 0);
                tela.addView(descricao, 1);
            }
            descricao.setAdapter(new ArrayAdapter<>(this, R.layout.item_lista,
                    lista("SELECT DISTINCT descricao FROM pagamento ORDER BY descricao")));
        }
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
                    "SELECT data, descricao, banco, centavos, pago, quem, data_pagamento FROM pagamento WHERE id = ?",
                    new String[]{String.valueOf(id)})) {
                if (c.moveToFirst()) {
                    lerData(data, c.getString(0));
                    bancoInicial = c.getString(2);
                    pago.setChecked(c.getInt(4) == 1);
                    quem.setText(c.getString(5), false);
                    if (!c.getString(6).isEmpty()) lerData(dataPagamento, c.getString(6));
                    if (venda) {
                        try (Cursor i = db.getReadableDatabase().rawQuery(
                                "SELECT produto, centavos FROM item WHERE pagamento_id = ? ORDER BY id", new String[]{String.valueOf(id)})) {
                            while (i.moveToNext()) adicionarProduto(i.getString(0), i.getLong(1));
                        }
                        // Venda anotada antes de ter produtos separados: vira um produto só.
                        if (produtos.getChildCount() == 0) adicionarProduto(c.getString(1), c.getLong(3));
                    } else {
                        descricao.setText(c.getString(1), false);
                        valor.setText(Db.paraCampo(c.getLong(3)));
                    }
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

        if (venda) {
            if (produtos.getChildCount() == 0) adicionarProduto("", 0);
            somarTotal();
        }
        if (botaoDataPagamento != null) {
            mostrarPagamento();
            pago.setOnCheckedChangeListener((caixa, marcado) -> mostrarPagamento());
            botaoDataPagamento.setOnClickListener(v -> escolherData(dataPagamento));
        }
        mostrarData();
        botaoData.setOnClickListener(v -> escolherData(data));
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

    // O teclado numérico do Samsung só tem ".", então mostra vírgula no lugar.
    private void virgula(EditText campo) {
        campo.addTextChangedListener(new TextWatcher() {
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
                if (venda) somarTotal();
            }
        });
    }

    private AutoCompleteTextView adicionarProduto(String nome, long centavos) {
        View linha = getLayoutInflater().inflate(R.layout.item_produto, produtos, false);
        AutoCompleteTextView produto = linha.findViewById(R.id.produto);
        produto.setAdapter(new ArrayAdapter<>(this, R.layout.item_lista, nomesProdutos));
        produto.setText(nome, false);
        EditText preco = linha.findViewById(R.id.preco);
        virgula(preco);
        if (centavos > 0) preco.setText(Db.paraCampo(centavos));
        linha.findViewById(R.id.remover).setOnClickListener(v -> {
            if (produtos.getChildCount() > 1) {
                produtos.removeView(linha);
            } else {
                produto.setText("");
                preco.setText("");
            }
            somarTotal();
        });
        produtos.addView(linha);
        return produto;
    }

    private List<String> precos() {
        List<String> valores = new ArrayList<>();
        for (int i = 0; i < produtos.getChildCount(); i++) {
            valores.add(((EditText) produtos.getChildAt(i).findViewById(R.id.preco)).getText().toString());
        }
        return valores;
    }

    private void somarTotal() {
        total.setText(Db.reais(Db.somar(precos())));
    }

    private void mostrarPagamento() {
        int visivel = pago.isChecked() ? View.VISIBLE : View.GONE;
        botaoDataPagamento.setVisibility(visivel);
        findViewById(R.id.rotuloDataPagamento).setVisibility(visivel);
    }

    private static void lerData(Calendar cal, String iso) {
        cal.set(Integer.parseInt(iso.substring(0, 4)), Integer.parseInt(iso.substring(5, 7)) - 1,
                Integer.parseInt(iso.substring(8, 10)));
    }

    private static String iso(Calendar cal) {
        return String.format(Locale.US, "%04d-%02d-%02d",
                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH));
    }

    private void escolherData(Calendar cal) {
        new DatePickerDialog(this, (picker, ano, mes, dia) -> {
            cal.set(ano, mes, dia);
            mostrarData();
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void mostrarData() {
        SimpleDateFormat formato = new SimpleDateFormat("EEEE, dd/MM/yyyy", Db.BR);
        botaoData.setText(formato.format(data.getTime()));
        if (botaoDataPagamento != null) botaoDataPagamento.setText(formato.format(dataPagamento.getTime()));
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
        String comprador = pedirQuem ? quem.getText().toString().trim() : "";
        if (pedirQuem && comprador.isEmpty()) {
            quem.setError(getString(R.string.erro_quem));
            quem.requestFocus();
            return;
        }
        long centavos;
        String desc;
        List<ContentValues> itens = new ArrayList<>();
        if (venda) {
            List<String> nomes = new ArrayList<>();
            for (int i = 0; i < produtos.getChildCount(); i++) {
                View linha = produtos.getChildAt(i);
                AutoCompleteTextView produto = linha.findViewById(R.id.produto);
                EditText preco = linha.findViewById(R.id.preco);
                String nome = produto.getText().toString().trim();
                String texto = preco.getText().toString().trim();
                if (nome.isEmpty() && texto.isEmpty()) continue;
                if (nome.isEmpty()) {
                    produto.setError(getString(R.string.erro_descricao));
                    produto.requestFocus();
                    return;
                }
                long c = Db.centavos(texto);
                if (c <= 0) {
                    preco.setError(getString(R.string.erro_valor));
                    preco.requestFocus();
                    return;
                }
                ContentValues item = new ContentValues();
                item.put("produto", nome);
                item.put("centavos", c);
                itens.add(item);
                nomes.add(nome);
            }
            if (itens.isEmpty()) {
                AutoCompleteTextView primeiro = produtos.getChildAt(0).findViewById(R.id.produto);
                primeiro.setError(getString(R.string.erro_descricao));
                primeiro.requestFocus();
                return;
            }
            centavos = Db.somar(precos());
            desc = TextUtils.join(", ", nomes);
        } else {
            centavos = Db.centavos(valor.getText().toString());
            if (centavos <= 0) {
                valor.setError(getString(R.string.erro_valor));
                valor.requestFocus();
                return;
            }
            desc = descricao.getText().toString().trim();
            if (desc.isEmpty()) {
                descricao.setError(getString(R.string.erro_descricao));
                descricao.requestFocus();
                return;
            }
        }
        String nomeBanco = pedirForma ? (String) banco.getSelectedItem() : "";
        if (!OUTRO.isEmpty() && OUTRO.equals(nomeBanco)) {
            Toast.makeText(this, "Escolha o banco", Toast.LENGTH_LONG).show();
            return;
        }
        if (nomeBanco.equals(formaNenhuma)) nomeBanco = "";
        String iso = iso(data);

        ContentValues v = new ContentValues();
        v.put("data", iso);
        v.put("descricao", desc);
        v.put("banco", nomeBanco);
        v.put("centavos", centavos);
        v.put("pago", pago.isChecked() ? 1 : 0);
        v.put("quem", comprador);
        if (botaoDataPagamento != null) v.put("data_pagamento", pago.isChecked() ? iso(dataPagamento) : "");
        SQLiteDatabase w = db.getWritableDatabase();
        w.beginTransaction();
        try {
            long salvo = id;
            if (id == 0) salvo = w.insertOrThrow("pagamento", null, v);
            else w.update("pagamento", v, "id = ?", new String[]{String.valueOf(id)});
            if (venda) {
                w.delete("item", "pagamento_id = ?", new String[]{String.valueOf(salvo)});
                for (ContentValues item : itens) {
                    item.put("pagamento_id", salvo);
                    w.insertOrThrow("item", null, item);
                }
            }
            w.setTransactionSuccessful();
        } finally {
            w.endTransaction();
        }

        Toast.makeText(this, R.string.salvo, Toast.LENGTH_SHORT).show();
        setResult(RESULT_OK, new Intent().putExtra("data", iso));
        finish();
    }

    private void confirmarApagar() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.pergunta_apagar)
                .setPositiveButton("Sim, apagar", (d, w) -> {
                    db.getWritableDatabase().delete("item", "pagamento_id = ?", new String[]{String.valueOf(id)});
                    db.getWritableDatabase().delete("pagamento", "id = ?", new String[]{String.valueOf(id)});
                    Toast.makeText(this, R.string.apagado, Toast.LENGTH_SHORT).show();
                    setResult(RESULT_OK);
                    finish();
                })
                .setNegativeButton("Não", null)
                .show();
    }
}

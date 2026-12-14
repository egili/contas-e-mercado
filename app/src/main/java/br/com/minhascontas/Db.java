package br.com.minhascontas;

import android.content.ContentValues;
import android.content.Context;
import android.content.res.AssetManager;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.Locale;

public class Db extends SQLiteOpenHelper {
    static final Locale BR = new Locale("pt", "BR");

    private final String descricaoFixa;
    private final AssetManager assets;

    Db(Context context) {
        super(context, "contas.db", null, 6);
        descricaoFixa = context.getString(R.string.descricao_fixa);
        assets = context.getAssets();
    }

    // Vendas: cada produto da venda com seu valor. O total fica em pagamento.centavos.
    private static final String TABELA_ITEM = "CREATE TABLE item (id INTEGER PRIMARY KEY AUTOINCREMENT,"
            + " pagamento_id INTEGER NOT NULL, produto TEXT NOT NULL, centavos INTEGER NOT NULL)";

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE pagamento (id INTEGER PRIMARY KEY AUTOINCREMENT, data TEXT NOT NULL,"
                + " descricao TEXT NOT NULL, banco TEXT NOT NULL, centavos INTEGER NOT NULL,"
                + " pago INTEGER NOT NULL DEFAULT 1, quem TEXT NOT NULL DEFAULT '',"
                + " data_pagamento TEXT NOT NULL DEFAULT '')");
        db.execSQL(TABELA_ITEM);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int antiga, int nova) {
        // O que já estava anotado antes da versão 2 era pagamento feito.
        if (antiga < 2) db.execSQL("ALTER TABLE pagamento ADD COLUMN pago INTEGER NOT NULL DEFAULT 1");
        // Mercado: o título fixo das compras mudou de "Compra no mercado" para "Mercado".
        if (antiga < 3 && !descricaoFixa.isEmpty()) {
            db.execSQL("UPDATE pagamento SET descricao = ? WHERE descricao = 'Compra no mercado'", new Object[]{descricaoFixa});
        }
        if (antiga < 4) importar(db);
        // Vendas: quem comprou. Nos outros apps fica vazio.
        if (antiga < 5) db.execSQL("ALTER TABLE pagamento ADD COLUMN quem TEXT NOT NULL DEFAULT ''");
        if (antiga < 6) {
            db.execSQL("ALTER TABLE pagamento ADD COLUMN data_pagamento TEXT NOT NULL DEFAULT ''");
            db.execSQL(TABELA_ITEM);
        }
    }

    // Importação única do caderno: assets/importar.csv (data;descricao;banco;valor), fora do git por ter dados pessoais.
    private void importar(SQLiteDatabase db) {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(assets.open("importar.csv"), StandardCharsets.UTF_8))) {
            in.readLine();
            String linha;
            while ((linha = in.readLine()) != null) {
                String[] c = linha.split(";");
                long centavos = c.length < 4 ? -1 : centavos(c[3]);
                if (centavos <= 0) continue;
                ContentValues v = new ContentValues();
                v.put("data", c[0]);
                v.put("descricao", c[1]);
                v.put("banco", c[2]);
                v.put("centavos", centavos);
                db.insertOrThrow("pagamento", null, v);
            }
        } catch (IOException e) {
            // Sem arquivo (Mercado ou build sem os dados): nada a importar.
        }
    }

    static String reais(long centavos) {
        return NumberFormat.getCurrencyInstance(BR).format(BigDecimal.valueOf(centavos, 2));
    }

    static String paraCampo(long centavos) {
        return BigDecimal.valueOf(centavos, 2).toPlainString().replace('.', ',');
    }

    /** Soma os valores dos produtos; campo vazio ou errado conta zero. */
    static long somar(Iterable<String> valores) {
        long soma = 0;
        for (String v : valores) soma += Math.max(0, centavos(v));
        return soma;
    }

    /** yyyy-MM-dd -> dd/MM/yyyy */
    static String dataBr(String iso) {
        return iso.substring(8, 10) + "/" + iso.substring(5, 7) + "/" + iso.substring(0, 4);
    }

    /** Aceita "45,90", "45.90", "1.500" e "1.500,50". Devolve -1 se não for um valor. */
    static long centavos(String texto) {
        String s = texto.trim().replace("R$", "").replace(" ", "");
        if (s.contains(",")) {
            s = s.replace(".", "").replace(",", ".");
        } else if (s.indexOf('.') != s.lastIndexOf('.') || (s.contains(".") && s.length() - s.lastIndexOf('.') == 4)) {
            s = s.replace(".", "");
        }
        try {
            return new BigDecimal(s).setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact();
        } catch (NumberFormatException | ArithmeticException e) {
            return -1;
        }
    }
}

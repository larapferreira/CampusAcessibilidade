package com.example.campusacessibilidade;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

public class BancoSQLite extends SQLiteOpenHelper {
    public BancoSQLite(Context context) {
        super(context, "acessibilidade.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE pontos (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "titulo TEXT," +
                "categoria TEXT," +
                "descricao TEXT," +
                "latitude REAL," +
                "longitude REAL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS pontos");
        onCreate(db);
    }

    public void inserir(String titulo, String categoria, String descricao, double lat, double lon) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("titulo", titulo);
        cv.put("categoria", categoria);
        cv.put("descricao", descricao);
        cv.put("latitude", lat);
        cv.put("longitude", lon);
        db.insert("pontos", null, cv);
        db.close();
    }

    public List<String[]> listar(String filtro) {
        List<String[]> lista = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = "Todos".equals(filtro)
                ? db.rawQuery("SELECT titulo, categoria, descricao, latitude, longitude FROM pontos", null)
                : db.rawQuery("SELECT titulo, categoria, descricao, latitude, longitude FROM pontos WHERE categoria = ?", new String[]{filtro});

        while (c.moveToNext()) {
            lista.add(new String[]{
                    c.getString(0),
                    c.getString(1),
                    c.getString(2),
                    String.valueOf(c.getDouble(3)),
                    String.valueOf(c.getDouble(4))
            });
        }
        c.close();
        db.close();
        return lista;
    }
}

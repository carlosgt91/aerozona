package com.carlosgt.atak.aerozona.plugin;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.widget.EditText;
import android.widget.Toast;

import java.util.Locale;

/**
 * Ventanas y textos comunes. Las ventanas se abren con el contexto de ATAK (con el del plugin,
 * ATAK se cierra) y los textos se leen del plugin.
 */
final class Ventanas {

    static final int VERDE = 0xFF4CD964, ROJO = 0xFFFF5A52;

    interface AlElegir {
        void elegido(int i);
    }

    final Context plugin, atak;

    Ventanas(Context plugin, Context atak) {
        this.plugin = plugin;
        this.atak = atak;
    }

    String texto(int id, Object... args) {
        return plugin.getString(id, args);
    }

    /** «Título: SÍ» con el SÍ en verde, o «NO» en rojo. Así es un conmutador en ATAK. */
    CharSequence sino(String titulo, boolean si) {
        final SpannableStringBuilder b = new SpannableStringBuilder(titulo).append("  ");
        final int desde = b.length();
        b.append(texto(si ? R.string.si : R.string.no));
        b.setSpan(new ForegroundColorSpan(si ? VERDE : ROJO), desde, b.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        b.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), desde, b.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return b;
    }

    /** Un cuadrado del color y el texto, para las leyendas. */
    static CharSequence muestra(int color, String texto) {
        final SpannableStringBuilder b = new SpannableStringBuilder("■  ");
        b.setSpan(new ForegroundColorSpan(color), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return b.append(texto);
    }

    void aviso(String t) {
        Toast.makeText(atak, t, Toast.LENGTH_LONG).show();
    }

    void aviso(int id) {
        aviso(texto(id));
    }

    void elegir(String titulo, CharSequence[] opciones, AlElegir a) {
        new AlertDialog.Builder(atak).setTitle(titulo)
                .setItems(opciones, (d, i) -> a.elegido(i))
                .setNegativeButton(texto(R.string.cancelar), null).show();
    }

    /** Como {@link #elegir}, con la opción actual marcada; -1 si ninguna lo está. */
    void elegirUno(String titulo, CharSequence[] opciones, int marcada, AlElegir a) {
        new AlertDialog.Builder(atak).setTitle(titulo)
                .setSingleChoiceItems(opciones, marcada, (d, i) -> {
                    d.dismiss();
                    a.elegido(i);
                })
                .setNegativeButton(texto(R.string.cancelar), null).show();
    }

    void informar(String titulo, CharSequence mensaje) {
        new AlertDialog.Builder(atak).setTitle(titulo).setMessage(mensaje)
                .setPositiveButton(texto(R.string.aceptar), null).show();
    }

    /** Pide un entero de 1 a {@code maximo}. */
    void escribir(String titulo, int actual, int maximo, AlElegir a) {
        final EditText e = new EditText(atak);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (actual > 0)
            e.setText(String.format(Locale.ROOT, "%d", actual));
        e.selectAll();
        new AlertDialog.Builder(atak).setTitle(titulo).setView(e)
                .setPositiveButton(texto(R.string.aceptar), (d, i) -> {
                    int v = 0;
                    try {
                        v = Integer.parseInt(e.getText().toString().trim());
                    } catch (NumberFormatException x) {
                        // Vacío o demasiado largo: fuera de rango.
                    }
                    if (v >= 1 && v <= maximo)
                        a.elegido(v);
                    else
                        aviso(texto(R.string.plan_fuera_de_rango, 1, maximo));
                })
                .setNegativeButton(texto(R.string.cancelar), null).show();
    }

    void abrir(String url) {
        try {
            atak.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException e) {
            aviso(R.string.sin_navegador);
        }
    }
}

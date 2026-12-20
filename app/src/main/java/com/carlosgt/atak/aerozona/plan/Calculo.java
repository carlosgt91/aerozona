package com.carlosgt.atak.aerozona.plan;

import com.carlosgt.atak.aerozona.modelo.Limite;
import com.carlosgt.atak.aerozona.terreno.Malla;

/** Las cuentas entre terreno, altura de vuelo y techo. Cotas en metros sobre el nivel del mar. */
public final class Calculo {

    private static final int REDONDEO_FT = 100;

    public final int techoPies;
    /** La cota de terreno más alta que se puede sobrevolar sin pasar del techo. */
    public final double operable;
    /** Operable menos cota máxima; negativo si el techo no llega. */
    public final double margen;
    public final boolean hayPorEncima;

    private Calculo(int techoPies, double altura, double cotaMaxima) {
        this.techoPies = techoPies;
        operable = operable(techoPies, altura);
        margen = operable - cotaMaxima;
        hayPorEncima = Malla.porEncima(cotaMaxima, operable);
    }

    /** El techo que hay que pedir para volar a esa altura sobre todo el terreno. */
    public static Calculo necesario(double cotaMaxima, double altura) {
        final double pies = (cotaMaxima + altura) / Limite.METROS_POR_PIE;
        int techo = (int) Math.ceil(pies / REDONDEO_FT) * REDONDEO_FT;
        // Si la cuenta sale redonda, el terreno queda justo en el límite, que ya no vale.
        if (Malla.porEncima(cotaMaxima, operable(techo, altura)))
            techo += REDONDEO_FT;
        return new Calculo(techo, altura, cotaMaxima);
    }

    /** Lo que permite un techo ya concedido. */
    public static Calculo asignado(int techoPies, double altura, double cotaMaxima) {
        return new Calculo(techoPies, altura, cotaMaxima);
    }

    private static double operable(int techoPies, double altura) {
        return techoPies * Limite.METROS_POR_PIE - altura;
    }

    /** Lo que le falta al techo, en pies hacia arriba; 0 si no falta nada. */
    public int faltanPies() {
        return margen >= -1e-6 ? 0 : (int) Math.ceil(-margen / Limite.METROS_POR_PIE - 1e-6);
    }

    /** Lo que sobra, en pies hacia abajo. */
    public int sobranPies() {
        return margen <= 0 ? 0 : (int) Math.floor(margen / Limite.METROS_POR_PIE + 1e-6);
    }

    /** Altura del techo sobre el despegue. NaN si no se conoce la cota de este. */
    public double sobreDespegue(double cotaDespegue) {
        return techoPies * Limite.METROS_POR_PIE - cotaDespegue;
    }
}

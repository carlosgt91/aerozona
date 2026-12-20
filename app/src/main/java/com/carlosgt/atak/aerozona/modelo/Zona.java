package com.carlosgt.atak.aerozona.modelo;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Una zona UAS, un NOTAM o un espacio aéreo. La fuente la rellena y, desde que la entrega, nadie
 * la cambia.
 */
public final class Zona {

    public enum Origen {
        UAS, NOTAM, AEREO
    }

    public final Origen origen;
    /** Único entre todas las zonas. */
    public final String id;

    /** Identificador publicado: LEVC_CT, V03255/26, LED104. */
    public String identificador = "";
    public String nombre = "";
    /**
     * UAS: tipo ED-318 (PROHIBITED…). NOTAM: código Q sin la Q. Espacio aéreo: CTR, ATZ, P…
     */
    public String tipo = "";
    /** Capa de ENAIRE de una zona UAS: Infraestructuras, Aero o Urbano. */
    public String capa = "";
    /** Clase de espacio aéreo, o actividad en las zonas deportivas. */
    public String clase = "";
    public Limite suelo = Limite.AUSENTE, techo = Limite.AUSENTE;
    public List<Parte> partes = Collections.emptyList();
    /** Milisegundos UTC; 0 si no se publica. */
    public long desde, hasta;
    public String horario = "";
    public String motivo = "", mensaje = "";
    public String servicio = "", frecuencia = "";
    public String contacto = "", telefono = "", correo = "", web = "";

    private long firma;

    public Zona(Origen origen, String id) {
        this.origen = origen;
        this.id = id;
    }

    /** Sin fecha no limita; los dos extremos están incluidos. */
    public boolean vigente(long ahora) {
        return (desde == 0 || ahora >= desde) && !caducada(ahora);
    }

    public boolean caducada(long ahora) {
        return hasta != 0 && ahora > hasta;
    }

    public boolean contiene(double lat, double lon) {
        for (Parte p : partes)
            if (p.contiene(lat, lon))
                return true;
        return false;
    }

    /** La parte más extensa: es donde va la etiqueta. Null si no hay ninguna. */
    public Parte mayor() {
        Parte mayor = null;
        for (Parte p : partes)
            if (mayor == null || Math.abs(p.exterior.area()) > Math.abs(mayor.exterior.area()))
                mayor = p;
        return mayor;
    }

    /** El grupo con el que se dibuja, se cuenta y se apaga. */
    public String grupo() {
        final String t = tipo.toUpperCase(Locale.ROOT);
        switch (origen) {
            case UAS:
                return "uas:" + (t.isEmpty() ? "?" : t);
            case NOTAM:
                return t.startsWith("WU") ? "notam:WU" : t.startsWith("R") ? "notam:R" : "notam:OTRO";
            default:
                return "aereo:" + (t.isEmpty() ? "?" : t);
        }
    }

    /** Cambia si cambia algo de lo que se dibuja. */
    public long firma() {
        if (firma == 0) {
            long f = (id + grupo() + identificador + nombre + suelo.texto("") + "/"
                    + techo.texto("")).hashCode();
            for (Parte p : partes) {
                f = f * 31L + forma(p.exterior);
                for (Anillo h : p.huecos)
                    f = f * 31L + forma(h);
            }
            firma = f;
        }
        return firma;
    }

    private static long forma(Anillo a) {
        return Arrays.hashCode(a.lat) * 31L + Arrays.hashCode(a.lon);
    }

    public String titulo() {
        if (nombre.isEmpty())
            return identificador.isEmpty() ? Grupos.nombre(grupo()) : identificador;
        return nombre;
    }
}

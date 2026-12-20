package com.carlosgt.atak.aerozona.modelo;

/** Un helipuerto o un emplazamiento de vuelo libre: un punto publicado, no un área. */
public final class Punto {

    public static final String HELI = "punto:HELI";
    public static final String VUELO_LIBRE = "punto:VUELO_LIBRE";

    public final String id, grupo;
    public final double lat, lon;

    public String identificador = "", nombre = "", localidad = "", tipo = "", uso = "";
    public String elevacion = "", horario = "", titular = "", notas = "";
    public String telefono = "", correo = "";
    /** Quién coordina los vuelos con dron, si se publica aparte. */
    public String telefonoUas = "", correoUas = "", webUas = "";
    /** Antelación para avisar, en ISO 8601: P7D, PT48H. */
    public String antelacion = "";

    public Punto(String id, String grupo, double lat, double lon) {
        this.id = id;
        this.grupo = grupo;
        this.lat = lat;
        this.lon = lon;
    }

    public String titulo() {
        if (!nombre.isEmpty())
            return nombre;
        return identificador.isEmpty() ? Grupos.nombre(grupo) : identificador;
    }
}

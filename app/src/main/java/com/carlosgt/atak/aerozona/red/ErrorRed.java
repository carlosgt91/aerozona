package com.carlosgt.atak.aerozona.red;

import java.io.IOException;

/** Un fallo de descarga con una causa que se le puede explicar al usuario. */
public final class ErrorRed extends IOException {

    public enum Motivo {
        SIN_RED("sin red o servidor no encontrado"),
        TIEMPO("el servidor no responde a tiempo"),
        CERTIFICADO("certificado del servidor no válido"),
        RESPUESTA("respuesta errónea del servidor"),
        SIN_DESCARGAR("sin descargar");

        public final String texto;

        Motivo(String texto) {
            this.texto = texto;
        }
    }

    public final Motivo motivo;
    /** Código HTTP, o 0 si no se llegó a tener. */
    public final int codigo;

    public ErrorRed(Motivo motivo, String detalle) {
        this(motivo, detalle, 0);
    }

    ErrorRed(Motivo motivo, String detalle, int codigo) {
        super(detalle);
        this.motivo = motivo;
        this.codigo = codigo;
    }

    /** Lo que se enseña en el panel, sea cual sea el fallo. */
    public static String explicar(Exception e) {
        if (!(e instanceof ErrorRed))
            return "no se ha podido leer o guardar el dato";
        final ErrorRed r = (ErrorRed) e;
        return r.codigo == 0 ? r.motivo.texto : r.motivo.texto + " (" + r.codigo + ")";
    }
}

package com.carlosgt.atak.aerozona.red;

import static org.junit.Assert.*;

import org.junit.Test;

import java.io.IOException;
import java.util.Map;

public class JsonTest {

    @Test
    public void todosLosTipos() throws Exception {
        final Map<String, Object> m = Json.mapa(Json.leer(
                " {\"a\" : [1, -2.5e1, true, null], \"b\":\"\\u00e1\\n\\\"\",\"c\":{}, \"d\":[]} "));
        assertEquals("[1.0, -25.0, true, null]", m.get("a").toString());
        assertEquals("á\n\"", m.get("b"));
        assertEquals("", Json.texto(m, "falta"));
        assertTrue(Double.isNaN(Json.numero(m, "b")));
    }

    @Test
    public void cortadoOConRestosFalla() {
        for (String malo : new String[] { "", "{", "{\"a\":1", "[1,2", "[1,]", "{\"a\":1}x",
                "\"abc", "[1 2]", "{a:1}", "tru", "{}{}" }) {
            try {
                Json.leer(malo);
                fail(malo);
            } catch (IOException esperado) {
                assertEquals(ErrorRed.Motivo.RESPUESTA, ((ErrorRed) esperado).motivo);
            }
        }
    }

    @Test(expected = IOException.class)
    public void demasiadaProfundidad() throws Exception {
        Json.leer(new String(new char[5000]).replace('\0', '['));
    }
}

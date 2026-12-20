package com.carlosgt.atak.aerozona.red;

import static org.junit.Assert.*;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public class CopiaTest {

    private static final long CADUCIDAD = 1000_000;

    @Rule
    public final TemporaryFolder carpeta = new TemporaryFolder();
    private File fichero;
    private String cuerpo = "[1,2,3]";

    private final class Prueba extends Copia<String> {
        Prueba() {
            super(fichero, CADUCIDAD);
        }

        @Override
        protected void descargar(OutputStream salida) throws IOException {
            Red.volcar("https://ejemplo.invalid/dato?clave=secreta", salida, 1000);
        }

        @Override
        protected String interpretar(InputStream entrada) throws IOException {
            final Json j = json(entrada);
            final String v = j.valor().toString();
            j.terminar();
            return v;
        }
    }

    @Before
    public void preparar() {
        fichero = new File(carpeta.getRoot(), "sub/dato.gz");
        Servidor.poner(url -> cuerpo);
    }

    private void caducar() {
        assertTrue(fichero.setLastModified(System.currentTimeMillis() - 2 * CADUCIDAD));
    }

    private void soloQuedaLaCopia() {
        assertArrayEquals(new String[] { "dato.gz" }, fichero.getParentFile().list());
    }

    @Test
    public void descargaUnaVezYLuegoLeeDelDisco() throws Exception {
        assertEquals("[1.0, 2.0, 3.0]", new Prueba().obtener(true).datos);
        assertEquals("[1.0, 2.0, 3.0]", new Prueba().obtener(true).datos);
        assertEquals(1, Servidor.pedidas.size());
        soloQuedaLaCopia();
    }

    /** Caso 7 de las pruebas de aceptación, con el servidor anunciando el tamaño y sin hacerlo. */
    @Test
    public void unCorteConservaLoAnterior() throws Exception {
        new Prueba().obtener(true);
        for (boolean anuncia : new boolean[] { true, false }) {
            caducar();
            cuerpo = "[4,5,6]";
            Servidor.anunciaTamano = anuncia;
            Servidor.corteEn = 4;
            final Copia.Resultado<String> r = new Prueba().obtener(true);
            assertEquals("[1.0, 2.0, 3.0]", r.datos);
            assertNotNull(r.fallo);
            assertTrue("la copia no se da por buena", new Prueba().caducada());
            soloQuedaLaCopia();
        }
        Servidor.corteEn = -1;
        assertEquals("[4.0, 5.0, 6.0]", new Prueba().obtener(true).datos);
    }

    @Test
    public void unCorteSinCopiaAnteriorNoDejaNada() {
        Servidor.corteEn = 3;
        Servidor.anunciaTamano = false;
        try {
            new Prueba().obtener(true);
            fail();
        } catch (IOException esperado) {
            assertEquals(0, fichero.getParentFile().list().length);
        }
    }

    @Test
    public void losErroresSeDistinguenYNoLlevanLaDireccion() {
        Servidor.codigo = 503;
        assertEquals("respuesta errónea del servidor (503)", fallo());
        Servidor.codigo = 301;
        assertEquals("respuesta errónea del servidor (301)", fallo());
        Servidor.codigo = 200;
        Servidor.agotaElTiempo = true;
        assertEquals("el servidor no responde a tiempo", fallo());
        Servidor.agotaElTiempo = false;
        Red.conector = url -> {
            throw new java.net.UnknownHostException(url.toString());
        };
        assertEquals("sin red o servidor no encontrado", fallo());
        Red.conector = url -> {
            throw new javax.net.ssl.SSLHandshakeException(url.toString());
        };
        assertEquals("certificado del servidor no válido", fallo());
    }

    private String fallo() {
        try {
            new Prueba().obtener(true);
            throw new AssertionError("tenía que fallar");
        } catch (IOException e) {
            assertFalse(String.valueOf(e.getMessage()).contains("secreta"));
            assertNull(e.getCause());
            return ErrorRed.explicar(e);
        }
    }

    @Test
    public void topeDeTamanoYSoloHttps() {
        cuerpo = new String(new char[2000]).replace('\0', ' ') + "[]";
        assertEquals("respuesta errónea del servidor", fallo());
        try {
            Red.leer("http://ejemplo.invalid/");
            fail();
        } catch (IOException esperado) {
            assertTrue(Servidor.pedidas.size() == 1);
        }
    }

    @Test
    public void sinPermisoDeRedSoloMiraElDisco() throws Exception {
        try {
            new Prueba().obtener(false);
            fail();
        } catch (ErrorRed e) {
            assertEquals(ErrorRed.Motivo.SIN_DESCARGAR, e.motivo);
        }
        new Prueba().obtener(true);
        caducar();
        assertNotNull(new Prueba().obtener(false).datos);
        assertEquals(1, Servidor.pedidas.size());
    }
}

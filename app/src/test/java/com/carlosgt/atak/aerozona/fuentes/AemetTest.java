package com.carlosgt.atak.aerozona.fuentes;

import static org.junit.Assert.*;

import com.carlosgt.atak.aerozona.red.Json;
import com.carlosgt.atak.aerozona.red.Servidor;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.GZIPOutputStream;

public class AemetTest {

    @Test
    public void dosPasos() throws IOException {
        Servidor.poner(url -> url.contains("api_key=")
                ? "{\"estado\":200,\"datos\":\"https://opendata.aemet.es/datos/x\"}"
                : "[{\"ok\":1}]");
        final ByteArrayOutputStream b = new ByteArrayOutputStream();
        new Aemet("mi clave").volcar("ruta", b, 1000);
        assertEquals("[{\"ok\":1}]", b.toString("UTF-8"));
        assertTrue(Servidor.pedidas.get(0).endsWith("ruta?api_key=mi+clave"));
    }

    @Test
    public void claveRechazada() {
        Servidor.poner(url -> "{\"estado\":401,\"descripcion\":\"API key invalido\"}");
        try {
            new Aemet("x").volcar("ruta", new ByteArrayOutputStream(), 1000);
            fail();
        } catch (IOException e) {
            assertTrue(e instanceof Aemet.SinClave);
            assertTrue(Aemet.explicar(e).contains("Preferencias de herramientas"));
            assertFalse(e.getMessage().contains("x"));
        }
        try {
            new Aemet(" ").volcar("ruta", new ByteArrayOutputStream(), 1000);
            fail();
        } catch (IOException e) {
            assertTrue(e instanceof Aemet.SinClave);
        }
    }

    @Test
    public void latin9oUtf8() {
        assertEquals("Peñíscola", Aemet.texto("Peñíscola".getBytes(StandardCharsets.UTF_8)));
        assertEquals("Peñíscola", Aemet.texto(new byte[] { 'P', 'e', (byte) 0xF1, (byte) 0xED,
                's', 'c', 'o', 'l', 'a' }));
    }

    @Test
    public void prediccionPorHoras() throws IOException {
        final String json = "[{\"prediccion\":{\"dia\":[{\"fecha\":\"2026-12-18T00:00:00\","
                + "\"temperatura\":[{\"value\":\"9\",\"periodo\":\"12\"},"
                + "{\"value\":\"11\",\"periodo\":\"13\"}],"
                + "\"precipitacion\":[{\"value\":\"Ip\",\"periodo\":\"12\"}],"
                + "\"probPrecipitacion\":[{\"value\":\"40\",\"periodo\":\"0814\"}],"
                + "\"estadoCielo\":[{\"value\":\"12\",\"periodo\":\"12\",\"descripcion\":"
                + "\"Poco nuboso\"}],"
                + "\"vientoAndRachaMax\":[{\"direccion\":[\"NO\"],\"velocidad\":[\"15\"],"
                + "\"periodo\":\"12\"},{\"value\":\"40\",\"periodo\":\"12\"}]}]}}]";
        final long mediodia = Fechas.iso("2026-12-18T11:00:00Z"); // 12:00 en Madrid
        final List<TiempoAemet.Hora> h = new ArrayList<>();
        TiempoAemet.horas(Json.leer(json), mediodia, h);
        assertEquals(2, h.size());
        final TiempoAemet.Hora a = h.get(0);
        assertEquals(mediodia, a.ms);
        assertEquals(9d, a.temperatura, 0);
        assertEquals(0d, a.lluviaMm, 0);
        assertEquals(40d, a.probLluvia, 0);
        assertEquals("NO", a.direccion);
        assertEquals(15d, a.vientoKmh, 0);
        assertEquals(40d, a.rachaKmh, 0);
        assertEquals("Poco nuboso", a.cielo);
        assertTrue(Double.isNaN(h.get(1).vientoKmh)); // ausente no es cero
    }

    @Test
    public void estacionesCercanas() throws IOException {
        assertEquals(39.8233, TiempoAemet.gms("394924N"), 1e-3);
        assertEquals(-2.8858, TiempoAemet.gms("0025309W"), 1e-3);
        assertTrue(Double.isNaN(TiempoAemet.gms("39N")));
        final Object inv = Json.leer("[{\"indicativo\":\"8414A\",\"latitud\":\"392900N\","
                + "\"longitud\":\"0002800W\"},{\"indicativo\":\"8416\",\"latitud\":\"392800N\","
                + "\"longitud\":\"0002200W\"},{\"indicativo\":\"../x\",\"latitud\":\"392800N\","
                + "\"longitud\":\"0002200W\"},{\"indicativo\":\"0076\",\"latitud\":\"412900N\","
                + "\"longitud\":\"0020400E\"}]");
        assertEquals(Arrays.asList("8416", "8414A"),
                TiempoAemet.estaciones(inv, 39.47, -0.37, 3));
    }

    @Test
    public void ultimaLectura() throws IOException {
        final Object o = Json.leer("[{\"idema\":\"8416\",\"ubi\":\"VALENCIA\",\"lat\":39.48,"
                + "\"lon\":-0.37,\"fint\":\"2026-12-18T10:00:00+0000\",\"vv\":3.1},"
                + "{\"idema\":\"8416\",\"ubi\":\"VALENCIA\",\"lat\":39.48,\"lon\":-0.37,"
                + "\"fint\":\"2026-12-18T11:00:00+0000\",\"vv\":5.0,\"vmax\":11.2}]");
        final TiempoAemet.Observacion x = TiempoAemet.ultima(o, 39.47, -0.37);
        assertEquals("2026-12-18T11:00:00+0000", x.hora);
        assertEquals(5.0, x.vientoMs, 0);
        assertTrue(Double.isNaN(x.temperatura));
        final TiempoAemet.Informe r = new TiempoAemet.Informe();
        r.observacion = x;
        assertTrue(TiempoAemet.racheado(r));
        assertTrue(TiempoAemet.texto(r, -0.37).contains("Temperatura: —"));
    }

    // ---- avisos

    private static String cap(String id, String nivel, String referencias, String expira) {
        return "<?xml version=\"1.0\"?><alert xmlns=\"urn:oasis:names:tc:emergency:cap:1.2\">"
                + "<identifier>" + id + "</identifier><status>Actual</status>"
                + "<msgType>Alert</msgType><references>" + referencias + "</references>"
                + "<info><language>es-ES</language><onset>2026-12-18T10:00:00+01:00</onset>"
                + "<expires>" + expira + "</expires><headline>Aviso " + nivel + " por vientos"
                + "</headline><description>Rachas de 70 km/h.</description>"
                + "<parameter><valueName>AEMET-Meteoalerta nivel</valueName><value>" + nivel
                + "</value></parameter><parameter><valueName>AEMET-Meteoalerta fenomeno"
                + "</valueName><value>VI;Vientos</value></parameter>"
                + "<area><areaDesc>Litoral</areaDesc><polygon>39,-1 39,0 40,0 40,-1 39,-1"
                + "</polygon></area></info></alert>";
    }

    private static void entrada(ByteArrayOutputStream tar, String nombre, byte[] datos) {
        final byte[] c = new byte[512];
        System.arraycopy(nombre.getBytes(StandardCharsets.US_ASCII), 0, c, 0, nombre.length());
        final byte[] t = String.format("%011o", datos.length).getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(t, 0, c, 124, t.length);
        c[156] = '0';
        tar.write(c, 0, 512);
        tar.write(datos, 0, datos.length);
        tar.write(new byte[(512 - datos.length % 512) % 512], 0, (512 - datos.length % 512) % 512);
    }

    @Test
    public void avisosDelTar() throws Exception {
        final ByteArrayOutputStream tar = new ByteArrayOutputStream();
        entrada(tar, "a.xml", cap("A1", "amarillo", "", "2026-12-18T23:00:00+01:00")
                .getBytes(StandardCharsets.UTF_8));
        // B1 sustituye a A1; C1 es verde y no cuenta.
        entrada(tar, "b.xml", cap("B1", "naranja", "AEMET,A1,2026-12-18T09:00:00+01:00",
                "2026-12-18T23:00:00+01:00").getBytes(StandardCharsets.UTF_8));
        entrada(tar, "c.xml", cap("C1", "verde", "", "2026-12-18T23:00:00+01:00")
                .getBytes(StandardCharsets.UTF_8));
        tar.write(new byte[1024], 0, 1024);
        final ByteArrayOutputStream gz = new ByteArrayOutputStream();
        try (GZIPOutputStream g = new GZIPOutputStream(gz)) {
            g.write(tar.toByteArray());
        }
        final List<AvisosAemet.Aviso> todos = AvisosAemet.vigentes(
                AvisosAemet.ficheros(new ByteArrayInputStream(gz.toByteArray())));
        assertEquals(1, todos.size());
        final long ahora = Fechas.iso("2026-12-18T12:00:00Z");
        final List<AvisosAemet.Aviso> aqui = AvisosAemet.en(todos, 39.5, -0.5, ahora);
        assertEquals(1, aqui.size());
        assertEquals("naranja", aqui.get(0).nivel);
        assertEquals("Vientos", aqui.get(0).fenomeno);
        assertTrue(AvisosAemet.en(todos, 41, -0.5, ahora).isEmpty()); // fuera del polígono
        assertTrue(AvisosAemet.en(todos, 39.5, -0.5, ahora + 86_400_000L).isEmpty()); // caducado
    }

    @Test(expected = IOException.class)
    public void tarCortado() throws IOException {
        final ByteArrayOutputStream tar = new ByteArrayOutputStream();
        entrada(tar, "a.xml", new byte[2000]);
        AvisosAemet.ficheros(new ByteArrayInputStream(Arrays.copyOf(tar.toByteArray(), 1000)));
    }
}

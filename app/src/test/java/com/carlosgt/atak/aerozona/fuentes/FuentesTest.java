package com.carlosgt.atak.aerozona.fuentes;

import static org.junit.Assert.*;

import com.carlosgt.atak.aerozona.modelo.Boletin;
import com.carlosgt.atak.aerozona.modelo.Ficha;
import com.carlosgt.atak.aerozona.modelo.Limite;
import com.carlosgt.atak.aerozona.modelo.Obstaculos;
import com.carlosgt.atak.aerozona.modelo.Punto;
import com.carlosgt.atak.aerozona.modelo.Tendido;
import com.carlosgt.atak.aerozona.modelo.Zona;
import com.carlosgt.atak.aerozona.plan.Mision;
import com.carlosgt.atak.aerozona.red.Servidor;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class FuentesTest {

    private static final String VACIA = "{\"features\":[]}";
    private static final String ANILLO = "\"geometry\":{\"rings\":[[[0,0],[0,1],[1,1],[1,0],[0,0]]]}";

    @Rule
    public final TemporaryFolder carpeta = new TemporaryFolder();

    private static String recurso(String nombre) throws IOException {
        try (InputStream in = FuentesTest.class.getResourceAsStream("/" + nombre)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static InputStream dato(String nombre) throws IOException {
        return new FileInputStream(new File("src/main/assets", nombre));
    }

    // ---- zonas UAS

    @Test
    public void zonasUasReales() throws Exception {
        final String aero = recurso("uas.json");
        Servidor.poner(url -> url.contains("/MapServer/2/") ? aero : VACIA);
        final ZonasUas fuente = new ZonasUas(carpeta.getRoot(), new Cuadricula(157, -2));
        final List<Zona> zonas = fuente.obtener(true).datos;
        assertEquals(3, Servidor.pedidas.size());
        assertTrue(Servidor.pedidas.get(0).contains("geometry=-0.5000%2C39.2500%2C-0.2500%2C39.5000"));
        assertFalse(zonas.isEmpty());
        final Zona z = zonas.get(0);
        assertEquals("uas:Aero:564", z.id);
        assertEquals("LEBT0", z.identificador);
        assertEquals("uas:REQ_AUTHORIZATION", z.grupo());
        assertEquals("900 m AGL", z.techo.texto(""));
        assertEquals(Limite.Referencia.SUPERFICIE, z.suelo.referencia);
        assertFalse(z.mensaje, z.mensaje.contains("<"));
        assertEquals(0L, z.desde);
        // Lo leído del disco es lo mismo.
        assertEquals(zonas.size(), fuente.obtener(false).datos.size());
    }

    private static Zona buscar(List<Zona> zonas, String identificador) {
        for (Zona z : zonas)
            if (z.identificador.equals(identificador))
                return z;
        throw new AssertionError(identificador);
    }

    /**
     * §11.2, punto 2: el suelo como lo publica ENAIRE. La ATZ VALENCIA trae «60 m AGL» en el
     * campo numérico (el escalón en que se vuela a la vista), pero «Nivel inferior: SFC» en el
     * texto. Se muestra SFC en la cabecera y el selector, en la ficha y en el filtro por misión.
     */
    @Test
    public void sueloComoLoPublicaEnaire() throws Exception {
        final String aero = recurso("uas.json");
        Servidor.poner(url -> url.contains("/MapServer/2/") ? aero : VACIA);
        final List<Zona> zonas = new ZonasUas(carpeta.getRoot(), new Cuadricula(157, -2))
                .obtener(true).datos;

        for (String id : new String[] { "LEVC AT", "LEVC_CT", "LEBT AT" }) {
            final Zona z = buscar(zonas, id);
            assertEquals(id, Limite.Referencia.SUPERFICIE, z.suelo.referencia);
            assertEquals(id, "SFC", z.suelo.texto(""));
            assertEquals(id, 0d, z.suelo.pies(), 0d);
        }
        final Zona atz = buscar(zonas, "LEVC AT");
        // Cabecera y selector (los dos usan el mismo rótulo).
        final String rotulo = Ficha.rotuloSelector(atz);
        assertTrue(rotulo, rotulo.startsWith("ATZ VALENCIA (") && rotulo.contains("): SFC – "));
        assertFalse(rotulo, rotulo.contains("60 m"));
        // Ficha: SFC en los límites; la nota de los 60 m, solo en el texto de ENAIRE.
        final String ficha = Ficha.de(atz, new Ad218()).texto;
        assertTrue(ficha, ficha.contains("Va desde SFC hasta "));
        assertFalse(ficha, ficha.contains("60 m AGL"));
        assertTrue(ficha, ficha.contains("altura máxima de 60m"));
        // Filtro por misión: un vuelo a 30 m no la quita, porque empieza en el suelo.
        final Mision m = new Mision(true, Mision.Categoria.A1, 30, false, false, false, false);
        assertEquals(Mision.Veredicto.SE_VE, m.veredicto(atz));
        assertFalse(m.gestiones(atz).isEmpty());

        // Lo que el texto no dice con números se queda como el campo.
        final Zona tma = buscar(zonas, "LECL_TMA");
        assertEquals(Limite.Referencia.AGL, tma.suelo.referencia);
        assertEquals("305 m AGL", tma.suelo.texto(""));
        // Sin «Nivel inferior» en el texto, el campo.
        assertEquals("45 m AGL", buscar(zonas, "LEVC45").suelo.texto(""));
        // En niveles de vuelo, como los publica.
        assertEquals(Limite.Referencia.NIVEL_DE_VUELO, buscar(zonas, "LETR82").suelo.referencia);
    }

    /** §11.2, punto 5: la zona urbana genérica de ENAIRE, sin nombre, no sale como «NPLONA». */
    @Test
    public void entornoUrbanoSinNombre() {
        final Map<String, Object> a = new HashMap<>();
        a.put("OBJECTID", 3d);
        a.put("identifier", "NPLONA");
        a.put("name", "");
        a.put("type", "REQ_AUTHORIZATION");
        a.put("lower", 0d);
        a.put("lowerReference", "AGL");
        a.put("upper", 900d);
        a.put("upperReference", "AGL");
        a.put("uom", "M");
        final Map<String, Object> g = new HashMap<>();
        g.put("rings", Arrays.asList(Arrays.asList(Arrays.asList(-2.1, 35.8),
                Arrays.asList(4.6, 35.8), Arrays.asList(4.6, 42.8), Arrays.asList(-2.1, 35.8))));
        final Zona urbana = ZonasUas.zona("Urbano", a, g);
        assertEquals("Entorno urbano", urbana.titulo());
        assertEquals("NPLONA", urbana.identificador);
        assertEquals("Entorno urbano (Requiere autorización): SFC – 900 m AGL",
                Ficha.rotuloSelector(urbana));
        // En las otras capas, sin nombre sigue saliendo el identificador.
        assertEquals("NPLONA", ZonasUas.zona("Infraestructuras", a, g).titulo());
    }

    @Test
    public void nivelInferiorDelTexto() {
        final Limite campo = Limite.de(60, "M", "AGL");
        assertSame(campo, ZonasUas.sueloPublicado("", campo));
        assertSame(campo, ZonasUas.sueloPublicado(null, campo));
        assertSame(campo, ZonasUas.sueloPublicado("Nivel inferior: según sector", campo));
        assertEquals("SFC", ZonasUas.sueloPublicado("Horario: HR AD\nNivel inferior: SFC\n"
                + "Nivel superior: 2500ft AMSL", campo).texto(""));
        assertEquals(Limite.Referencia.SUPERFICIE,
                ZonasUas.sueloPublicado("nivel inferior:GND", campo).referencia);
        // Una nota con «60 m» no cambia nada: no se deduce de las notas.
        assertSame(campo, ZonasUas.sueloPublicado(
                "Están permitidas las operaciones VLOS a una altura máxima de 60m", campo));
    }

    private static String uas(int id, String identificador) {
        return "{\"attributes\":{\"OBJECTID\":" + id + ",\"identifier\":\"" + identificador
                + "\",\"type\":\"PROHIBITED\"}," + ANILLO + "}";
    }

    @Test
    public void paginasYZonasRepetidas() throws Exception {
        Servidor.poner(url -> {
            if (!url.contains("/MapServer/0/"))
                return VACIA;
            return url.contains("resultOffset=0")
                    ? "{\"features\":[" + uas(1, "A") + "," + uas(2, "B")
                            + "],\"exceededTransferLimit\":true}"
                    : "{\"features\":[" + uas(3, "A") + "," + uas(4, "C") + "]}";
        });
        final List<Zona> zonas = new ZonasUas(carpeta.getRoot(), new Cuadricula(1, 1))
                .obtener(true).datos;
        assertEquals(4, Servidor.pedidas.size());
        assertTrue(Servidor.pedidas.get(1).contains("resultOffset=2"));
        assertEquals(3, zonas.size()); // la segunda «A» es la misma zona con otro número
    }

    @Test
    public void unErrorConRespuesta200NoPasaPorBueno() {
        for (String malo : new String[] { "{\"error\":{\"code\":500,\"message\":\"x\"}}", "{}",
                "<html>mantenimiento</html>" }) {
            Servidor.poner(url -> malo);
            try {
                new Notam(carpeta.getRoot()).obtener(true);
                fail(malo);
            } catch (IOException esperado) {
                assertEquals(0, carpeta.getRoot().list().length);
            }
        }
    }

    @Test
    public void cuadriculasDesdeElCentro() {
        final List<Cuadricula> c = Cuadricula.para(new Caja(39.1, -0.9, 39.9, -0.1), 39.5, -0.5, 48);
        assertEquals(16, c.size());
        assertEquals(new HashSet<>(c).size(), c.size());
        assertEquals(5, Cuadricula.para(new Caja(36, -9, 43, 3), 40, -3, 5).size());
        assertEquals("40.00_-4.00",
                Cuadricula.para(new Caja(39.1, -4.9, 60, -2.9), 40.1, -3.9, 1).get(0).clave());
        assertTrue(Cuadricula.para(new Caja(50, 0, 51, 1), 50, 0, 48).isEmpty());
    }

    @Test
    public void cajaAlrededor() {
        final Caja c = Caja.alrededor(40, -3, 111_320);
        assertEquals(39, c.sur, 1e-6);
        assertEquals(41, c.norte, 1e-6);
        assertEquals(1 / Math.cos(Math.toRadians(40)), c.este + 3, 1e-6);
        assertTrue(Caja.alrededor(89.9, 0, 5e7).contiene(0, 170));
    }

    // ---- NOTAM

    @Test
    public void notamReales() throws Exception {
        final String cuerpo = recurso("notam.json");
        Servidor.poner(url -> cuerpo);
        final List<Zona> l = new Notam(carpeta.getRoot()).obtener(true).datos;
        assertEquals(12, l.size());
        final Zona z = l.get(0);
        assertEquals("V03255/26", z.identificador);
        assertEquals("TRA TOTANA", z.nombre);
        assertEquals("notam:R", z.grupo());
        assertEquals(1790834400000L, z.desde);
        assertEquals(1798725600000L, z.hasta);
        assertEquals("MON-FRI 0600-1400", z.horario);
        assertEquals(4300, z.techo.pies(), 0.1);
        for (Zona n : l)
            assertTrue(n.identificador + " " + n.techo.publicado,
                    n.suelo.presente() && n.techo.presente());
    }

    // ---- espacio aéreo

    @Test
    public void espacioAereo() throws Exception {
        final String ctr = "{\"features\":[{\"attributes\":{\"OBJECTID\":7,\"NAME_TXT\":"
                + "\"VALENCIA CTR\",\"TYPE_CODE\":\"CTR\",\"NIVEL_INF\":\"SFC\",\"NIVEL_SUP\":"
                + "\"1000ft AGL ; 1650 ft AMSL\",\"FREQTRANS_VAL\":\"118.305\",\"FREQ_UOM\":\"C\"},"
                + ANILLO + "},{\"attributes\":{\"OBJECTID\":8,\"TYPE_CODE\":\"D\",\"NIVEL_INF\":"
                + "\"FL245\"}," + ANILLO + "}]}";
        Servidor.poner(url -> url.contains("/6/") || url.contains("/2/") ? ctr : VACIA);
        final List<Zona> l = new EspacioAereo(carpeta.getRoot()).obtener(true).datos;
        assertEquals(6, Servidor.pedidas.size());
        assertEquals(1, l.size()); // repetida en otra capa, y una fuera de alcance
        assertEquals("aereo:CTR", l.get(0).grupo());
        assertEquals("118.305 (canal de 8,33 → 118.3000 MHz)", l.get(0).frecuencia);
    }

    @Test
    public void canalesDe833() {
        assertEquals("118.305 (canal de 8,33 → 118.3000 MHz)", EspacioAereo.frecuencia("118.305", "C"));
        assertEquals("118.310 (canal de 8,33 → 118.3083 MHz)", EspacioAereo.frecuencia("118.310", "C"));
        assertEquals("128.955 (canal de 8,33 → 128.9500 MHz)", EspacioAereo.frecuencia("128.955", "C"));
        assertEquals("118.475 MHz", EspacioAereo.frecuencia("118.475", "MHZ"));
        assertEquals("", EspacioAereo.frecuencia("", "C"));
    }

    // ---- puntos y obstáculos

    @Test
    public void emplazamientos() throws Exception {
        Servidor.poner(url -> "{\"features\":[{\"attributes\":{\"OBJECTID\":1,\"NAME_TXT\":"
                + "\"HOSPITAL\",\"TYPE_CODE\":\"HP\",\"ELEV_VAL\":12.4,\"ELEV_UOM\":\"M\"},"
                + "\"geometry\":{\"x\":-0.4,\"y\":39.5}},{\"attributes\":{\"OBJECTID\":2},"
                + "\"geometry\":{\"x\":\"NaN\",\"y\":\"NaN\"}}]}");
        final List<Punto> l = new Emplazamientos(carpeta.getRoot()).obtener(true).datos;
        assertEquals(1, l.size());
        assertEquals(Punto.HELI, l.get(0).grupo);
        assertEquals("12 m", l.get(0).elevacion);
    }

    @Test
    public void obstaculosIdaYVuelta() throws Exception {
        final Obstaculos o = new Obstaculos();
        for (int i = 0; i < 3000; i++)
            o.poner(39 + i / 10000d, -1, Obstaculos.Clase.TORRE, 45.5, i == 0 ? Double.NaN : 100);
        o.poner(Double.NaN, 0, Obstaculos.Clase.TORRE, 45, 1);
        o.poner(39, 0, null, 45, 1);
        o.poner(39, 0, Obstaculos.Clase.TORRE, Double.NaN, 1);
        assertEquals(3000, o.total());
        final ByteArrayOutputStream b = new ByteArrayOutputStream();
        o.escribir(b);
        final Obstaculos leidos = Obstaculos.leer(new ByteArrayInputStream(b.toByteArray()));
        assertEquals(3000, leidos.total());
        assertTrue(Double.isNaN(leidos.uno(0).cota));
        assertEquals(45.5, leidos.uno(1).altura, 1e-9);
        final List<Obstaculos.Uno> cerca = leidos.en(39.1, -1.1, 39.2, -0.9, 39.15, -1, 10);
        assertEquals(10, cerca.size());
        assertEquals(39.15, cerca.get(0).lat, 1e-4);
        try {
            Obstaculos.leer(new ByteArrayInputStream(b.toByteArray(), 0, 500));
            fail();
        } catch (IOException esperado) {
            // Cortado: no vale.
        }
    }

    @Test
    public void tendidosDelFichero() throws Exception {
        final Tendidos t = new Tendidos(() -> dato("tendidos.bin"));
        final Caja valencia = new Caja(39.4, -0.6, 39.6, -0.4);
        final List<Tendido> l = t.en(valencia);
        assertFalse(l.isEmpty());
        final Set<String> ids = new HashSet<>();
        for (Tendido x : l) {
            assertTrue(ids.add(x.id));
            assertTrue(x.tension >= 0 && x.tension <= 4);
            assertTrue(x.lat[0] > 38 && x.lat[0] < 41 && x.lon[0] > -2 && x.lon[0] < 1);
        }
        assertTrue(t.en(new Caja(50, 10, 51, 11)).isEmpty());
    }

    @Test
    public void frecuenciasDelAip() throws Exception {
        final Ad218 a = Ad218.leer(dato("ad218.csv"));
        assertEquals("11/26", a.airac());
        assertTrue(a.aerodromos() > 40);
        assertEquals("LEVC", a.oaciEn(null, "VALENCIA", "LEVC CTR"));
        assertNull(a.oaciEn("LEZZ CTR"));
        // Como los escribe ENAIRE en las zonas UAS (§11.2, punto 4).
        assertEquals("LEVC", a.oaciEn("LEVC AT"));
        assertEquals("LEVC", a.oaciEn("LEVC_CT"));
        assertEquals("LEVC", a.oaciEn("LEVC45"));
        assertEquals("LEVC", a.oaciEn("LEVC ATZ"));
        assertNull(a.oaciEn("GENERAL LEVCX", "XLEVC"));
        assertTrue(a.bloque("LEVC"), a.bloque("LEVC").contains("TWR"));
        assertEquals("[a, b \"c\", d,e]", Ad218.campos("a,\"b \"\"c\"\"\",\"d,e\"").toString());
    }

    /** §11.2, punto 4: la ficha de un aeródromo lleva su tabla AD 2.18, se toque en la capa que sea. */
    @Test
    public void fichaDeAerodromoConSusFrecuencias() throws Exception {
        final Ad218 tabla = Ad218.leer(dato("ad218.csv"));
        final Zona atz = new Zona(Zona.Origen.AEREO, "aereo:1248");
        atz.tipo = "ATZ";
        atz.identificador = "LEVC ATZ";
        atz.nombre = "ATZ VALENCIA";
        atz.suelo = Limite.leer("SFC");
        final String t = Ficha.de(atz, tabla).texto;
        assertTrue(t, t.contains("Frecuencias de LEVC (AIP AD 2.18, AIRAC 11/26):"));
        assertTrue(t, t.contains("Valencia TWR  118.555 MHz (8,33)"));

        final String aero = recurso("uas.json");
        Servidor.poner(url -> url.contains("/MapServer/2/") ? aero : VACIA);
        final List<Zona> zonas = new ZonasUas(carpeta.getRoot(), new Cuadricula(157, -2))
                .obtener(true).datos;
        for (String id : new String[] { "LEVC AT", "LEVC_CT", "LEVC45" }) {
            final String f = Ficha.de(buscar(zonas, id), tabla).texto;
            assertTrue(id + ": " + f, f.contains("Frecuencias de LEVC (AIP AD 2.18"));
        }
        // Una zona UAS que no es de aeródromo no la lleva, aunque se llame igual.
        final Zona urbana = buscar(zonas, "LEVC45");
        urbana.capa = "Urbano";
        assertFalse(Ficha.de(urbana, tabla).texto.contains("AIP AD 2.18"));
    }

    // ---- METAR

    @Test
    public void metar() throws Exception {
        Servidor.poner(url -> url.contains("/taf") ? "no es json" : "[{\"icaoId\":\"LEVC\",\"lat\":39.49,"
                + "\"lon\":-0.48,\"fltCat\":\"VFR\",\"obsTime\":1797408000,\"wdir\":\"VRB\",\"wspd\":3,"
                + "\"visib\":\"6+\",\"clouds\":[{\"cover\":\"FEW\",\"base\":800},{\"cover\":\"OVC\","
                + "\"base\":4000},{\"cover\":\"BKN\",\"base\":2500}],\"rawOb\":\"METAR LEVC\"},"
                + "{\"icaoId\":\"LEXX\"},{\"icaoId\":\"LEAL\",\"lat\":38.2,\"lon\":-0.5}]");
        final List<Boletin> l = new Metar(carpeta.getRoot(), new Caja(38, -1, 40, 0)).obtener(true).datos;
        assertEquals(2, l.size());
        final Boletin b = l.get(0);
        assertEquals("metar:VFR", b.grupo());
        assertEquals("variable, 3 kt", b.textoViento());
        assertEquals("≥ 10 km", b.textoVisibilidad());
        assertEquals("2500 ft", b.textoTecho());
        assertTrue(b.tafNoDisponible);
        final Boletin vacio = l.get(1);
        assertEquals("metar:?", vacio.grupo());
        assertEquals("no informado", vacio.textoViento());
        assertEquals("no informada", vacio.textoVisibilidad());
        vacio.velocidad = 0;
        assertEquals("calma", vacio.textoViento());
        vacio.velocidad = 12;
        vacio.viento = 40;
        assertEquals("040°, 12 kt", vacio.textoViento());
    }

    @Test
    public void sinEstacionesNoEsUnFallo() throws Exception {
        Servidor.poner(url -> "");
        Servidor.codigo = 204;
        assertTrue(new Metar(carpeta.getRoot(), new Caja(38, -1, 40, 0)).obtener(true).datos.isEmpty());
    }

    @Test
    public void tafPorLineas() {
        assertEquals("TAF LEVC 161100Z 24010KT\n  BECMG 1612/1614 9999\n  PROB30 TEMPO 1615/1618 RA"
                        + "\n  TEMPO 1620/1622 BR\n  FM162200 30005KT",
                Boletin.tafPorLineas("TAF LEVC 161100Z 24010KT BECMG 1612/1614 9999 PROB30 TEMPO "
                        + "1615/1618 RA TEMPO 1620/1622 BR FM162200 30005KT"));
    }

    @Test
    public void fechas() {
        assertEquals(1797408000000L, Fechas.iso("2026-12-16T08:00:00Z"));
        assertEquals(1797408000000L, Fechas.iso("2026-12-16T09:00:00+01:00"));
        assertEquals(1797408000000L, Fechas.iso("2026-12-16 08:00"));
        assertEquals(0L, Fechas.iso("mañana"));
    }

    @Test
    public void html() {
        assertEquals("Uno\ndos [https://a.es] & tres",
                Html.texto("<b>Uno</b><br/><a href=\"https://a.es\">dos</a> &amp; tres"));
        assertEquals("usuario@example.com", Html.texto("<a href='mailto:usuario@example.com'>usuario@example.com</a>"));
        assertEquals("Nombre", Html.nombre("Nombre<br>nota"));
        assertEquals("nota", Html.resto("Nombre<br>nota"));
    }
}

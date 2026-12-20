package com.carlosgt.atak.aerozona.mapa;

import android.opengl.GLES30;
import android.util.Pair;

import com.atakmap.map.MapRenderer;
import com.atakmap.map.layer.Layer;
import com.atakmap.map.layer.opengl.GLAbstractLayer2;
import com.atakmap.map.layer.opengl.GLLayer2;
import com.atakmap.map.layer.opengl.GLLayerSpi2;
import com.atakmap.map.opengl.GLMapView;
import com.atakmap.opengl.GLTexture;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.DoubleBuffer;
import java.nio.FloatBuffer;

/**
 * Dibuja {@link CapaTerreno} pegada al relieve. Parte del ejemplo del SDK de TAK (helloworld,
 * GLExampleLayer), con dos cambios: cada imagen estrena textura, así no queda resto de una
 * anterior más grande, y se avisa a ATAK de que repinte la superficie.
 */
public final class GLCapaTerreno extends GLAbstractLayer2 {

    public static final GLLayerSpi2 SPI = new GLLayerSpi2() {
        @Override
        public int getPriority() {
            return 1;
        }

        @Override
        public GLLayer2 create(Pair<MapRenderer, Layer> o) {
            return o.second instanceof CapaTerreno
                    ? new GLCapaTerreno(o.first, (CapaTerreno) o.second) : null;
        }
    };

    private final CapaTerreno capa;
    private final DoubleBuffer esquinas = reservar(8 * 8).asDoubleBuffer();
    private final FloatBuffer enPantalla = reservar(8 * 4).asFloatBuffer();
    private final ByteBuffer enTextura = reservar(8 * 4);
    // Solo desde el hilo de OpenGL.
    private GLTexture textura;
    private boolean parada;

    private GLCapaTerreno(MapRenderer mapa, CapaTerreno capa) {
        super(mapa, capa, GLMapView.RENDER_PASS_SURFACE);
        this.capa = capa;
    }

    private static ByteBuffer reservar(int octetos) {
        return ByteBuffer.allocateDirect(octetos).order(ByteOrder.nativeOrder());
    }

    @Override
    public void start() {
        super.start();
        runOnGLThread(() -> parada = false);
        capa.oyente(nueva -> runOnGLThread(() -> cargar(nueva)));
    }

    @Override
    public void stop() {
        capa.oyente(null);
        super.stop();
    }

    @Override
    public void release() {
        parada = true;
        soltar();
        super.release();
    }

    private void soltar() {
        if (textura != null)
            textura.release();
        textura = null;
    }

    private void cargar(CapaTerreno.Imagen i) {
        soltar();
        if (i != null && !parada) {
            // Octetos y no un Bitmap: Android multiplicaría los colores por su opacidad, y
            // GLTexture lo hace otra vez al dibujar.
            final ByteBuffer rgba = reservar(i.colores.length * 4);
            for (int c : i.colores)
                rgba.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c)
                        .put((byte) (c >>> 24));
            rgba.flip();
            textura = new GLTexture(i.ancho, i.alto, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE);
            // Sin mezclar celdas vecinas: cada color es de una sola.
            textura.setMagFilter(GLES30.GL_NEAREST);
            textura.setMinFilter(GLES30.GL_NEAREST);
            textura.load(rgba, 0, 0, i.ancho, i.alto);
            final float u = (float) i.ancho / textura.getTexWidth();
            final float v = (float) i.alto / textura.getTexHeight();
            enTextura.clear();
            // Noroeste, nordeste, sudeste y suroeste.
            for (float f : new float[] { 0f, 0f, u, 0f, u, v, 0f, v })
                enTextura.putFloat(f);
            enTextura.flip();
            esquinas.clear();
            esquinas.put(new double[] { i.oeste, i.norte, i.este, i.norte, i.este, i.sur, i.oeste,
                    i.sur });
            esquinas.flip();
        }
        invalidateNoSync();
    }

    @Override
    protected void drawImpl(GLMapView vista, int pase) {
        if (textura == null || (pase & getRenderPass()) == 0)
            return;
        vista.forward(esquinas, enPantalla);
        // Mezcla por su cuenta y deja OpenGL como ATAK lo tiene aquí: sin mezcla.
        textura.draw(4, GLES30.GL_FLOAT, enTextura, enPantalla);
    }
}

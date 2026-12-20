package com.carlosgt.atak.aerozona.red;

import com.atakmap.coremap.log.Log;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;

/**
 * Hilos de trabajo. Un error que se escape de una tarea (falta de memoria, por ejemplo) se anota
 * y no pasa de ahí: si llega al gestor de fallos de ATAK, ATAK se cierra.
 */
public final class Hilos {

    private static final String ETIQUETA = "AeroZona";

    private Hilos() {
    }

    /** Un solo hilo: las tareas van en orden. */
    public static ScheduledExecutorService uno(String nombre) {
        final ScheduledThreadPoolExecutor e = new ScheduledThreadPoolExecutor(1, tarea -> {
            final Thread t = new Thread(protegida(tarea), "AeroZona-" + nombre);
            t.setDaemon(true);
            return t;
        });
        e.setRemoveOnCancelPolicy(true);
        e.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        return e;
    }

    /** La tarea con sus errores recogidos: un ejecutor programado se los traga sin decir nada. */
    public static Runnable protegida(Runnable tarea) {
        return () -> {
            try {
                tarea.run();
            } catch (Throwable e) {
                try {
                    Log.e(ETIQUETA, "error en " + Thread.currentThread().getName(), e);
                } catch (Throwable sinMemoria) {
                    // No queda memoria ni para anotarlo.
                }
            }
        };
    }
}

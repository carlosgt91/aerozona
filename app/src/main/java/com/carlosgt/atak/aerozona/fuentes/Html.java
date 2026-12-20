package com.carlosgt.atak.aerozona.fuentes;

/**
 * ENAIRE escribe los mensajes como trozos de HTML. Aquí quedan en texto: las etiquetas pasan a
 * saltos de línea o a nada y la dirección de un enlace se conserva, porque puede hacer falta
 * escribirla a mano.
 */
public final class Html {

    private Html() {
    }

    public static String texto(String html) {
        if (html == null || html.isEmpty())
            return "";
        String s = html;
        s = s.replaceAll("(?is)<a\\s[^>]*href\\s*=\\s*['\"]([^'\"]+)['\"][^>]*>(.*?)</a>",
                "$2 [$1]");
        s = s.replaceAll("(?i)<br\\s*/?>|</p>|</li>|</div>|<p[^>]*>", "\n");
        s = s.replaceAll("(?s)<[^>]+>", "");
        final String[][] entidades = {
                { "&nbsp;", " " }, { "&lt;", "<" }, { "&gt;", ">" }, { "&quot;", "\"" },
                { "&#39;", "'" }, { "&aacute;", "á" }, { "&eacute;", "é" }, { "&iacute;", "í" },
                { "&oacute;", "ó" }, { "&uacute;", "ú" }, { "&ntilde;", "ñ" }, { "&amp;", "&" }
        };
        for (String[] e : entidades)
            s = s.replace(e[0], e[1]);
        // Un enlace de correo, o uno cuyo texto ya es la dirección, no se repite.
        s = s.replaceAll("(?i) \\[mailto:[^\\]]*\\]", "");
        s = s.replaceAll("(\\S+) \\[\\1\\]", "$1");
        s = s.replaceAll("[ \\t]+", " ").replaceAll(" *\\n *", "\n").replaceAll("\\n{3,}", "\n\n");
        return s.replaceAll(" ([,.;])", "$1").trim();
    }

    /** Un nombre: solo la primera línea, porque ENAIRE a veces añade notas detrás. */
    public static String nombre(String html) {
        final String t = texto(html);
        final int salto = t.indexOf('\n');
        return salto < 0 ? t : t.substring(0, salto).trim();
    }

    /** Lo que seguía a la primera línea de un nombre. */
    public static String resto(String html) {
        final String t = texto(html);
        final int salto = t.indexOf('\n');
        return salto < 0 ? "" : t.substring(salto + 1).trim();
    }
}

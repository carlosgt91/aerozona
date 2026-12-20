package com.carlosgt.atak.aerozona.modelo;

/** Nombre y color de cada grupo de elementos. La única leyenda del plugin. */
public final class Grupos {

    private Grupos() {
    }

    /** Los códigos desconocidos se muestran con su identificador: nunca se descartan. */
    public static String nombre(String grupo) {
        switch (grupo) {
            case "uas:PROHIBITED":
                return "Prohibido";
            case "uas:REQ_AUTHORIZATION":
            case "uas:REQ_AUTHORISATION":
                return "Requiere autorización";
            case "uas:CONDITIONAL":
                return "Permitido con condiciones";
            case "uas:NO_RESTRICTION":
                return "Sin restricción";
            case "notam:WU":
                return "NOTAM de actividad UAS";
            case "notam:R":
                return "NOTAM de restricción";
            case "notam:OTRO":
                return "Otros NOTAM";
            case "aereo:CTR":
                return "CTR";
            case "aereo:CTR-P":
                return "CTR-P";
            case "aereo:ATZ":
                return "ATZ";
            case "aereo:FIZ":
                return "FIZ";
            case "aereo:RMZ":
                return "RMZ (radio obligatoria)";
            case "aereo:TMZ":
                return "TMZ (transpondedor obligatorio)";
            case "aereo:P":
                return "Zona prohibida (P)";
            case "aereo:R":
                return "Zona restringida (R)";
            case "aereo:D":
                return "Zona peligrosa (D)";
            case "aereo:TRA":
                return "Zona reservada (TRA)";
            case "aereo:TSA":
                return "Zona segregada (TSA)";
            case "aereo:DEPORTE":
                return "Actividad deportiva";
            case "punto:HELI":
                return "Helipuertos";
            case "punto:VUELO_LIBRE":
                return "Parapente, paramotor y vuelo sin motor";
            case "obst:POSTE":
                return "Apoyos eléctricos y postes";
            case "obst:TORRE":
                return "Antenas y torres";
            case "obst:AEROGENERADOR":
                return "Aerogeneradores";
            case "obst:OTRO":
                return "Grúas, chimeneas y otros";
            case "tendido:4":
                return "Tendido de 400 kV";
            case "tendido:3":
                return "Tendido de 220 kV";
            case "tendido:2":
                return "Tendido de 100 a 150 kV";
            case "tendido:1":
                return "Tendido de menos de 100 kV";
            case "tendido:0":
                return "Tendido sin tensión publicada";
            case "metar:VFR":
            case "metar:MVFR":
            case "metar:IFR":
            case "metar:LIFR":
                return "METAR " + grupo.substring(6);
            case "metar:?":
                return "METAR sin categoría";
            default:
                return grupo.substring(grupo.indexOf(':') + 1);
        }
    }

    /** Color opaco, ARGB. */
    public static int color(String grupo) {
        switch (grupo) {
            case "uas:PROHIBITED":
                return 0xFFE02020;
            case "uas:REQ_AUTHORIZATION":
            case "uas:REQ_AUTHORISATION":
                return 0xFFF58A1F;
            case "uas:CONDITIONAL":
                return 0xFFF2CE1B;
            case "uas:NO_RESTRICTION":
                return 0xFF3FAE49;
            case "notam:WU":
                return 0xFFE6E600;
            case "notam:R":
                return 0xFFFF2D55;
            case "notam:OTRO":
                return 0xFFE69400;
            case "aereo:CTR":
            case "aereo:CTR-P":
                return 0xFF2F7DE1;
            case "aereo:ATZ":
                return 0xFF20B5C9;
            case "aereo:FIZ":
                return 0xFF1FA187;
            case "aereo:RMZ":
                return 0xFF8C9EFF;
            case "aereo:TMZ":
                return 0xFF9AA5B1;
            case "aereo:P":
                return 0xFFC2185B;
            case "aereo:R":
                return 0xFFD65DB1;
            case "aereo:D":
                return 0xFF9C5BD6;
            case "aereo:TRA":
            case "aereo:TSA":
                return 0xFFB98AE8;
            case "aereo:DEPORTE":
                return 0xFFB5895B;
            case "punto:HELI":
                return 0xFF4FC3F7;
            case "punto:VUELO_LIBRE":
                return 0xFFAED581;
            case "obst:POSTE":
                return 0xFFFFD54F;
            case "obst:TORRE":
                return 0xFFFF8A65;
            case "obst:AEROGENERADOR":
                return 0xFFE0E0E0;
            case "obst:OTRO":
                return 0xFFBCAAA4;
            case "tendido:4":
                return 0xFFFF1744;
            case "tendido:3":
                return 0xFFFF9100;
            case "tendido:2":
                return 0xFFFFEA00;
            case "tendido:1":
            case "tendido:0":
                return 0xFFF4FF81;
            case "metar:VFR":
                return 0xFF2EAD4B;
            case "metar:MVFR":
                return 0xFF3D7BFF;
            case "metar:IFR":
                return 0xFFE53935;
            case "metar:LIFR":
                return 0xFFD63AD6;
            default:
                return 0xFFB0B0B0;
        }
    }

    /** Orden de gravedad de un tipo de zona, para poner primero lo más restrictivo. */
    public static int gravedad(String grupo) {
        switch (grupo) {
            case "uas:PROHIBITED":
            case "aereo:P":
                return 5;
            case "notam:R":
            case "aereo:R":
                return 4;
            case "uas:REQ_AUTHORIZATION":
            case "uas:REQ_AUTHORISATION":
            case "aereo:CTR":
            case "aereo:CTR-P":
            case "aereo:ATZ":
            case "aereo:FIZ":
            case "aereo:TRA":
            case "aereo:TSA":
                return 3;
            case "uas:NO_RESTRICTION":
                return 0;
            case "uas:CONDITIONAL":
            case "notam:OTRO":
            case "aereo:DEPORTE":
                return 1;
            default:
                return 2; // también lo desconocido: mejor de más que de menos
        }
    }
}

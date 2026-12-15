package salta;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Lettore JSON minimo: oggetti, liste, testi, numeri (Double), booleani e null. */
final class Json {
    private final String s;
    private int i;

    private Json(String s) { this.s = s; }

    static Object leggi(String testo) {
        Json j = new Json(testo);
        Object v = j.valore(0);
        j.spazi();
        if (j.i != testo.length()) throw j.errore("testo in eccesso");
        return v;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> mappa(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : Collections.<String, Object>emptyMap();
    }

    @SuppressWarnings("unchecked")
    static List<Object> lista(Object o) {
        return o instanceof List ? (List<Object>) o : Collections.emptyList();
    }

    /** Testo del campo, oppure "" se manca. */
    static String testo(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v == null ? "" : v.toString();
    }

    /** Numero del campo: YouTube manda i numeri come testo. */
    static double numero(Map<String, Object> m, String k, double predefinito) {
        Object v = m.get(k);
        if (v instanceof Double) return (Double) v;
        if (v == null) return predefinito;
        try {
            return Double.parseDouble(v.toString());
        } catch (NumberFormatException e) {
            return predefinito;
        }
    }

    private IllegalArgumentException errore(String m) {
        return new IllegalArgumentException("JSON non valido a " + i + ": " + m);
    }

    private void spazi() {
        while (i < s.length() && s.charAt(i) <= ' ') i++;
    }

    private char prossimo() {
        if (i >= s.length()) throw errore("fine inattesa");
        return s.charAt(i++);
    }

    private Object valore(int livello) {
        if (livello > 60) throw errore("troppi livelli");
        spazi();
        char c = prossimo();
        switch (c) {
            case '{': {
                Map<String, Object> m = new LinkedHashMap<>();
                spazi();
                if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
                while (true) {
                    spazi();
                    if (prossimo() != '"') throw errore("atteso un nome");
                    String k = stringa();
                    spazi();
                    if (prossimo() != ':') throw errore("atteso ':'");
                    m.put(k, valore(livello + 1));
                    spazi();
                    char d = prossimo();
                    if (d == '}') return m;
                    if (d != ',') throw errore("atteso ',' o '}'");
                }
            }
            case '[': {
                List<Object> l = new ArrayList<>();
                spazi();
                if (i < s.length() && s.charAt(i) == ']') { i++; return l; }
                while (true) {
                    l.add(valore(livello + 1));
                    spazi();
                    char d = prossimo();
                    if (d == ']') return l;
                    if (d != ',') throw errore("atteso ',' o ']'");
                }
            }
            case '"': return stringa();
            case 't': return parola("rue", Boolean.TRUE);
            case 'f': return parola("alse", Boolean.FALSE);
            case 'n': return parola("ull", null);
            default: {
                int da = i - 1;
                while (i < s.length() && "+-.eE0123456789".indexOf(s.charAt(i)) >= 0) i++;
                try {
                    return Double.valueOf(s.substring(da, i));
                } catch (NumberFormatException e) {
                    throw errore("valore sconosciuto");
                }
            }
        }
    }

    private Object parola(String resto, Object v) {
        if (!s.startsWith(resto, i)) throw errore("parola sconosciuta");
        i += resto.length();
        return v;
    }

    private String stringa() {
        int fine = i;
        while (fine < s.length() && s.charAt(fine) != '"' && s.charAt(fine) != '\\') fine++;
        if (fine < s.length() && s.charAt(fine) == '"') { // caso comune: nessun carattere speciale
            String r = s.substring(i, fine);
            i = fine + 1;
            return r;
        }
        StringBuilder b = new StringBuilder();
        while (true) {
            char c = prossimo();
            if (c == '"') return b.toString();
            if (c != '\\') { b.append(c); continue; }
            c = prossimo();
            switch (c) {
                case 'n': b.append('\n'); break;
                case 't': b.append('\t'); break;
                case 'r': b.append('\r'); break;
                case 'b': b.append('\b'); break;
                case 'f': b.append('\f'); break;
                case 'u':
                    if (i + 4 > s.length()) throw errore("codice \\u incompleto");
                    try {
                        b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                    } catch (NumberFormatException e) {
                        throw errore("codice \\u non valido");
                    }
                    i += 4;
                    break;
                default: b.append(c);
            }
        }
    }
}

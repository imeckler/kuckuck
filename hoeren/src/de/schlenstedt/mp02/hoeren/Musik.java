package de.schlenstedt.mp02.hoeren;

import java.text.Collator;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ordnet Musikdateien zu Alben und Interpreten. Massgeblich ist, was in den Dateien steht; Ordner- und Dateinamen
 * („Musik/Interpret/Album/01 Titel“) springen nur ein, wo Angaben fehlen. Ohne Android, damit es sich am Rechner pruefen
 * laesst (hoeren/pruefung/pruefen.sh).
 */
final class Musik {
    /** Eine Datei und was in ihr steht ("" und 0 = keine Angabe). */
    static final class Stueck {
        String datei = "", titel = "", album = "", von = "", albumVon = "";
        int cd, nr, jahr;
        boolean sampler;
    }

    static final class Album {
        String key, titel, von;   // von: wie es unter dem Titel steht („Pino Palladino & Blake Mills“)
        String gruppe;            // Interpret, unter dem das Album einsortiert ist („Pino Palladino“)
        int jahr;
        long neu;                 // zuletzt etwas dazugekommen (Zeit des Ordners)
        boolean lose;             // kein Album, sondern einzelne Titel in einem Ordner: Reihenfolge der Dateinamen
        final List<Stueck> stuecke = new ArrayList<>();
        final Set<String> ordner = new LinkedHashSet<>();
        String cdOrdner;          // gemeinsamer Ordner von „CD 1“, „CD 2“
    }

    static final class Interpret { String name; final List<Album> alben = new ArrayList<>(); }

    // Uebersetzungen, von Lib gesetzt
    static String einzelne = "Einzelne Titel", verschiedene = "Verschiedene Interpreten", ohne = "Ohne Interpret";

    final List<Album> alben = new ArrayList<>();            // nach Titel
    final List<Interpret> interpreten = new ArrayList<>();  // nach Name, ihre Alben nach Jahr

    private static final Pattern CD_ORDNER = Pattern.compile("(?i)^(?:cd|disc|disk)[ ._-]*(\\d{1,2})\\b.*");
    private static final Pattern CD_ENDE = Pattern.compile("(?i)[ ,:–-]*[(\\[]?\\s*\\b(?:cd|disc|disk)\\s*\\.?\\s*(\\d{1,2})(?:\\s*(?:of|von|/)\\s*\\d+)?\\s*[)\\]]?\\s*$");
    private static final Pattern GAST = Pattern.compile("(?i)\\s*[(\\[]?\\s*\\b(?:feat|ft|featuring)\\b\\.?\\s.*$");
    private static final Pattern NUMMER = Pattern.compile("^(?:(\\d)-)?(\\d{1,3})(?:\\s*[._-]\\s*|\\s+)(?=\\S)");
    private static final Pattern ARTIKEL = Pattern.compile("(?i)^(?:the|a|an|der|die|das)\\s+(?=\\S)");
    private static final Set<String> VERSCHIEDEN = new HashSet<>(Arrays.asList("various artists", "various", "va", "v.a.", "v/a", "verschiedene interpreten", "verschiedene", "diverse"));

    // ---------- Namen ----------

    static String sauber(String s) { return s == null ? "" : Normalizer.normalize(s, Normalizer.Form.NFC).replace('\u0000', ' ').replaceAll("\\s+", " ").trim(); }

    /** Gleich trotz Gross und klein, Apostroph und Leerzeichen. */
    static String gleich(String s) { return sauber(s).toLowerCase(Locale.ROOT).replace('’', '\'').replace('‐', '-'); }

    /** „The Beatles“ und „Beatles“ sind derselbe Interpret. */
    static String wer(String s) { String g = gleich(s); return g.startsWith("the ") && g.length() > 4 ? g.substring(4) : g; }

    /** Der Interpret ohne Gaeste: „Yussef Dayes feat. Venna“ -> „Yussef Dayes“. */
    static String haupt(String s) { String h = GAST.matcher(s).replaceFirst("").trim(); return h.isEmpty() ? s : h; }

    private static final Collator ABC = Collator.getInstance(Locale.GERMAN);
    static { ABC.setStrength(Collator.SECONDARY); }

    /** Wie im Regal: ohne Artikel, Umlaute beim Grundbuchstaben, 2 vor 10. */
    static int vergleich(String a, String b) {
        String x = regal(a), y = regal(b);
        int i = 0, j = 0;
        while (i < x.length() && j < y.length()) {
            boolean zi = ziffer(x.charAt(i)), zj = ziffer(y.charAt(j));
            if (zi != zj) return zi ? -1 : 1;
            int ei = ende(x, i, zi), ej = ende(y, j, zj), c;
            String p = x.substring(i, ei), q = y.substring(j, ej);
            if (zi) { p = p.replaceFirst("^0+(?=.)", ""); q = q.replaceFirst("^0+(?=.)", ""); c = p.length() != q.length() ? p.length() - q.length() : p.compareTo(q); }
            else c = ABC.compare(p, q);
            if (c != 0) return c;
            i = ei; j = ej;
        }
        int c = (x.length() - i) - (y.length() - j);
        return c != 0 ? c : a.compareTo(b);
    }
    private static boolean ziffer(char c) { return c >= '0' && c <= '9'; }
    private static int ende(String s, int i, boolean z) { while (i < s.length() && ziffer(s.charAt(i)) == z) i++; return i; }
    private static String regal(String s) {
        String r = s.replaceFirst("^[^\\p{L}\\p{N}]+", "");
        return ARTIKEL.matcher(r.isEmpty() ? s : r).replaceFirst("");
    }

    private static String haeufigste(Collection<String> l) {
        Map<String, Integer> n = new LinkedHashMap<>();
        String b = "";
        for (String s : l) if (!s.isEmpty()) n.merge(s, 1, Integer::sum);
        for (Map.Entry<String, Integer> e : n.entrySet()) if (b.isEmpty() || e.getValue() > n.get(b)) b = e.getKey();
        return b;
    }

    // ---------- Ordnen ----------

    interface Zeit { long von(String ordner); }

    /** alle: je Ordner in der Reihenfolge der Dateinamen. wurzel: der Musikordner. */
    static Musik ordnen(String wurzel, List<Stueck> alle, Zeit zeit) {
        Map<String, List<Stueck>> ordner = new LinkedHashMap<>();
        for (Stueck s : alle) ordner.computeIfAbsent(s.datei.substring(0, s.datei.lastIndexOf('/')), x -> new ArrayList<>()).add(s);
        List<Album> teile = new ArrayList<>();
        for (Map.Entry<String, List<Stueck>> e : ordner.entrySet()) teilen(wurzel, e.getKey(), e.getValue(), teile);

        Musik m = new Musik();
        for (Album t : teile) {
            Album zu = null;
            for (Album a : m.alben) if (zusammen(a, t)) { zu = a; break; }
            if (zu == null) { m.alben.add(t); continue; }
            zu.stuecke.addAll(t.stuecke);
            zu.ordner.addAll(t.ordner);
            if (zu.jahr == 0) zu.jahr = t.jahr;
            if (zu.cdOrdner != null) zu.key = "m:" + zu.cdOrdner;
        }
        Set<String> keys = new HashSet<>();
        for (Album a : m.alben) {
            if (!keys.add(a.key)) { a.key += "#" + gleich(a.titel); keys.add(a.key); }
            reihenfolge(a);
            for (String o : a.ordner) a.neu = Math.max(a.neu, zeit.von(o));
        }
        m.alben.sort((a, b) -> { int c = vergleich(a.titel, b.titel); return c != 0 ? c : vergleich(a.von, b.von); });
        m.nachInterpret();
        return m;
    }

    /** Neueste zuerst. */
    List<Album> neueste() {
        List<Album> r = new ArrayList<>(alben);
        r.sort((a, b) -> Long.compare(b.neu, a.neu));
        return r;
    }

    private static void teilen(String wurzel, String pfad, List<Stueck> l, List<Album> out) {
        boolean oben = pfad.equals(wurzel);
        String[] rel = oben ? new String[0] : pfad.substring(wurzel.length() + 1).split("/");
        int n = rel.length;
        Matcher cd = CD_ORDNER.matcher(n > 1 ? rel[n - 1] : "");
        int cdNr = cd.matches() ? Integer.parseInt(cd.group(1)) : 0;
        if (cdNr > 0) n--;
        String name = n > 0 ? sauber(rel[n - 1]) : einzelne, wer = n > 1 ? sauber(rel[n - 2]) : "";
        int strich = name.indexOf(" - ");
        if (n == 1 && strich > 0) { wer = name.substring(0, strich).trim(); name = name.substring(strich + 3).trim(); }

        // Nummern im Dateinamen gelten nur, wenn alle eine haben: „99 Luftballons“ ist ein Titel
        boolean nummern = true;
        for (Stueck s : l) nummern &= NUMMER.matcher(datei(s)).find();
        nummern &= l.size() > 1 || datei(l.get(0)).startsWith("0");
        Map<String, List<Stueck>> nach = new LinkedHashMap<>();
        for (Stueck s : l) {
            s.titel = sauber(s.titel); s.album = sauber(s.album); s.von = sauber(s.von); s.albumVon = sauber(s.albumVon);
            String d = datei(s);
            Matcher z = NUMMER.matcher(d);
            boolean da = nummern && z.find();
            if (s.titel.isEmpty()) s.titel = da ? d.substring(z.end()) : d;
            if (da && s.nr == 0) { s.nr = Integer.parseInt(z.group(2)); if (s.cd == 0 && z.group(1) != null) s.cd = Integer.parseInt(z.group(1)); }
            Matcher en = CD_ENDE.matcher(s.album);
            if (en.find() && en.start() > 0) { if (s.cd == 0) s.cd = Integer.parseInt(en.group(1)); s.album = s.album.substring(0, en.start()); }
            if (s.cd == 0) s.cd = cdNr;
            nach.computeIfAbsent(gleich(s.album), x -> new ArrayList<>()).add(s);
        }

        List<Stueck> ohneAlbum = nach.remove("");
        List<Stueck> meiste = null, rest = new ArrayList<>();
        int einzeln = 0;
        for (List<Stueck> g : nach.values()) { if (meiste == null || g.size() > meiste.size()) meiste = g; if (g.size() == 1) einzeln++; }
        // Ein Ordner, ein Album: auch wenn Angaben fehlen oder einzelne Dateien abweichen
        if (!oben && (nach.size() <= 1 || meiste.size() * 2 > l.size() && einzeln == nach.size() - 1)) {
            out.add(album(pfad, "m:" + pfad, meiste == null ? name : titel(meiste), l, wer, cdNr));
            return;
        }
        for (List<Stueck> g : nach.values()) if (g.size() > 1) out.add(album(pfad, "m:" + pfad + "#" + gleich(titel(g)), titel(g), g, wer, cdNr));
        for (Stueck s : l) if (ohneAlbum != null && ohneAlbum.contains(s) || nach.containsKey(gleich(s.album)) && nach.get(gleich(s.album)).size() == 1) rest.add(s);
        if (rest.isEmpty()) return;
        Album a = album(pfad, "m:" + pfad, name, rest, "", 0);
        a.lose = true;
        a.jahr = 0;
        out.add(a);
    }

    private static String datei(Stueck s) {
        String d = sauber(s.datei.substring(s.datei.lastIndexOf('/') + 1));
        int p = d.lastIndexOf('.');
        return p > 0 ? d.substring(0, p) : d;
    }

    private static String titel(List<Stueck> l) { List<String> t = new ArrayList<>(); for (Stueck s : l) t.add(s.album); return haeufigste(t); }

    private static Album album(String pfad, String key, String titel, List<Stueck> l, String ordnerWer, int cdNr) {
        Album a = new Album();
        a.key = key; a.titel = titel;
        a.stuecke.addAll(l);
        a.ordner.add(pfad);
        if (cdNr > 0) a.cdOrdner = pfad.substring(0, pfad.lastIndexOf('/'));
        List<String> jahre = new ArrayList<>(), von = new ArrayList<>();
        for (Stueck s : l) { jahre.add(s.jahr > 0 ? "" + s.jahr : ""); von.add(s.von); }
        String j = haeufigste(jahre);
        a.jahr = j.isEmpty() ? 0 : Integer.parseInt(j);
        a.gruppe = gruppe(l, ordnerWer);
        // Haben alle Titel dieselben Interpreten, stehen auch alle da
        String alle = haeufigste(von);
        boolean einig = !alle.isEmpty() && !a.gruppe.equals(verschiedene) && gleich(alle).contains(wer(a.gruppe));
        for (String v : von) einig &= gleich(v).equals(gleich(alle));
        a.von = einig ? alle : a.gruppe;
        return a;
    }

    /** Unter welchem Interpreten steht das Album? */
    private static String gruppe(List<Stueck> l, String ordnerWer) {
        List<String> albumVon = new ArrayList<>(), von = new ArrayList<>();
        Map<String, Integer> zahl = new LinkedHashMap<>();
        for (Stueck s : l) {
            String h = haupt(s.albumVon), v = haupt(s.von);
            if (!h.isEmpty()) { albumVon.add(h); zahl.merge(wer(h), 1, Integer::sum); }
            if (!v.isEmpty()) von.add(v);
        }
        for (Map.Entry<String, Integer> e : zahl.entrySet()) if (e.getValue() * 2 > l.size()) {
            if (VERSCHIEDEN.contains(e.getKey())) return verschiedene;
            List<String> so = new ArrayList<>();
            for (String h : albumVon) if (wer(h).equals(e.getKey())) so.add(h);
            return haeufigste(so);
        }
        String ordner = VERSCHIEDEN.contains(gleich(ordnerWer)) ? verschiedene : ordnerWer;
        if (von.isEmpty()) return ordner;
        // Kein Albuminterpret: derselbe Name in allen Titeln („A“, „A & B“), sonst ist es ein Sampler
        String kurz = von.get(0);
        for (String v : von) if (v.length() < kurz.length()) kurz = v;
        if (VERSCHIEDEN.contains(gleich(kurz))) return verschiedene;
        boolean alle = true, einer = false;
        for (String v : von) { alle &= enthaelt(v, kurz); einer |= enthaelt(v, ordnerWer); }
        if (alle) { List<String> so = new ArrayList<>(); for (String v : von) if (wer(v).equals(wer(kurz))) so.add(v); return haeufigste(so); }
        return einer ? ordnerWer : verschiedene;
    }

    /** Kommt der Name als ganzes Wort vor? „Air“ steckt nicht in „Fairport“. */
    private static boolean enthaelt(String lang, String name) {
        String n = wer(name);
        return !n.isEmpty() && Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(n) + "(?![\\p{L}\\p{N}])").matcher(gleich(lang)).find();
    }

    /** Dasselbe Album in mehreren Ordnern: „CD 1“ und „CD 2“, verschiedene CD-Nummern oder ein Unterordner. Zwei Fassungen desselben Albums bleiben zwei. */
    private static boolean zusammen(Album a, Album b) {
        if (a.lose || b.lose || !gleich(a.titel).equals(gleich(b.titel)) || !wer(a.gruppe).equals(wer(b.gruppe))) return false;
        if (a.cdOrdner != null && a.cdOrdner.equals(b.cdOrdner)) return true;
        Set<Integer> x = new HashSet<>(), y = new HashSet<>();
        for (Stueck s : a.stuecke) x.add(s.cd);
        for (Stueck s : b.stuecke) y.add(s.cd);
        if (!x.contains(0) && !y.contains(0) && Collections.disjoint(x, y)) return true;
        for (String o : a.ordner) for (String p : b.ordner) if (o.startsWith(p + "/") || p.startsWith(o + "/")) return true;
        return false;
    }

    /** CD und Titelnummer; fehlen Nummern oder kommen sie doppelt vor, gelten die Dateinamen. */
    private static void reihenfolge(Album a) {
        if (a.lose) return;
        boolean cds = true, nummern = true;
        Set<Integer> da = new HashSet<>();
        for (Stueck s : a.stuecke) { cds &= s.cd > 0; nummern &= s.nr > 0 && da.add(s.cd * 10000 + s.nr); }
        if (!cds && !nummern) return;
        final boolean mitNr = nummern, mitCd = cds || nummern;
        a.stuecke.sort((s, t) -> mitCd && s.cd != t.cd ? s.cd - t.cd : mitNr ? s.nr - t.nr : 0);
    }

    private void nachInterpret() {
        Map<String, Interpret> m = new LinkedHashMap<>();
        Map<String, List<String>> schreibweisen = new HashMap<>();
        for (Album a : alben) {
            String g = a.gruppe.isEmpty() ? ohne : a.gruppe;
            eintragen(m, schreibweisen, g, a);
            // Lose Titel verschiedener Interpreten stehen zusaetzlich bei jedem von ihnen
            if (!a.lose || !g.equals(verschiedene)) continue;
            Map<String, Album> je = new LinkedHashMap<>();
            for (Stueck s : a.stuecke) {
                String h = haupt(s.von.isEmpty() ? s.albumVon : s.von);
                if (h.isEmpty()) continue;
                Album b = je.computeIfAbsent(wer(h), x -> {
                    Album c = new Album();
                    c.key = a.key + "#i:" + x; c.titel = einzelne; c.von = c.gruppe = h; c.neu = a.neu; c.lose = true;
                    return c;
                });
                b.stuecke.add(s);
            }
            for (Album b : je.values()) eintragen(m, schreibweisen, b.gruppe, b);
        }
        for (Map.Entry<String, Interpret> e : m.entrySet()) {
            e.getValue().name = haeufigste(schreibweisen.get(e.getKey()));
            e.getValue().alben.sort((a, b) -> {
                int x = a.lose ? 10001 : a.jahr == 0 ? 10000 : a.jahr, y = b.lose ? 10001 : b.jahr == 0 ? 10000 : b.jahr;
                return x != y ? x - y : vergleich(a.titel, b.titel);
            });
            interpreten.add(e.getValue());
        }
        interpreten.sort((a, b) -> { int x = hinten(a), y = hinten(b); return x != y ? x - y : vergleich(a.name, b.name); });
    }

    private static int hinten(Interpret i) { return i.name.equals(ohne) ? 2 : i.name.equals(verschiedene) ? 1 : 0; }

    private static void eintragen(Map<String, Interpret> m, Map<String, List<String>> namen, String g, Album a) {
        m.computeIfAbsent(wer(g), x -> new Interpret()).alben.add(a);
        namen.computeIfAbsent(wer(g), x -> new ArrayList<>()).add(g);
    }
}

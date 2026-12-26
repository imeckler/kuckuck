package de.schlenstedt.mp02.hoeren;

import java.util.*;

/** Regeln aus Musik.java an nachgestellten Dateien. Aufruf: hoeren/pruefung/pruefen.sh */
public final class MusikTest {
    static int fehler, zahl;
    static void gleich(String was, Object soll, Object ist) { zahl++; if (!Objects.equals(soll, ist)) { fehler++; System.out.println("FALSCH " + was + "\n  soll " + soll + "\n  ist  " + ist); } }

    /** Pfad | Titel | Album | Interpret | Albuminterpret | CD | Nr | Jahr */
    static Musik.Stueck s(String z) {
        String[] f = z.split("\\|", -1);
        Musik.Stueck s = new Musik.Stueck();
        s.datei = "/M/" + f[0].trim();
        if (f.length > 1) s.titel = f[1].trim();
        if (f.length > 2) s.album = f[2].trim();
        if (f.length > 3) s.von = f[3].trim();
        if (f.length > 4) s.albumVon = f[4].trim();
        if (f.length > 5 && !f[5].trim().isEmpty()) s.cd = Integer.parseInt(f[5].trim());
        if (f.length > 6 && !f[6].trim().isEmpty()) s.nr = Integer.parseInt(f[6].trim());
        if (f.length > 7 && !f[7].trim().isEmpty()) s.jahr = Integer.parseInt(f[7].trim());
        return s;
    }
    static Musik m(String... z) { List<Musik.Stueck> l = new ArrayList<>(); for (String x : z) l.add(s(x)); return Musik.ordnen("/M", l, o -> 0); }
    /** „Titel / von: Stuecke“ je Album */
    static String alben(Musik m) { StringBuilder b = new StringBuilder(); for (Musik.Album a : m.alben) b.append(b.length() > 0 ? "; " : "").append(a.titel).append(" / ").append(a.von).append(": ").append(titel(a)); return b.toString(); }
    static String titel(Musik.Album a) { List<String> t = new ArrayList<>(); for (Musik.Stueck s : a.stuecke) t.add(s.titel); return String.join(",", t); }
    static String wer(Musik m) { StringBuilder b = new StringBuilder(); for (Musik.Interpret i : m.interpreten) { b.append(b.length() > 0 ? "; " : "").append(i.name).append(":"); for (Musik.Album a : i.alben) b.append(" ").append(a.titel); } return b.toString(); }

    public static void main(String[] x) {
        // Angaben schlagen Ordnernamen, Titelnummern schlagen Dateinamen
        gleich("Angaben", "Istanbul Sessions: Mahalle / İlhan Erşahin: Eins,Zwei", alben(m("a/b/x.mp3|Zwei|Istanbul Sessions: Mahalle|İlhan Erşahin|||2", "a/b/y.mp3|Eins|Istanbul Sessions: Mahalle|İlhan Erşahin|||1")));
        // Ohne Angaben: Ordner und Dateinamen, Umlaute vom Mac (zerlegt) zusammengesetzt
        gleich("Ordner", "Über / Björk: A,B", alben(m("Bjo\u0308rk/U\u0308ber/01 A.mp3", "Bjo\u0308rk/U\u0308ber/02 - B.mp3")));
        gleich("Ordner mit Strich", "Album / Band: A,B", alben(m("Band - Album/1. A.mp3", "Band - Album/2. B.mp3")));
        gleich("Zahl im Titel", "Album / Nena: 99 Luftballons,Nur geträumt", alben(m("Nena/Album/99 Luftballons.mp3", "Nena/Album/Nur geträumt.mp3")));
        gleich("Key bleibt", "m:/M/Nena/Album", m("Nena/Album/01 A.mp3|A|Anders|Nena").alben.get(0).key);
        // Gaeste und Albuminterpret
        gleich("Gäste", "Live / Yussef Dayes: A,B", alben(m("Y/L/1.mp3|A|Live|Yussef Dayes|||1", "Y/L/2.mp3|B|Live|Yussef Dayes feat. Venna|||2")));
        gleich("Gast im Albuminterpreten", "Yussef Dayes: Duality Live", wer(m("a/a/1 a.mp3|A|Duality|Yussef Dayes feat Rocco|Yussef Dayes feat Rocco|1|1|2019", "a/b/1 a.mp3|A|Live|Yussef Dayes|Yussef Dayes|1|1|2022")));
        gleich("zwei Namen", "Notes / Pino Palladino & Blake Mills: A", alben(m("a/a/1.mp3|A|Notes|Pino Palladino & Blake Mills|Pino Palladino")));
        gleich("zwei Namen, einsortiert", "Pino Palladino: Notes", wer(m("a/a/1.mp3|A|Notes|Pino Palladino & Blake Mills|Pino Palladino")));
        // Sampler
        gleich("Sampler", "Hits / Verschiedene Interpreten: A,B", alben(m("Hits/1 a.mp3|A|Hits|Eins|||1", "Hits/2 b.mp3|B|Hits|Zwei|||2")));
        gleich("Sampler mit Albuminterpret", "Verschiedene Interpreten: Hits", wer(m("Hits/1 a.mp3|A|Hits|Eins|Various Artists||1", "Hits/2 b.mp3|B|Hits|Zwei|Various Artists||2")));
        gleich("Air ist nicht Fairport", "Verschiedene Interpreten: Hits", wer(m("Hits/1 a.mp3|A|Hits|Air|||1", "Hits/2 b.mp3|B|Hits|Fairport|||2")));
        // Mehrere CDs
        gleich("CD-Ordner ohne Angaben", "Werk / Band: A,B,C", alben(m("Band/Werk/CD1/01 A.mp3", "Band/Werk/CD1/02 B.mp3", "Band/Werk/CD2/01 C.mp3")));
        gleich("CD im Titel", "Werk / Band: A,B", alben(m("x/Werk 1/01 a.mp3|A|Werk (Disc 1)|Band|||1", "x/Werk 2/01 b.mp3|B|Werk (Disc 2)|Band|||1")));
        gleich("CD-Nummern in einem Ordner", "Werk / Band: A,B,C", alben(m("x/y/a.mp3|C|Werk|Band||2|1", "x/y/b.mp3|A|Werk|Band||1|1", "x/y/c.mp3|B|Werk|Band||1|2")));
        gleich("zwei Fassungen bleiben zwei", "Werk / Band: A; Werk / Band: A", alben(m("x/flac/a.flac|A|Werk|Band||1|1", "x/mp3/a.mp3|A|Werk|Band||1|1")));
        // Nummern fehlen oder doppelt: Dateinamen
        gleich("Nummern doppelt", "W / B: A,C,D", alben(m("x/y/a.mp3|A|W|B|||1", "x/y/c.mp3|C|W|B|||1", "x/y/d.mp3|D|W|B|||1")));
        // Lose Titel und gemischte Ordner
        gleich("lose", "Einzelne Titel / Verschiedene Interpreten: A,B", alben(m("a.mp3|A|X|Eins", "b.mp3|B||Zwei")));
        gleich("lose je Interpret", "Eins: Einzelne Titel; Zwei: Einzelne Titel; Verschiedene Interpreten: Einzelne Titel", wer(m("a.mp3|A|X|Eins", "b.mp3|B||Zwei")));
        gleich("Album lose im Musikordner", "X / Eins: A,B", alben(m("a.mp3|A|X|Eins|||1", "b.mp3|B|X|Eins|||2")));
        gleich("Mischordner", "Fest / Verschiedene Interpreten: A,B,C", alben(m("Fest/a.mp3|A|X|Eins", "Fest/b.mp3|B|Y|Zwei", "Fest/c.mp3|C|Z|Drei")));
        gleich("ein Ausreisser", "X / Eins: A,B,C", alben(m("E/X/1 a.mp3|A|X|Eins|||1", "E/X/2 b.mp3|B|X|Eins|||2", "E/X/3 c.mp3|C|X (Deluxe)|Eins|||3")));
        gleich("ohne alles", "Ordner / : A", alben(m("Ordner/A.mp3")));
        gleich("ohne Interpret", "Ohne Interpret: Ordner", wer(m("Ordner/A.mp3")));
        // Schreibweisen und Reihenfolge
        gleich("Schreibweise", "The Beatles: A B C", wer(m("1/a/1.mp3|a|A|The Beatles|||1|1965", "1/b/1.mp3|a|B|the beatles|||1|1966", "1/c/1.mp3|a|C|The Beatles|||1|1967")));
        gleich("nach Jahr", "B: Z A C", wer(m("1/a/1.mp3|a|A|B|||1|1990", "1/z/1.mp3|a|Z|B|||1|1980", "1/c/1.mp3|a|C|B|||1|")));
        List<String> n = new ArrayList<>(Arrays.asList("Zaz", "Ärzte ohne", "The Beatles", "BBNG10", "BBNG2", "Azymuth", "Über", "Ulm", "Die Ärzte", "2 Chainz", "(Sandy) Alex G", "beach house", "Åsa"));
        n.sort(Musik::vergleich);
        gleich("Regal", "[2 Chainz, Die Ärzte, Ärzte ohne, Åsa, Azymuth, BBNG2, BBNG10, beach house, The Beatles, (Sandy) Alex G, Über, Ulm, Zaz]", n.toString());
        System.out.println(fehler == 0 ? "OK, " + zahl + " Fälle" : fehler + " von " + zahl + " falsch");
        System.exit(fehler == 0 ? 0 : 1);
    }
}

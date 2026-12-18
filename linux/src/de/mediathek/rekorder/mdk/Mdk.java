package de.mediathek.rekorder.mdk;

import java.util.ArrayList;
import java.util.List;

/** Einstiegsmenüs der Textmenüs („HBV“, „EPG“, „E2“). */
public final class Mdk {
    private Mdk() {}

    /** HBV: Inhalte der HbbTV-Angebote („roter Knopf“) der Sender. */
    public static Node hbv() {
        return Node.folder("HBV", "HbbTV der Sender", () -> {
            List<Node> r = new ArrayList<>();
            List<Node> ard = new ArrayList<>();
            for (String[] s : Ard.SENDERS) ard.add(Ard.page(s[0], "HbbTV-Mediathek: Startseite " + s[0], Ard.home(s[1])));
            r.add(Node.menu("ARD (alle Landesrundfunkanstalten)", "Startseiten der ARD-HbbTV-Mediathek je Sender", ard));
            r.add(Node.folder("ZDF", "ZDF-HbbTV: Startseite, Sendung verpasst, A-Z, Kategorien …", Zdf::menu));
            r.add(Zdf.missed("ZDFneo · Sendung verpasst", ":ZDFneo"));
            r.add(Zdf.missed("ZDFinfo · Sendung verpasst", ":ZDFinfo"));
            r.add(Zdf.coll("ZDFtivi", "Kinderprogramm des ZDF (HbbTV)", Urls.get("ZDF_TIVI")));
            r.add(Node.folder("3sat", "3sat-HbbTV: Startseite, Verpasst, A-Z, Themen, Rubriken", Sat3::menu));
            r.add(Node.folder("ARTE", "ARTE-HbbTV: Startseite, Kategorien, Barrierefrei", Arte::menu));
            List<Node> kika = new ArrayList<>();
            kika.add(Ard.page("KiKA Startseite", "KiKA in der ARD-HbbTV-Mediathek", Ard.home("kika")));
            kika.add(Zdf.missed("KiKA · Sendung verpasst", ":KiKa"));
            r.add(Node.menu("KiKA", "Kinderkanal von ARD und ZDF", kika));
            r.add(Ard.page("phoenix", "phoenix in der ARD-HbbTV-Mediathek", Ard.home("phoenix")));
            return r;
        });
    }
}

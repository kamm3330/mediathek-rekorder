package de.mediathek.rekorder;

import android.graphics.Canvas;

import de.mediathek.rekorder.game.BlockOut;

/** BlockOut: Schacht in Zentralperspektive von oben. */
final class BlockOutView extends ArcadeView<BlockOut> {
    /** Farbe je Ebene, von unten. */
    private static final int[] COLORS = {0xFF4A72E8, 0xFF38B45A, 0xFF35C6E8, 0xFFE8504A, 0xFFC45FE0, 0xFFF0963A, 0xFFE8E8E8, 0xFFF2CF3B, 0xFF7F8CFF, 0xFF7FE0B0};
    private static final int W = BlockOut.W, D = BlockOut.D;
    private static final float CX = 296, CY = 270, F = 100;

    BlockOutView(GameActivity a) { super(a, 9); }

    @Override BlockOut create() { return BlockOut.create(rnd, level); }
    @Override BlockOut load(String s) { return BlockOut.load(s); }
    @Override boolean longOk() { return true; }
    @Override float center() { return CX; }

    private static float k(double z) { return (float) (F / (1 + z * .135)); }
    private static float px(double x, double z) { return (float) (CX + (x - W / 2.0) * k(z)); }
    private static float py(double y, double z) { return (float) (CY + (y - W / 2.0) * k(z)); }

    private void face(Canvas c, int color, double x, double y, double z, double x2, double y2, double z2, boolean alongX) {
        // senkrechte Fläche über der Kante x/y – x2/y2 von Tiefe z bis z2, sonst waagrechte Fläche in Tiefe z
        if (alongX) poly(c, 0, color, px(x, z), py(y, z), px(x2, z), py(y2, z), px(x2, z2), py(y2, z2), px(x, z2), py(y, z2));
        else poly(c, 0, color, px(x, z), py(y, z), px(x2, z), py(y, z), px(x2, z), py(y2, z), px(x, z), py(y2, z));
    }

    @Override void draw(Canvas c, float sx) {
        box(c, CX - 252, CY - 252, 504, 504, 4, 0xFF0B0F14);
        int grid = 0xFF2E6B4A;
        for (int z = 0; z <= D; z++) frame(c, px(0, z), py(0, z), W * k(z), W * k(z), 0, z == 0 ? 2 : 1, grid);
        for (int i = 0; i <= W; i++) {
            line(c, px(i, 0), py(0, 0), px(i, D), py(0, D), 1, grid);
            line(c, px(i, 0), py(W, 0), px(i, D), py(W, D), 1, grid);
            line(c, px(0, 0), py(i, 0), px(0, D), py(i, D), 1, grid);
            line(c, px(W, 0), py(i, 0), px(W, D), py(i, D), 1, grid);
            line(c, px(i, D), py(0, D), px(i, D), py(W, D), 1, grid);
            line(c, px(0, D), py(i, D), px(W, D), py(i, D), 1, grid);
        }
        boolean falling = g.flash <= 0 && !g.over;
        int drop = falling ? g.room() : 0;
        for (int z = D - 1; z >= 0; z--) {
            int color = COLORS[D - 1 - z];
            if (g.flash > 0 && g.full(z) && (int) (g.flash * 16) % 2 == 0) color = 0xFFFFFFFF;
            // Seiten zeigen zur Mitte, weil der Blick von oben durch die Mitte geht
            for (int i = 0; i < W * W; i++) {
                int x = i % W, y = i / W;
                if (g.b[BlockOut.at(x, y, z)] == 0) continue;
                if (x > W / 2) face(c, shade(color, .5), x, y, z, x, y + 1, z + 1, true);
                if (x < W / 2) face(c, shade(color, .6), x + 1, y, z, x + 1, y + 1, z + 1, true);
                if (y > W / 2) face(c, shade(color, .4), x, y, z, x + 1, y, z + 1, true);
                if (y < W / 2) face(c, shade(color, .7), x, y + 1, z, x + 1, y + 1, z + 1, true);
            }
            for (int i = 0; i < W * W; i++) {
                int x = i % W, y = i / W;
                if (g.b[BlockOut.at(x, y, z)] == 0) continue;
                face(c, color, x, y, z, x + 1, y + 1, z, false);
                frame(c, px(x, z), py(y, z), k(z), k(z), 0, 1, shade(color, .55));
            }
            // Landeplatz
            if (falling) for (int i = 0; i < g.cubes.length; i += 3) if (g.cubes[i + 2] + drop == z) face(c, 0x50FFFFFF, g.cubes[i] + .06, g.cubes[i + 1] + .06, z + .98, g.cubes[i] + .94, g.cubes[i + 1] + .94, 0, false);
        }
        if (falling) {
            for (int i = 0; i < g.cubes.length; i += 3) face(c, g.turning ? 0x30FFB300 : 0x2885D8FF, g.cubes[i], g.cubes[i + 1], g.cubes[i + 2], g.cubes[i] + 1, g.cubes[i + 1] + 1, 0, false);
            wire(c, g.cubes, g.turning ? 0xFFFFC233 : 0xFFFFFFFF, g.anim > 0 ? 4 : 2.6f, null);
        }
        // Füllstand
        for (int z = 0; z < D; z++) {
            boolean any = false;
            for (int i = 0; i < W * W; i++) any |= g.b[z * W * W + i] != 0;
            box(c, 562, 30 + z * 48, 22, 44, 4, any ? COLORS[D - 1 - z] : 0xFF1A222B);
        }
        left(c, "Nächster", 610, 34, 14, Ui.MUTED, false);
        wire(c, BlockOut.shape(g.next), Ui.TEXT, 1.8f, new float[]{612, 70, 26});
        if (falling) {
            box(c, 604, 200, 130, 46, 8, g.turning ? Ui.ACCENT : Ui.BTN);
            mid(c, g.turning ? "Drehen" : "Schieben", 669, 223, 18, g.turning ? Ui.ON_ACCENT : Ui.TEXT, true);
        }
        side(c, sx, points() + "\nEbenen: " + g.layers + "\nSteine: " + g.count + "\nLevel: " + g.level(),
                "OK: Schieben /\n      Drehen\nPfeile: schieben\n      bzw. drehen\nOK halten: fallen");
    }

    private static boolean has(int[] c, int x, int y, int z) {
        for (int i = 0; i < c.length; i += 3) if (c[i] == x && c[i + 1] == y && c[i + 2] == z) return true;
        return false;
    }

    /** Kanten eines Steins ohne die inneren; small = {x, y, Größe} für die schräge Vorschau. */
    private void wire(Canvas c, int[] q, int color, float width, float[] small) {
        int[] e = new int[3];
        for (int i = 0; i < q.length; i += 3) for (int axis = 0; axis < 3; axis++) for (int s = 0; s < 4; s++) {
            int u = (axis + 1) % 3, v = (axis + 2) % 3;
            int[] a = {q[i], q[i + 1], q[i + 2]};
            a[u] += s & 1;
            a[v] += s >> 1;
            int m = 0;
            for (int n = 0; n < 4; n++) {
                e[0] = a[0]; e[1] = a[1]; e[2] = a[2];
                e[u] -= n & 1;
                e[v] -= n >> 1;
                if (has(q, e[0], e[1], e[2])) m |= 1 << n;
            }
            if (m == 3 || m == 5 || m == 10 || m == 12 || m == 15) continue; // glatte Fläche oder innen
            int[] b = a.clone();
            b[axis]++;
            if (small == null) line(c, px(a[0], a[2]), py(a[1], a[2]), px(b[0], b[2]), py(b[1], b[2]), width, color);
            else line(c, small[0] + (a[0] + a[2] * .4) * small[2], small[1] + (a[1] + a[2] * .4) * small[2], small[0] + (b[0] + b[2] * .4) * small[2], small[1] + (b[1] + b[2] * .4) * small[2], width, color);
        }
    }

    @Override String rules() {
        return "Tetris in drei Dimensionen: Der Blick geht von oben in einen Schacht mit 5 × 5 Feldern und 10 Ebenen. Volle Ebenen verschwinden. Das Spiel endet, wenn oben kein Platz mehr ist.\n\n"
                + "OK wechselt zwischen Schieben und Drehen (Anzeige rechts):\n• Schieben: Pfeiltasten in alle vier Richtungen\n• Drehen: ◄ ► in der Ebene, ▲ ▼ kippen\n"
                + "OK gedrückt halten: Stein fallen lassen (Tastatur: Leertaste)\n\nDie hellen Felder zeigen, wo der Stein landet. Farben stehen für die Ebene.\n\n"
                + "leicht: flache Steine, mittel: auch räumliche, schwer: auch große Steine; das Tempo steigt alle 5 Ebenen.\n\nPause: Zurück oder ⏯.";
    }
}

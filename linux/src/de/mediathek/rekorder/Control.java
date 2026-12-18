package de.mediathek.rekorder;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Steuer-Port des Rekorders (nur 127.0.0.1): das Apps-Menü schickt „front“ (nach vorn holen)
 * oder „hide“ (minimieren, wenn ein anderes Programm startet);
 * mediathek-cec schickt „toast TEXT“ (Meldung einblenden, z. B. nach dem Standby).
 */
final class Control {
    static final int PORT = 47822;

    private Control() {}

    static void listen() {
        Thread t = new Thread(() -> {
            try (ServerSocket ss = new ServerSocket(PORT, 4, InetAddress.getLoopbackAddress())) {
                while (true) {
                    try (Socket s = ss.accept()) {
                        s.setSoTimeout(2000);
                        String cmd = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8)).readLine();
                        cmd = cmd == null ? "" : cmd.trim();
                        if (cmd.equals("front")) Ui.later(App::toFront);
                        else if (cmd.equals("hide")) Ui.later(App::hideForExternal);
                        else if (cmd.startsWith("toast ")) { String m = cmd.substring(6); Ui.later(() -> App.toast(m)); }
                        else if (cmd.equals("quit")) { // vor Neustart/Ausschalten: Aufnahmen sauber anhalten
                            Recorder.shutdown();
                            Player.stop();
                            System.exit(0);
                        }
                    } catch (Exception ignored) { }
                }
            } catch (Exception e) {
                System.err.println("Steuer-Port " + PORT + " nicht verfügbar: " + e.getMessage());
            }
        }, "control");
        t.setDaemon(true);
        t.start();
    }

    /** Befehl an einen Port auf 127.0.0.1 schicken; false, wenn dort niemand lauscht. */
    static boolean send(int port, String cmd) {
        try (Socket s = new Socket(InetAddress.getLoopbackAddress(), port)) {
            s.getOutputStream().write((cmd + "\n").getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}

package de.mediathek.rekorder;

import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.AtomicFile;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Note: ein großes Textfeld, das sich selbst speichert (Datei note.txt im privaten Speicher der App). */
final class NotePanel extends Panel {
    private static final long SAVE_DELAY = 600;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable save = this::save;
    private final AtomicFile file;
    private EditText text;
    private boolean dirty;

    NotePanel(HomeActivity a) {
        super(a);
        file = new AtomicFile(new File(a.getFilesDir(), "note.txt"));
    }

    @Override String title() { return "Note"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        text = Ui.edit(a, "Hier schreiben … (OK öffnet die Tastatur)", InputType.TYPE_CLASS_TEXT);
        text.setOnKeyListener(null); // ▲▼ bewegen hier den Cursor
        text.setSingleLine(false);
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        text.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        text.setGravity(Gravity.TOP | Gravity.START);
        text.setVerticalScrollBarEnabled(true);
        boolean readable = load();
        text.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int n) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                dirty = true;
                h.removeCallbacks(save);
                h.postDelayed(save, SAVE_DELAY);
            }
        });
        if (readable) status("wird automatisch gespeichert");
        p.addView(text, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "OK: Tastatur      ▲▼ ◄►: Cursor      Zurück: Tastatur schließen / zur Leiste", 12, Ui.MUTED, false),
                Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        return p;
    }

    private boolean load() {
        if (!file.getBaseFile().exists()) return true;
        try {
            text.setText(new String(file.readFully(), StandardCharsets.UTF_8));
            text.setSelection(text.length());
            return true;
        } catch (IOException e) {
            text.setEnabled(false); // nicht überschreiben, was nur gerade nicht lesbar ist
            status("Notiz nicht lesbar: " + e.getMessage());
            return false;
        }
    }

    private void save() {
        h.removeCallbacks(save);
        if (!dirty) return;
        FileOutputStream o = null;
        try {
            o = file.startWrite();
            o.write(text.getText().toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(o);
            dirty = false;
            status("gespeichert " + new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.GERMAN).format(new java.util.Date()));
        } catch (IOException e) {
            if (o != null) file.failWrite(o);
            status("Nicht gespeichert: " + e.getMessage());
        }
    }

    @Override void focus() { text.requestFocus(); }

    /** Bei offener Tastatur wird das Feld kleiner, statt dass sie den Text verdeckt. */
    @Override void shown() {
        a.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
    }

    @Override void hidden() {
        a.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        save();
        Ui.hideKeyboard(text);
    }

    @Override void pause() { save(); }
}

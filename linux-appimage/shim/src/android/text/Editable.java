package android.text;

public interface Editable extends CharSequence {
    Editable append(CharSequence s);
    void clear();
    Editable replace(int st, int en, CharSequence s);
}

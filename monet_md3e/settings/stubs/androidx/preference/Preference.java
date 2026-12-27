package androidx.preference;

public class Preference {
    public interface d { boolean onPreferenceChange(Preference preference, Object newValue); }
    public interface e { boolean onPreferenceClick(Preference preference); }
    public Preference(android.content.Context context) {}
    public void setLayoutResource(int layout) {}
    public void onBindViewHolder(q holder) {}
    public void setKey(String key) {}
    public void setTitle(CharSequence title) {}
    public void setSummary(CharSequence summary) {}
    public void setPersistent(boolean persistent) {}
    public void setSelectable(boolean selectable) {}
    public void setOnPreferenceChangeListener(d listener) {}
    public void setOnPreferenceClickListener(e listener) {}
}

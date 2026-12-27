package com.android.settings.widget;

import android.content.Context;
import androidx.preference.Preference;

public class LinkableSwitchPreference extends Preference {
    public LinkableSwitchPreference(Context context) { super(context); }
    public void setChecked(boolean checked) {}
    public boolean isChecked() { return false; }
}

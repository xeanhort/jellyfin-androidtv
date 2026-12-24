package org.jellyfin.androidtv.android51;

import android.graphics.Rect;
import android.view.ActionMode;
import android.view.View;

public abstract class ActionModeCallback implements ActionMode.Callback {
	public void onGetContentRect(ActionMode mode, View view, Rect outRect) {
		outRect.set(0, 0, view.getWidth(), view.getHeight());
	}
}

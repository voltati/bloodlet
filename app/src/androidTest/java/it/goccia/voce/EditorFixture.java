package it.goccia.voce;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;

/** Chat composer exposing an unmarked placeholder and rejecting replacement while empty. */
public class EditorFixture extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        EditText editor = new EditText(this);
        editor.setHint("Messaggio");
        editor.setContentDescription(getIntent().getStringExtra("instance"));
        editor.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                if (editor.length() == 0) {
                    info.setText("Messaggio");
                    info.setShowingHintText(false);
                    info.setHintText(null);
                    info.setTextSelection(-1, -1);
                }
            }
            @Override public boolean performAccessibilityAction(View host, int action, Bundle args) {
                if (editor.length() == 0 && action == AccessibilityNodeInfo.ACTION_SET_TEXT)
                    return false;
                return super.performAccessibilityAction(host, action, args);
            }
        });
        FrameLayout layout = new FrameLayout(this);
        layout.setOnApplyWindowInsetsListener((view, insets) -> {
            layout.setPadding(0,0,0,insets.getSystemWindowInsetBottom());
            return insets;
        });
        layout.addView(editor,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        setContentView(layout);
        editor.requestFocus();
        editor.post(() -> getSystemService(InputMethodManager.class).showSoftInput(editor,0));
    }
}

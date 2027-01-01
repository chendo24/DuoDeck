package nl.duodeck;
import android.app.*;
import android.content.res.Configuration;
import android.os.*;
import android.view.*;

/** Fallback for built-in displays allowing activities but no Presentation windows. */
public final class Panel extends Activity {
    Main owner;
    DeckView deck;
    int target;
    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);
        target = getIntent().getIntExtra("screen", -1);
        owner = Main.live;
        if (!valid()) {
            finishAndRemoveTask();
            return;
        }
        deck = new DeckView(this, owner, true);
        setContentView(deck);
        Main.fullscreen(getWindow());
        if (Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> {
                if (valid())
                    owner.back();
            });
    }
    boolean valid() {
        return owner != null && Main.live == owner && getDisplay() != null
                && getDisplay().getDisplayId() == target && owner.screen == target;
    }
    @Override
    public void onResume() {
        super.onResume();
        if (valid()) {
            owner.attach(this);
            Main.fullscreen(getWindow());
        } else {
            finishAndRemoveTask();
        }
    }
    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus)
            Main.fullscreen(getWindow());
    }
    // Android 11–12 fallback only. See registration in onCreate for Android 13+.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override
    public void onBackPressed() {
        if (valid())
            owner.back();
        else
            super.onBackPressed();
    }
    @Override
    public void onStop() {
        if (!isChangingConfigurations() && owner != null)
            owner.detach(this);
        super.onStop();
    }
    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (!valid()) {
            finishAndRemoveTask();
            return;
        }
        Main.fullscreen(getWindow());
        if (deck != null)
            deck.rebuild();
    }
    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (valid())
            owner.stick.volg(e);
        return super.dispatchGenericMotionEvent(e);
    }
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (valid()) {
            if (owner.key(e))
                return true;
            if (owner.current != null && owner.current.isShowing())
                return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override
    public void onDestroy() {
        if (owner != null)
            owner.detach(this);
        super.onDestroy();
    }
}
